using System.Diagnostics;
using System.Runtime.InteropServices;
using Microsoft.Win32.SafeHandles;
using System.Text;
using System.Text.RegularExpressions;
namespace Myleaner;

sealed class RecoveryEngine
{
    public record Candidate(string id,string path,long size,string status);
    string? toolDir,source,sourceRoot,photoExe;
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
    static string? FindTool(string root,string name){
        try{
            if(!Directory.Exists(root)||(File.GetAttributes(root)&FileAttributes.ReparsePoint)!=0)return null;
            var options=new EnumerationOptions{RecurseSubdirectories=true,AttributesToSkip=FileAttributes.ReparsePoint,IgnoreInaccessible=false};
            var matches=Directory.EnumerateFiles(root,name,options).Take(2).ToArray();
            return matches.Length==1?matches[0]:null;
        }catch{return null;}
    }
    public RecoveryEngine(){
        string dir=Path.Combine(AppContext.BaseDirectory,"recovery");
        var fls=FindTool(Path.Combine(dir,"sleuthkit"),"fls.exe");var icat=FindTool(Path.Combine(dir,"sleuthkit"),"icat.exe");
        if(fls!=null&&icat!=null&&string.Equals(Path.GetDirectoryName(fls),Path.GetDirectoryName(icat),StringComparison.OrdinalIgnoreCase))toolDir=Path.GetDirectoryName(fls);
        photoExe=FindTool(Path.Combine(dir,"photorec"),"photorec_win.exe");
    }
    public bool VerifyInstalledTools(){
        if(!Configured||!DeepConfigured)return false;
        foreach(var (exe,flag) in new[]{(Path.Combine(toolDir!,"fls.exe"),"-V"),(Path.Combine(toolDir!,"icat.exe"),"-V"),(photoExe!,"/version")}){
            using var process=Process.Start(new ProcessStartInfo(exe,flag){UseShellExecute=false,CreateNoWindow=true,WorkingDirectory=Path.GetDirectoryName(exe)!});
            if(process==null)return false;if(!process.WaitForExit(15000)){process.Kill(true);return false;}if(process.ExitCode!=0)return false;
        }
        return true;
    }
    public bool Configured=>toolDir!=null&&File.Exists(Path.Combine(toolDir,"fls.exe"))&&File.Exists(Path.Combine(toolDir,"icat.exe"));
    public bool DeepConfigured=>photoExe!=null&&File.Exists(photoExe);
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
        if(!Configured||source==null)throw new IOException("Niekompletna instalacja odzyskiwania lub brak źródła.");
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

