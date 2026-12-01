using System.Diagnostics;
using System.Runtime.InteropServices;
using Microsoft.Win32.SafeHandles;
using System.Text;
using System.Text.RegularExpressions;
namespace Myleaner;

sealed class RecoveryEngine
{
    public record Candidate(string id,string path,long size,string status);
    string? toolDir,source,sourceRoot;
    long offset;
    long imageLength,imageTime;
    HashSet<uint>? sourceDisks;
    [DllImport("kernel32.dll",CharSet=CharSet.Unicode,SetLastError=true)] static extern SafeFileHandle CreateFileW(string path,uint access,uint share,IntPtr security,uint creation,uint flags,IntPtr template);
    [DllImport("kernel32.dll",SetLastError=true)] static extern bool DeviceIoControl(SafeFileHandle h,uint control,IntPtr input,uint inputSize,byte[] output,uint outputSize,out uint returned,IntPtr overlapped);
    static HashSet<uint> PhysicalDisks(string root){
        if(!Regex.IsMatch(root,@"^[A-Za-z]:\\$"))throw new IOException("Nie można zweryfikować fizycznego nośnika.");
        using var h=CreateFileW(@"\\.\"+root.TrimEnd('\\'),0,3,IntPtr.Zero,3,0,IntPtr.Zero);
        var b=new byte[65536];
        if(h.IsInvalid||!DeviceIoControl(h,0x00560000,IntPtr.Zero,0,b,(uint)b.Length,out uint n,IntPtr.Zero)||n<8)throw new IOException("Nie można zweryfikować fizycznego nośnika. Uruchom jako administrator.");
        uint count=BitConverter.ToUInt32(b,0);if(count==0||count>(n-8)/24)throw new IOException("Nieprawidłowa mapa nośników.");
        var disks=new HashSet<uint>();for(int i=0;i<count;i++)disks.Add(BitConverter.ToUInt32(b,8+24*i));return disks;
    }
    readonly Dictionary<string,Candidate> candidates=new();
    static readonly Regex Entry=new(@"^r/[r-]\s+\*\s+(\d+(?:-\d+-\d+)?):\s+(.+)$",RegexOptions.CultureInvariant);
    public bool Configured=>toolDir!=null&&File.Exists(Path.Combine(toolDir,"fls.exe"))&&File.Exists(Path.Combine(toolDir,"icat.exe"));
    public void Configure(string fls){
        if(!Path.GetFileName(fls).Equals("fls.exe",StringComparison.OrdinalIgnoreCase))throw new IOException("Wybierz fls.exe z oficjalnej paczki The Sleuth Kit.");
        var dir=Path.GetDirectoryName(Path.GetFullPath(fls))!;
        if(!File.Exists(Path.Combine(dir,"icat.exe")))throw new IOException("W tym katalogu brakuje icat.exe.");
        toolDir=dir;
    }
    public object Drives()=>DriveInfo.GetDrives().Where(d=>d.IsReady&&(d.DriveType==DriveType.Fixed||d.DriveType==DriveType.Removable)).Select(d=>new {id=d.Name,label=d.Name+" · "+d.DriveFormat,total=d.TotalSize}).ToArray();
    public void SelectDrive(string drive){
        if(!Regex.IsMatch(drive,@"^[A-Za-z]:\\$")||!DriveInfo.GetDrives().Any(d=>d.IsReady&&d.Name.Equals(drive,StringComparison.OrdinalIgnoreCase)&&(d.DriveType==DriveType.Fixed||d.DriveType==DriveType.Removable)))throw new IOException("Nieprawidłowy wolumin.");
        sourceDisks=PhysicalDisks(drive);sourceRoot=drive;source=@"\\.\"+drive.TrimEnd('\\');offset=0;imageLength=0;candidates.Clear();
    }
    public void SelectImage(string image,long sector){
        var full=Path.GetFullPath(image);if(!File.Exists(full)||sector<0||sector>new FileInfo(full).Length/512)throw new IOException("Nieprawidłowy obraz lub offset.");
        sourceRoot=Path.GetPathRoot(full);sourceDisks=PhysicalDisks(sourceRoot!);source=full;offset=sector;var info=new FileInfo(full);imageLength=info.Length;imageTime=info.LastWriteTimeUtc.Ticks;candidates.Clear();
    }
    static string SafeName(string name){
        var n=name.Split('/','\\').LastOrDefault()??"";
        n=new string(n.Select(c=>Path.GetInvalidFileNameChars().Contains(c)||char.IsControl(c)?'_':c).ToArray()).Trim(' ','.');
        if(n.Length>120)n=n[..120];
        return n.Length==0?"odzyskany.bin":n;
    }
    public static Candidate? Parse(string line){
        var m=Entry.Match(line.TrimEnd('\r'));if(!m.Success)return null;
        var cols=m.Groups[2].Value.Split('\t');
        if(cols.Length<8||!long.TryParse(cols[^3],out long size)||size<0)return null;
        // A deleted name can point to reused metadata. Do not recover allocated/reallocated entries.
        if(cols[0].Contains("(realloc)",StringComparison.OrdinalIgnoreCase)||cols[0].Contains("$OrphanFiles",StringComparison.OrdinalIgnoreCase))return null;
        return new(m.Groups[1].Value,cols[0],size,"Niezweryfikowany");
    }
    Process Start(string tool,params string[] args){
        if(!Configured||source==null)throw new IOException("Wybierz silnik i źródło.");
        var psi=new ProcessStartInfo(Path.Combine(toolDir!,tool+".exe")){UseShellExecute=false,CreateNoWindow=true,RedirectStandardOutput=true,RedirectStandardError=true,WorkingDirectory=toolDir!};
        foreach(var arg in args)psi.ArgumentList.Add(arg);
        var p=new Process{StartInfo=psi};if(!p.Start())throw new IOException("Nie można uruchomić silnika.");return p;
    }
    string[] SourceArgs()=>offset==0?new[]{source!}:new[]{"-o",offset.ToString(System.Globalization.CultureInfo.InvariantCulture),source!};
    static void Kill(Process p){try{if(!p.HasExited)p.Kill(true);}catch{}}
    public async Task<object> Scan(CancellationToken ct){
        candidates.Clear();
        using var p=Start("fls",new[]{"-r","-d","-p","-l"}.Concat(SourceArgs()).ToArray());
        using var reg=ct.Register(()=>Kill(p));var errors=p.StandardError.ReadToEndAsync();
        bool limited=false;
        while(await p.StandardOutput.ReadLineAsync(ct) is string line){
            var row=Parse(line);if(row!=null)candidates.TryAdd(row.id,row);
            if(candidates.Count>=20000){limited=true;Kill(p);break;}
        }
        await p.WaitForExitAsync(ct);ct.ThrowIfCancellationRequested();var error=await errors;
        if(!limited&&p.ExitCode!=0){candidates.Clear();throw new IOException("Skan nieudany. Sprawdź dostęp administratora lub typ obrazu: "+error.Trim());}
        return new{rows=candidates.Values.ToArray(),limited};
    }
    public async Task<object> Restore(string[] ids,string folder,CancellationToken ct){
        if(source==null||sourceRoot==null)throw new IOException("Najpierw wykonaj skan.");
        var root=Path.GetPathRoot(Path.GetFullPath(folder));
        if(root==null||root.Equals(sourceRoot,StringComparison.OrdinalIgnoreCase))throw new IOException("Wybierz inny wolumin docelowy niż źródło.");
        if(!Directory.Exists(folder))throw new IOException("Katalog docelowy nie istnieje.");
        if(sourceDisks==null||!PhysicalDisks(sourceRoot).SetEquals(sourceDisks)||PhysicalDisks(root).Overlaps(sourceDisks))throw new IOException("Wybierz inny fizyczny nośnik. Inna partycja tego samego dysku nie wystarczy.");
        if(!source.StartsWith(@"\\.\",StringComparison.Ordinal)){var info=new FileInfo(source);if(!info.Exists||info.Length!=imageLength||info.LastWriteTimeUtc.Ticks!=imageTime)throw new IOException("Obraz zmienił się od skanowania.");}
        for(var d=new DirectoryInfo(folder);d!=null;d=d.Parent)if((d.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Katalog docelowy zawiera przekierowanie.");
        if(ids.Length==0||ids.Distinct().Count()!=ids.Length||ids.Any(id=>!candidates.ContainsKey(id)))throw new IOException("Nieprawidłowy wybór.");
        var batch=Path.Combine(folder,"Mylean-Recovery-"+Guid.NewGuid().ToString("N"));Directory.CreateDirectory(batch);
        var results=new List<object>();int complete=0;long bytes=0;
        foreach(var id in ids){
            if(ct.IsCancellationRequested)break;
            var row=candidates[id];var dest=Path.Combine(batch,id+"_"+SafeName(row.path));var partial=dest+".partial";
            try{
                using var p=Start("icat",new[]{"-r"}.Concat(SourceArgs()).Append(id).ToArray());
                try{
                using var reg=ct.Register(()=>Kill(p));var errors=p.StandardError.ReadToEndAsync();
                long count=0;
                await using(var output=new FileStream(partial,FileMode.CreateNew,FileAccess.Write,FileShare.None,131072,true)){
                    var buffer=new byte[131072];int n;
                    while((n=await p.StandardOutput.BaseStream.ReadAsync(buffer,ct))>0){
                        if(count+n>row.size){Kill(p);throw new IOException("Odzyskane dane przekraczają rozmiar rekordu.");}
                        await output.WriteAsync(buffer.AsMemory(0,n),ct);count+=n;
                    }
                    await output.FlushAsync(ct);
                }
                await p.WaitForExitAsync(ct);ct.ThrowIfCancellationRequested();var error=await errors;
                if(p.ExitCode!=0||count!=row.size)throw new IOException("Niepełny odczyt: "+error.Trim());
                File.Move(partial,dest,false);complete++;bytes+=count;results.Add(new{path=dest,status="Odczytano pełny rozmiar; integralność niepotwierdzona"});
                }finally{Kill(p);}
            }catch(Exception ex){results.Add(new{path=partial,status=ex.Message});}
        }
        return new{complete,total=ids.Length,bytes,folder=batch,cancelled=ct.IsCancellationRequested,rows=results};
    }
}
