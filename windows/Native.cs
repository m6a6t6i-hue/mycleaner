using System.Runtime.InteropServices;
using Microsoft.Win32.SafeHandles;
namespace Myleaner;
static class Native
{
    [DllImport("kernel32",CharSet=CharSet.Unicode,SetLastError=true)]
    static extern SafeFileHandle CreateFileW(string name,uint access,uint share,IntPtr security,uint creation,uint flags,IntPtr template);
    [DllImport("kernel32",SetLastError=true)]
    static extern bool SetFileInformationByHandle(SafeFileHandle file,int kind,IntPtr info,uint size);
    [StructLayout(LayoutKind.Sequential,CharSet=CharSet.Unicode)]
    struct StreamInfo {public long size;[MarshalAs(UnmanagedType.ByValTStr,SizeConst=296)]public string name;}
    [DllImport("kernel32",CharSet=CharSet.Unicode,SetLastError=true)]static extern IntPtr FindFirstStreamW(string path,int level,out StreamInfo info,uint flags);
    [DllImport("kernel32",CharSet=CharSet.Unicode,SetLastError=true)]static extern bool FindNextStreamW(IntPtr h,out StreamInfo info);
    [DllImport("kernel32")]static extern bool FindClose(IntPtr h);
    public static void CheckStreams(string path) {
        var h=FindFirstStreamW(path,0,out var info,0);if(h==new IntPtr(-1)) throw new IOException("Nie zweryfikowano strumieni pliku.");
        try { if(info.name!="::$DATA"||FindNextStreamW(h,out _)||Marshal.GetLastWin32Error()!=38)throw new IOException("Dodatkowe dane lub niepełna weryfikacja."); }
        finally {FindClose(h);}
    }
    [StructLayout(LayoutKind.Sequential)]
    struct HandleInfo {public uint attributes,createLow,createHigh,accessLow,accessHigh,writeLow,writeHigh,volume,sizeHigh,sizeLow,links,indexHigh,indexLow;}
    [DllImport("kernel32",SetLastError=true)]static extern bool GetFileInformationByHandle(SafeFileHandle h,out HandleInfo info);
    [DllImport("kernel32",SetLastError=true)]static extern bool GetFileInformationByHandleEx(SafeFileHandle h,int kind,byte[] buffer,uint size);
    public record Identity(uint volume,ulong index,ulong size,ulong write,ulong created,long change,long zoneSize=0);
    public static Identity Inspect(FileStream f){
        if(!GetFileInformationByHandle(f.SafeFileHandle,out var info)||info.links!=1||
           (info.attributes&(uint)(FileAttributes.Directory|FileAttributes.ReparsePoint|FileAttributes.System|FileAttributes.Hidden|FileAttributes.ReadOnly|FileAttributes.Offline|FileAttributes.Encrypted))!=0)
            throw new IOException("Chroniony plik lub dowiązanie.");
        byte[] buffer=new byte[65536];
        if(!GetFileInformationByHandleEx(f.SafeFileHandle,7,buffer,(uint)buffer.Length))
            throw new IOException("Nie zweryfikowano strumieni pliku.");
        int pos=0;bool main=false,zone=false;long zoneSize=0;
        while(true){
            if(pos<0||pos>buffer.Length-24)throw new IOException("Nieprawidłowa lista strumieni.");
            int next=BitConverter.ToInt32(buffer,pos),n=BitConverter.ToInt32(buffer,pos+4);long len=BitConverter.ToInt64(buffer,pos+8);
            if(n<2||n>buffer.Length-pos-24||n%2!=0||len<0)throw new IOException("Nieprawidłowy strumień pliku.");
            string name=System.Text.Encoding.Unicode.GetString(buffer,pos+24,n);
            if(name=="::$DATA"&&!main)main=true;
            else if(name.Equals(":Zone.Identifier:$DATA",StringComparison.OrdinalIgnoreCase)&&!zone&&len>0&&len<=65536){zone=true;zoneSize=len;}
            else throw new IOException("Dodatkowe strumienie pliku.");
            if(next==0)break;if(next<24+n||next>buffer.Length-pos-24)throw new IOException("Nieprawidłowa lista strumieni.");pos+=next;
        }
        if(!main)throw new IOException("Brak głównego strumienia pliku.");
        byte[] basic=new byte[40];if(!GetFileInformationByHandleEx(f.SafeFileHandle,0,basic,(uint)basic.Length))throw new IOException("Nie zweryfikowano czasu zmiany pliku.");
        return new(info.volume,((ulong)info.indexHigh<<32)|info.indexLow,((ulong)info.sizeHigh<<32)|info.sizeLow,((ulong)info.writeHigh<<32)|info.writeLow,((ulong)info.createHigh<<32)|info.createLow,BitConverter.ToInt64(basic,24),zoneSize);
    }
    public static FileStream OpenForMove(string p) {
        var handle=CreateFileW(p,0x80010000,0,IntPtr.Zero,3,0x00200000,IntPtr.Zero);
        if(handle.IsInvalid){handle.Dispose();throw new IOException("Plik jest zajęty lub chroniony.");}
        return new FileStream(handle,FileAccess.Read);
    }
    public static void DeleteChecked(FileStream f) {
        var p=Marshal.AllocHGlobal(4);
        try{Marshal.WriteInt32(p,1);if(!SetFileInformationByHandle(f.SafeFileHandle,4,p,4))throw new IOException("Nie można usunąć pliku.");}
        finally{Marshal.FreeHGlobal(p);}
    }
    public static void Rename(FileStream stream,string dest) {
        byte[] name=System.Text.Encoding.Unicode.GetBytes(dest);int lenOffset=IntPtr.Size*2;int nameOffset=lenOffset+4;int size=nameOffset+name.Length+8;
        var p=Marshal.AllocHGlobal(size);
        try {Marshal.Copy(new byte[size],0,p,size);Marshal.WriteInt32(p,lenOffset,name.Length);Marshal.Copy(name,0,IntPtr.Add(p,nameOffset),name.Length);
            if(!SetFileInformationByHandle(stream.SafeFileHandle,3,p,(uint)size))throw new IOException("System odmówił przeniesienia pliku.");
        }finally{Marshal.FreeHGlobal(p);}
    }
}