    public static string DeepCommands(string types){
        string[] formats=types.Split(',',StringSplitOptions.RemoveEmptyEntries);
        if(formats.Length==0||formats.Length>10||formats.Any(x=>!new[]{"jpg","png","pdf","zip","mov","mp3","riff","doc","tif","txt"}.Contains(x))||formats.Distinct().Count()!=formats.Length)
            throw new IOException("Wybierz obsługiwane typy danych.");
        return "partition_none,options,keep_corrupted_file_no,paranoid,fileopt,everything,disable,"+string.Join(",",formats.Select(x=>x+",enable"))+",wholespace,search";
    }
    public async Task<object> DeepRestore(string folder,string types,bool image,CancellationToken ct,Action<object> progress){
        if(!DeepConfigured||source==null||sourceRoot==null||sourceDisks==null)throw new IOException("Niekompletna instalacja odzyskiwania lub brak źródła.");
        var root=Path.GetPathRoot(Path.GetFullPath(folder));
        if(root==null||!Directory.Exists(folder)||!PhysicalDisks(sourceRoot).SetEquals(sourceDisks)||PhysicalDisks(root).Overlaps(sourceDisks))
            throw new IOException("Wybierz inny fizyczny nośnik. Nie można zapisywać na źródle.");
        for(var d=new DirectoryInfo(folder);d!=null;d=d.Parent)if((d.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Katalog docelowy zawiera przekierowanie.");
        string input;
        if(image){
            if(offset!=0||source.StartsWith(@"\\.\",StringComparison.Ordinal))throw new IOException("Wybierz obraz RAW od sektora 0.");
            var f=new FileInfo(source);if(!f.Exists||f.Length!=imageLength||f.LastWriteTimeUtc.Ticks!=imageTime||(f.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Obraz zmienił się lub jest przekierowaniem.");
            for(var d=f.Directory;d!=null;d=d.Parent)if((d.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Obraz znajduje się w przekierowanym katalogu.");
            input=source;
        }else{
            if(sourceDisks.Count!=1)throw new IOException("Wolumin obejmuje kilka nośników. Użyj obrazu RAW.");
            input=@"\\.\PhysicalDrive"+sourceDisks.Single().ToString(System.Globalization.CultureInfo.InvariantCulture);
        }
        var commands=DeepCommands(types);
        var batch=Path.Combine(folder,"Mylean-Deep-"+Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(batch);
        var psi=new ProcessStartInfo(photoExe!){UseShellExecute=false,CreateNoWindow=true,WorkingDirectory=batch,RedirectStandardOutput=true,RedirectStandardError=true,RedirectStandardInput=true};
        // Run from destination: PhotoRec logs/session files must never be written to source.
        psi.Environment["HOME"]=batch;psi.Environment["USERPROFILE"]=batch;psi.Environment["HOMEPATH"]=batch;
        foreach(var arg in new[]{"/d",Path.Combine(batch,"recup_dir"),"/cmd",input,commands})psi.ArgumentList.Add(arg);
        using var p=new Process{StartInfo=psi};
        if(!p.Start())throw new IOException("Nie uruchomiono PhotoRec.");
        using var reg=ct.Register(()=>Kill(p));
        p.StandardInput.Close();
        var output=p.StandardOutput.BaseStream.CopyToAsync(Stream.Null);
        var error=p.StandardError.BaseStream.CopyToAsync(Stream.Null);
        (int count,long bytes,List<object> rows) Snapshot(){
            int count=0;long bytes=0;var rows=new List<object>();
            foreach(var dir in Directory.EnumerateDirectories(batch,"recup_dir.*",SearchOption.TopDirectoryOnly)){
                if((File.GetAttributes(dir)&FileAttributes.ReparsePoint)!=0)continue;
                foreach(var path in Directory.EnumerateFiles(dir)){
                    try{var f=new FileInfo(path);if((f.Attributes&FileAttributes.ReparsePoint)!=0||!Regex.IsMatch(f.Name,@"^[fb]\d+.*\.[A-Za-z0-9]+$",RegexOptions.IgnoreCase))continue;
                        count++;bytes+=f.Length;if(rows.Count<500)rows.Add(new{path=f.FullName,size=f.Length,status="Odzyskany fragment – integralność niepotwierdzona"});
                    }catch(IOException){}
                }
            }
            return(count,bytes,rows);
        }
        string? failure=null;
        try{
            while(!p.HasExited){
                if(ct.IsCancellationRequested){Kill(p);break;}
                if(new DriveInfo(root).AvailableFreeSpace<256L*1024*1024){failure="Przerwano: rezerwa wolnego miejsca.";Kill(p);break;}
                var s=Snapshot();progress(new{count=s.count,bytes=s.bytes});
                await Task.Delay(1000);
            }
            await p.WaitForExitAsync();await Task.WhenAll(output,error);
            if(!ct.IsCancellationRequested&&p.ExitCode!=0&&failure==null)failure="PhotoRec zakończył się z kodem "+p.ExitCode+". Sprawdź dostęp administratora i nośnik.";
        }finally{Kill(p);}
        var final=Snapshot();
        return new{count=final.count,bytes=final.bytes,rows=final.rows,folder=batch,cancelled=ct.IsCancellationRequested,error=failure,limited=final.count>final.rows.Count};
    }
}
