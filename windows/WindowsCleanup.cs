using System.Runtime.InteropServices;
using System.Text.Json;
namespace Myleaner;

sealed class WindowsCleanup {
    [StructLayout(LayoutKind.Sequential)] struct BinInfo {public uint cbSize;public long bytes,count;}
    [DllImport("shell32.dll",CharSet=CharSet.Unicode)]static extern int SHQueryRecycleBinW(string root,ref BinInfo info);
    [DllImport("shell32.dll",CharSet=CharSet.Unicode)]static extern int SHEmptyRecycleBinW(IntPtr hwnd,string root,uint flags);
    record Bin(string id,string root,long size,long count);
    Bin? bin;
    public void Reset()=>bin=null;
    static BinInfo Query(string root){
        if(!System.Text.RegularExpressions.Regex.IsMatch(root,@"^[A-Za-z]:\\$"))throw new IOException("Kosz woluminu niedostępny.");
        var info=new BinInfo{cbSize=(uint)Marshal.SizeOf<BinInfo>()};
        int hr=SHQueryRecycleBinW(root,ref info);if(hr!=0||info.bytes<0||info.count<0)throw new IOException("Nie można odczytać kosza tego dysku.");
        return info;
    }
    public object Trash(string root){
        bin=null;
        try{
            var b=Query(root);
            if(b.count==0)return new{rows=Array.Empty<object>(),scope="Kosz "+root+" jest pusty."};
            bin=new(Guid.NewGuid().ToString("N"),root,b.bytes,b.count);
            return new{rows=new[]{new{id=bin.id,path=root,name="Cały kosz "+root,size=b.bytes,count=b.count,deletable=true}},scope="Kosz dysku "+root+" · "+b.count+" elementów. Jedna operacja systemowa opróżnia cały kosz tego woluminu."};
        }catch(Exception ex){return new{rows=Array.Empty<object>(),scope=ex.Message};}
    }
    static long Free(string root){try{return new DriveInfo(root).AvailableFreeSpace;}catch{return 0;}}
    public object Run(Files files,string[] args,CancellationToken stop,Action<object> progress){
        if(args.Length!=4)throw new IOException("Nieprawidłowy plan.");
        var copies=JsonSerializer.Deserialize<string[][]>(args[0])??throw new IOException();
        var versions=JsonSerializer.Deserialize<string[][]>(args[1])??throw new IOException();
        var trash=JsonSerializer.Deserialize<string[]>(args[2])??throw new IOException();
        var temporary=JsonSerializer.Deserialize<string[]>(args[3])??throw new IOException();
        int total=copies.Length+versions.Length+trash.Length+temporary.Length;
        if(total<1||total>30000||trash.Length>1)throw new IOException("Nieprawidłowa liczba operacji.");
        var targets=new HashSet<string>();var keepers=new HashSet<string>();var copyTargets=new HashSet<string>();
        foreach(var p in copies.Concat(versions)){
            if(p.Length<2||p.Length>3||p[0]==p[1]||!targets.Add(p[0])||!files.Get(p[0]).cleanupEligible||!files.Get(p[1]).cleanupEligible)throw new IOException("Nieprawidłowy plan par.");
        }
        foreach(var p in copies){if(p.Length!=2)throw new IOException();copyTargets.Add(p[0]);}
        foreach(var p in versions){if(p.Length!=3||p[2]!="delete")throw new IOException("Nieobsługiwany plan wersji.");keepers.Add(p[1]);}
        foreach(var id in temporary)if(!targets.Add(id)||!files.Get(id).temporaryEligible)throw new IOException("Nieprawidłowy plan pobrań.");
        if(keepers.Overlaps(targets)||copies.Any(p=>copyTargets.Contains(p[1])||temporary.Contains(p[1])))throw new IOException("Plan usuwa zachowywany plik.");
        if(trash.Length>0&&(bin==null||bin.id!=trash[0]||bin.root!=files.DiskRoot))throw new IOException("Plan kosza jest nieaktualny.");
        string root=files.DiskRoot;long before=Free(root),bytes=0,binEstimate=0;
        int c=0,v=0,t=0,b=0,done=0;var failed=new List<object>();
        void Report(string phase)=>progress(new{done=++done,total,phase,bytes});
        void Pair(string[] p,bool version){
            try{bytes+=files.DeletePair(p[0],p[1],version,stop);if(version)v++;else c++;}
            catch(OperationCanceledException){}
            catch(Exception ex){failed.Add(new{path=files.Get(p[0]).path,error=ex.Message});}
            Report(version?"Wersje":"Kopie");
        }
        try{
            foreach(var p in copies){if(stop.IsCancellationRequested)break;Pair(p,false);}
            foreach(var p in versions){if(stop.IsCancellationRequested)break;Pair(p,true);}
            foreach(var id in temporary){
                if(stop.IsCancellationRequested)break;
                try{bytes+=files.DeleteTemporary(id,stop);t++;}catch(OperationCanceledException){}catch(Exception ex){failed.Add(new{path=files.Get(id).path,error=ex.Message});}Report("Pliki tymczasowe");
            }
            if(trash.Length>0&&!stop.IsCancellationRequested){
                try{
                    var old=bin!;var current=Query(root);
                    if(current.bytes!=old.size||current.count!=old.count)throw new IOException("Kosz zmienił się od skanowania. Wykonaj nowy skan.");
                    // Native operation affects the entire selected volume, never other drives.
                    int hr=SHEmptyRecycleBinW(IntPtr.Zero,root,7);
                    var after=Query(root);
                    binEstimate=Math.Max(0,current.bytes-after.bytes);
                    if(hr!=0||after.count!=0)throw new IOException("Windows nie potwierdził całkowitego opróżnienia kosza.");
                    b=1;
                }catch(Exception ex){failed.Add(new{path="Kosz "+root,error=ex.Message});}
                Report("Kosz");
            }
            return new{bytes,binEstimate,freeBefore=before,freeAfter=Free(root),copies=c,copyTotal=copies.Length,versions=v,versionTotal=versions.Length,temporary=t,temporaryTotal=temporary.Length,trash=b,trashTotal=trash.Length,skipped=total-c-v-t-b,failed,partial=failed.Count>0,cancelled=stop.IsCancellationRequested};
        }finally{files.ResetScan();Reset();}
    }
    public static int SelfTest(){
        // All destructive fixture operations are isolated under a fresh Downloads child.
        string parent=Files.DownloadRoot;
        Directory.CreateDirectory(parent);
        string dir=Path.Combine(parent,"Mylean-test-"+Guid.NewGuid().ToString("N"));Directory.CreateDirectory(dir);
        try{
            string a=Path.Combine(dir,"a.txt"),b=Path.Combine(dir,"b.txt"),v1=Path.Combine(dir,"story-v1.txt"),v2=Path.Combine(dir,"story-v2.txt"),keep=Path.Combine(dir,"keep.txt");
            File.WriteAllText(a,"same");File.WriteAllText(b,"same");File.WriteAllText(v1,"old");File.WriteAllText(v2,"new");File.WriteAllText(keep,"same");
            string oldInstaller=Path.Combine(dir,"Myleaner-Windows-x64.exe"),newInstaller=Path.Combine(dir,"Myleaner-Windows-x64 (1).exe"),copy=Path.Combine(dir,"Myleaner-Windows-x64 (2).exe"),other=Path.Combine(dir,"Other.exe");
            File.WriteAllText(oldInstaller,"old installer");File.WriteAllText(newInstaller,"new installer");File.WriteAllText(copy,"new installer");File.WriteAllText(other,"other app");
            foreach(var file in new[]{oldInstaller,newInstaller,copy})File.WriteAllText(file+":Zone.Identifier","[ZoneTransfer]\r\nZoneId=3\r\n");
            File.SetLastWriteTimeUtc(oldInstaller,DateTime.UtcNow.AddDays(-3));File.SetLastWriteTimeUtc(newInstaller,DateTime.UtcNow.AddDays(-1));File.SetLastWriteTimeUtc(copy,DateTime.UtcNow);
            File.WriteAllText(other+":UserData","unique");
            string customized=Path.Combine(dir,"CustomizedDownloads"),nested=Path.Combine(customized,"Nested");Directory.CreateDirectory(nested);
            File.WriteAllText(Path.Combine(nested,"nested-v1.txt"),"old nested");File.WriteAllText(Path.Combine(nested,"nested-v2.txt"),"new nested");
            File.SetAttributes(customized,File.GetAttributes(customized)|FileAttributes.ReadOnly);
            var f=new Files();object scan;
            try{scan=f.Scan(dir);}finally{File.SetAttributes(customized,File.GetAttributes(customized)&~FileAttributes.ReadOnly);}
            var rows=JsonSerializer.SerializeToElement(scan).GetProperty("files").EnumerateArray().ToDictionary(x=>x.GetProperty("path").GetString()!,x=>x.GetProperty("id").GetString()!);
            if(!rows.ContainsKey(@"CustomizedDownloads\Nested\nested-v1.txt")||!rows.ContainsKey(@"CustomizedDownloads\Nested\nested-v2.txt"))return 38;
            if(!f.Get(rows["Myleaner-Windows-x64.exe"]).cleanupEligible||!f.Get(rows["Myleaner-Windows-x64 (1).exe"]).cleanupEligible||f.Get(rows["Other.exe"]).cleanupEligible)return 34;
            try{f.DeletePair(rows["Other.exe"],rows["Myleaner-Windows-x64 (1).exe"],true,CancellationToken.None);return 35;}catch(IOException){}
            if(f.DeletePair(rows["Myleaner-Windows-x64 (2).exe"],rows["Myleaner-Windows-x64 (1).exe"],false,CancellationToken.None)!=13||File.Exists(copy))return 36;
            if(f.DeletePair(rows["Myleaner-Windows-x64.exe"],rows["Myleaner-Windows-x64 (1).exe"],true,CancellationToken.None)!=13||File.Exists(oldInstaller)||File.ReadAllText(newInstaller)!="new installer"||!File.ReadAllText(newInstaller+":Zone.Identifier").Contains("ZoneId=3"))return 37;
            File.WriteAllText(keep,"changed");
            try{f.DeletePair(rows["keep.txt"],rows["a.txt"],false,CancellationToken.None);return 11;}catch(IOException){}
            if(!File.Exists(keep)||f.DeletePair(rows["b.txt"],rows["a.txt"],false,CancellationToken.None)!=4||File.Exists(b)||File.ReadAllText(a)!="same")return 12;
            var result=JsonSerializer.SerializeToElement(new WindowsCleanup().Run(f,new[]{"[]",JsonSerializer.Serialize(new[]{new[]{rows["story-v1.txt"],rows["story-v2.txt"],"delete"}}),"[]","[]"},CancellationToken.None,_=>{}));
            if(result.GetProperty("versions").GetInt32()!=1||result.GetProperty("bytes").GetInt64()!=3||File.Exists(v1)||File.ReadAllText(v2)!="new")return 13;
            try{f.Get(rows["story-v2.txt"]);return 14;}catch(IOException){}
            string plan=Path.Combine(dir,"Plan.txt"),revised=Path.Combine(dir,"Plan poprawiony.txt");File.WriteAllText(plan,"old plan");File.WriteAllText(revised,"new plan, longer");
            var g=new Files();var second=JsonSerializer.SerializeToElement(g.Scan(dir)).GetProperty("files").EnumerateArray().ToDictionary(x=>x.GetProperty("path").GetString()!,x=>x.GetProperty("id").GetString()!);
            if(g.Get(second["Plan.txt"]).familyKey!="txt|plan"||g.DeletePair(second["Plan.txt"],second["Plan poprawiony.txt"],true,CancellationToken.None)!=8||File.Exists(plan)||!File.Exists(revised))return 15;
            return 0;
        }finally{Directory.Delete(dir,true);}
    }
}
