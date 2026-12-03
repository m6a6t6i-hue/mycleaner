using System.Security.Cryptography;
using System.Reflection;
using System.Text.Json;
using Microsoft.Web.WebView2.WinForms;

namespace Myleaner;
static class Program
{
    [STAThread] static int Main(string[] args)
    {
        if (args.Contains("--recovery-tools-test")) return new RecoveryEngine().VerifyInstalledTools()?0:9;
        if (args.Contains("--self-test")) {
            using var a = new MemoryStream(new byte[]{1,2,3});
            using var b = new MemoryStream(new byte[]{1,2,3});
            using var c = new MemoryStream(new byte[]{1,2,4});
            if (!Files.Equal(a,b)) return 1;
            a.Position=0;
            if(Files.Equal(a,c))return 1;
            var recovered=RecoveryEngine.Parse("r/r * 42-128-1:\told.txt\t2020-01-01\t2020-01-01\t2020-01-01\t2020-01-01\t12\t0\t0");if(recovered?.size!=12||recovered.id!="42-128-1"||RecoveryEngine.Parse("r/r 42:\tactive.txt")!=null)return 6;
            if(!RecoveryEngine.DeepCommands("jpg,pdf").EndsWith("jpg,enable,pdf,enable,wholespace,search"))return 7;
            try{RecoveryEngine.DeepCommands("jpg,search");return 8;}catch(IOException){}
            if(NameFamily.Key("Raport v2.docx")!="docx|raport"||NameFamily.Key("raport (1).docx")!="docx|raport"||NameFamily.Key("Raport poprawiony.docx")!="docx|raport"||NameFamily.Key("Faktura.pdf")==NameFamily.Key("Raport.pdf")||NameFamily.Key("IMG_1.jpg")!=null||NameFamily.Key("2023.pdf")!=null)return 39;
            var temp=Directory.CreateTempSubdirectory("Myleaner-test");
            try {
                string p=Path.Combine(temp.FullName,"source.txt"),q=Path.Combine(temp.FullName,"moved.txt");
                File.WriteAllText(p,"fixture");
                Native.CheckStreams(p);
                using(var stream=Native.OpenForMove(p))Native.Rename(stream,q);
                if(File.Exists(p)||File.ReadAllText(q)!="fixture")return 2;
                using(var stream=Native.OpenForMove(q))Native.DeleteChecked(stream);
                if(File.Exists(q))return 3;
                int wipeTest=WipeEngine.SelfTest(temp.FullName);if(wipeTest!=0)return wipeTest;
                int diagnostics=DiskHealth.SelfTest();if(diagnostics!=0)return diagnostics;
                int benchmark=BenchmarkEngine.SelfTest(temp.FullName);if(benchmark!=0)return benchmark;var phases=new List<string>();new Files().Scan(temp.FullName,true,"[]",default,e=>phases.Add(JsonSerializer.Serialize(e)));if(!phases.Any(x=>x.Contains("Wyszukiwanie plik")))return 31;if(!phases.Any(x=>x.Contains("Odczytywanie plik")))return 32;using var cancelled=new CancellationTokenSource();cancelled.Cancel();try{new Files().Scan(temp.FullName,true,"[]",cancelled.Token);return 33;}catch(OperationCanceledException){}return WindowsCleanup.SelfTest();
            }finally{temp.Delete(true);}
        }
        ApplicationConfiguration.Initialize();
        using var window=new Window(args.Contains("--ui-test"),args.Contains("--page-recovery"));Application.Run(window);
        return window.Result;
    }
}
record Item(string id,string path,long size,long time,string hash,bool eligible,bool versionEligible,bool cleanupEligible=false,string? versionKey=null,bool temporaryEligible=false,string? versionNumber=null,string? zoneHash=null,string? familyKey=null);
class Files
{
    public static bool Equal(Stream a,Stream b)
    {
        var x=new byte[131072]; var y=new byte[x.Length];
        while(true) {
            int n=a.ReadAtLeast(x,x.Length,false), m=b.ReadAtLeast(y,y.Length,false);
            if(n!=m || !x.AsSpan(0,n).SequenceEqual(y.AsSpan(0,m))) return false;
            if(n==0) return true;
        }
    }
    static readonly HashSet<string> Protected=new(StringComparer.OrdinalIgnoreCase) {".git",".myleaner-quarantine","Windows","Program Files","Program Files (x86)","ProgramData","AppData","Android","backup","backups","kopie zapasowe","node_modules"};
    static bool Unsafe(string p) {
        for(var d=new DirectoryInfo(p);d!=null;d=d.Parent) {
            if(Protected.Contains(d.Name) || (File.GetAttributes(d.FullName)&FileAttributes.ReparsePoint)!=0 || File.Exists(Path.Combine(d.FullName,".git")) || Directory.Exists(Path.Combine(d.FullName,".git"))) return true;
        }
        return false;
    }
    [System.Runtime.InteropServices.DllImport("shell32.dll")]
    static extern int SHGetKnownFolderPath(ref Guid id,uint flags,IntPtr token,out IntPtr path);
    internal static string DownloadRoot{
        get{
            IntPtr ptr=IntPtr.Zero;
            try{var id=new Guid("374DE290-123F-4565-9164-39C4925E467B");if(SHGetKnownFolderPath(ref id,0,IntPtr.Zero,out ptr)==0&&System.Runtime.InteropServices.Marshal.PtrToStringUni(ptr) is string path&&!string.IsNullOrWhiteSpace(path))return Path.GetFullPath(path);}
            catch{}finally{if(ptr!=IntPtr.Zero)System.Runtime.InteropServices.Marshal.FreeCoTaskMem(ptr);}
            return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),"Downloads");
        }
    }
    static string StripCounter(string name)=>System.Text.RegularExpressions.Regex.Replace(name,@"(?: *\([1-9][0-9]{0,2}\))+(?=\.[^.]+$)","");
    static bool CounterPair(Item a,Item b,string x,string y){
        if(a.time<=0||b.time<=0||a.time==b.time||a.hash==b.hash&&a.size==b.size||!Path.GetDirectoryName(x)!.Equals(Path.GetDirectoryName(y),StringComparison.OrdinalIgnoreCase))return false;
        string left=Path.GetFileName(x),right=Path.GetFileName(y),cleanLeft=StripCounter(left),cleanRight=StripCounter(right);
        return (left!=cleanLeft||right!=cleanRight)&&cleanLeft.Equals(cleanRight,StringComparison.OrdinalIgnoreCase)&&new[]{".exe",".msi",".zip",".7z",".apk",".aab",".pdf",".txt",".doc",".docx",".xls",".xlsx",".ppt",".pptx",".odt",".rtf",".md",".csv"}.Contains(Path.GetExtension(x).ToLowerInvariant());
    }
    static string ZoneHash(string path,Native.Identity identity){
        if(identity.zoneSize==0)return "";
        using var stream=Open(path+":Zone.Identifier");
        if(stream.Length!=identity.zoneSize)throw new IOException("Zmieniono metadane pobrania.");
        return Convert.ToHexString(SHA256.HashData(stream));
    }
    static readonly string[] UserRoots=new[]{DownloadRoot,Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments),Environment.GetFolderPath(Environment.SpecialFolder.MyPictures),Environment.GetFolderPath(Environment.SpecialFolder.MyMusic),Environment.GetFolderPath(Environment.SpecialFolder.MyVideos),Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory)}.Where(x=>!string.IsNullOrWhiteSpace(x)).Select(Path.GetFullPath).Distinct(StringComparer.OrdinalIgnoreCase).ToArray();
    static bool Within(string p,string d)=>p.StartsWith(d.TrimEnd(Path.DirectorySeparatorChar)+Path.DirectorySeparatorChar,StringComparison.OrdinalIgnoreCase);
    static bool PartialDownload(string p)=>System.Text.RegularExpressions.Regex.IsMatch(p,@"\.(crdownload|part|download)$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
    static bool Project(string dir){
        return new[]{".git",".svn","package.json","settings.gradle","settings.gradle.kts","pyproject.toml","ProjectSettings","Cargo.toml","CMakeLists.txt","go.mod"}.Any(n=>File.Exists(Path.Combine(dir,n))||Directory.Exists(Path.Combine(dir,n)))||
            Directory.EnumerateFiles(dir,"*.sln",SearchOption.TopDirectoryOnly).Any()||Directory.EnumerateFiles(dir,"*.csproj",SearchOption.TopDirectoryOnly).Any();
    }
    static bool SafeUserFile(string p){
        try{
            p=Path.GetFullPath(p);if(!UserRoots.Any(d=>Within(p,d))||!Plain(p)||!File.Exists(p)||Unsafe(Path.GetDirectoryName(p)!))return false;
            for(var d=new DirectoryInfo(Path.GetDirectoryName(p)!);d!=null;d=d.Parent){
                if(d.Name.StartsWith(".")||Protected.Contains(d.Name)||Project(d.FullName))return false;
                if(UserRoots.Contains(d.FullName,StringComparer.OrdinalIgnoreCase))return true;
            }
        }catch{}
        return false;
    }
    static string? VersionFamily(string p)=>VersionFamily(p,out _);
    static string? VersionFamily(string p,out string? number){
        number=null;
        string ext=Path.GetExtension(p).ToLowerInvariant();
        if(!new[]{".txt",".md",".csv",".json",".xml",".pdf",".doc",".docx",".xls",".xlsx",".ppt",".pptx",".odt",".zip",".7z",".exe",".msi",".apk",".aab"}.Contains(ext))return null;
        string stem=Path.GetFileNameWithoutExtension(StripCounter(Path.GetFileName(p)));
        var m=System.Text.RegularExpressions.Regex.Match(stem,@"^(.+?)[ _.-]+(?:v(\d+(?:\.\d+){0,3})|(\d+\.\d+(?:\.\d+){0,2}))([ _-][A-Za-z][A-Za-z0-9_-]*)?$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
        if(!m.Success)return null;
        var ver=m.Groups[2].Success?m.Groups[2].Value:m.Groups[3].Value;
        // Calendar-like numbers and ambiguous unmarked document revisions are not automatically deleted.
        if(ver.Split('.')[0].Length>=4||(!m.Groups[2].Success&&!new[]{".zip",".7z",".exe",".msi",".apk",".aab"}.Contains(ext)))return null;
        var parts=ver.Split('.').Select(x=>x.TrimStart('0')).Select(x=>x.Length==0?"0":x).ToList();while(parts.Count>1&&parts[^1]=="0")parts.RemoveAt(parts.Count-1);number=string.Join('.',parts);
        return (Path.GetDirectoryName(p)+"|"+m.Groups[1].Value+"|"+m.Groups[4].Value+"|"+ext).ToLowerInvariant();
    }
    readonly Dictionary<string,Native.Identity> identities=new();
    string root="";
    public object Capacity(){
        var drive=new DriveInfo(Path.GetPathRoot(root.Length>0?root:Environment.SystemDirectory)!);
        return new {label="Dysk "+drive.Name,total=drive.TotalSize,free=drive.AvailableFreeSpace};
    }
    Dictionary<string,Item> items=new();
    static bool Plain(string p)=>(File.GetAttributes(p)&(FileAttributes.ReparsePoint|FileAttributes.System|FileAttributes.Hidden|FileAttributes.ReadOnly|FileAttributes.Offline|FileAttributes.Encrypted))==0;
    static FileStream Open(string p)=>new(p,FileMode.Open,FileAccess.Read,FileShare.Read,131072,FileOptions.SequentialScan);
    public object Scan(string folder,bool full=false,string rulesJson="[]",CancellationToken stop=default,Action<object>? progress=null) {
        var clock=System.Diagnostics.Stopwatch.StartNew();
        root=Path.GetFullPath(folder);items.Clear();identities.Clear(); int skipped=0,reusedHashes=0,excluded=0,protectedCount=0;long hashedBytes=0;var rules=new WindowsScanRules(rulesJson);
        var cache=new WindowsScanCache(root,full);full=full||!cache.Available(root);
        var dirs=new Stack<string>(); dirs.Push(root);var pending=new List<string>();long folders=0,lastReport=-1000;int checkedFiles=0;
        void Report(string phase,string path,double done=0,int budget=0,bool force=false){if(!force&&clock.ElapsedMilliseconds-lastReport<200)return;lastReport=clock.ElapsedMilliseconds;progress?.Invoke(new {phase,path,files=pending.Count,folders,checkedFiles,count=pending.Count,done,budget,eta=-1});}
        Report("Wyszukiwanie plików",root,force:true);
        bool downloads=string.Equals(root.TrimEnd(Path.DirectorySeparatorChar),DownloadRoot.TrimEnd(Path.DirectorySeparatorChar),StringComparison.OrdinalIgnoreCase);
        while(dirs.Count>0) {
            stop.ThrowIfCancellationRequested();var dir=dirs.Pop();folders++;Report("Wyszukiwanie plików",dir);
            try {
                if(rules.Contains(dir)){excluded++;continue;}
                if(Unsafe(dir)) {protectedCount++;continue;}
                if (Directory.Exists(Path.Combine(dir,".git")) || File.Exists(Path.Combine(dir,".git")) || File.Exists(Path.Combine(dir,"package.json")) || File.Exists(Path.Combine(dir,"settings.gradle")) || File.Exists(Path.Combine(dir,"pyproject.toml")) || Directory.Exists(Path.Combine(dir,"ProjectSettings"))) {protectedCount++;continue;}
                foreach(string p in Directory.EnumerateFileSystemEntries(dir)) try {
                    stop.ThrowIfCancellationRequested();if(rules.Contains(p)){excluded++;continue;}
                    var attributes=File.GetAttributes(p);
                    if((attributes&FileAttributes.Directory)!=0){
                        // Explorer uses ReadOnly on customized/special folders. It is not a file write restriction.
                        if((attributes&(FileAttributes.ReparsePoint|FileAttributes.System|FileAttributes.Hidden|FileAttributes.Offline|FileAttributes.Encrypted))!=0){protectedCount++;continue;}
                        dirs.Push(p);continue;
                    }
                    if(!Plain(p)){protectedCount++;continue;}
                    pending.Add(p);Report("Wyszukiwanie plików",p);
                }catch(OperationCanceledException){throw;}catch(Exception){skipped++;}
            }catch(OperationCanceledException){throw;}catch(Exception){skipped++;}
        }
        Report("Odczytywanie plików",root,0,pending.Count,true);
        var hashBuffer=new byte[131072];
        foreach(string p in pending){
            stop.ThrowIfCancellationRequested();string dir=Path.GetDirectoryName(p)!;
            try{
                    if(!Plain(p)||Unsafe(dir)||rules.Contains(p)){skipped++;continue;}
                    var f=new FileInfo(p);using var stream=Open(p);
                    string id=Guid.NewGuid().ToString("N");
                    // Only loose numbered downloads may become candidates.
                    bool eligible=downloads && dir==root && System.Text.RegularExpressions.Regex.IsMatch(f.Name,@"(?: *\([1-9][0-9]{0,2}\))+\.(pdf|txt|docx|xlsx|jpg|jpeg|png|mp3|mp4|msi|exe)$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
                    if(eligible){try{Native.CheckStreams(p);}catch(IOException){eligible=false;}}
                    bool safe=false;string? version=null,number=null,zoneHash=null;bool temporary=false;Native.Identity? snapshot=null;
                    if(stream.Length>0)try{snapshot=Native.Inspect(stream);}catch(IOException){}
                    string? hash=snapshot==null?null:cache.Match(p,snapshot);
                    if(hash==null){using var digest=IncrementalHash.CreateHash(HashAlgorithmName.SHA256);long bytes=0,length=stream.Length;int count;while((count=stream.Read(hashBuffer,0,hashBuffer.Length))>0){stop.ThrowIfCancellationRequested();digest.AppendData(hashBuffer,0,count);bytes+=count;Report("Odczytywanie plików",p,checkedFiles+Math.Min(1,bytes/(double)Math.Max(1,length)),pending.Count);}hash=Convert.ToHexString(digest.GetHashAndReset());hashedBytes+=bytes;}else reusedHashes++;
                    if(snapshot!=null){try{if(Native.Inspect(stream)!=snapshot)throw new IOException("Plik zmienił się podczas skanowania.");}catch(IOException){skipped++;continue;}cache.Add(p,snapshot,hash);}
                    if(snapshot!=null&&SafeUserFile(p)){try{zoneHash=ZoneHash(p,snapshot);if(Native.Inspect(stream)!=snapshot)throw new IOException("Plik zmienił się podczas skanowania.");identities[id]=snapshot;safe=true;version=VersionFamily(p,out number);}catch(IOException){safe=false;}
                        temporary=PartialDownload(p)&&Path.GetDirectoryName(p)!.Equals(DownloadRoot,StringComparison.OrdinalIgnoreCase)&&f.LastWriteTimeUtc<=DateTime.UtcNow.AddDays(-30)&&stream.Length<=256L*1024*1024;
                    }
                    items[id]=new(id,Path.GetRelativePath(root,p),stream.Length,new DateTimeOffset(f.LastWriteTimeUtc).ToUnixTimeMilliseconds(),hash,eligible,version!=null||safe&&NameFamily.Key(p)!=null,safe&&!PartialDownload(p),version,temporary&&safe,number,zoneHash,safe?NameFamily.Key(p):null);
            }catch(OperationCanceledException){throw;}catch(Exception){skipped++;}finally{checkedFiles++;Report("Odczytywanie plików",p,checkedFiles,pending.Count);}
        }
        stop.ThrowIfCancellationRequested();Report("Odczytywanie plików",root,pending.Count,pending.Count,true);cache.Save();return new {files=items.Values.ToArray(),skipped,excluded,protectedCount,root,scanMode=full?"full":"incremental",timings=new{totalMs=clock.ElapsedMilliseconds,reusedHashes,hashedBytes}};
    }
    public string DiskRoot=>Path.GetPathRoot(root.Length>0?root:Environment.SystemDirectory)!;
    public void ResetScan(){items.Clear();identities.Clear();}
    public Item Get(string id)=>items.TryGetValue(id,out var i)?i:throw new IOException("Nieznany plik skanu.");
    FileStream Checked(string id,bool delete){
        var it=Get(id);var p=PathOf(id);
        if(!identities.TryGetValue(id,out var snapshot)||!SafeUserFile(p))throw new IOException("Chroniona lokalizacja.");
        var f=delete?Native.OpenForMove(p):Open(p);
        try{
            if(Native.Inspect(f)!=snapshot||f.Length!=it.size||Convert.ToHexString(SHA256.HashData(f))!=it.hash||Native.Inspect(f)!=snapshot)
                throw new IOException("Plik zmienił się od skanowania.");
            f.Position=0;return f;
        }catch{f.Dispose();throw;}
    }
    public long DeletePair(string target,string keeper,bool version,CancellationToken stop){
        var t=Get(target);var k=Get(keeper);
        if(target==keeper||!t.cleanupEligible||!k.cleanupEligible||!identities.TryGetValue(target,out var ti)||!identities.TryGetValue(keeper,out var ki)||ti.volume==ki.volume&&ti.index==ki.index)
            throw new IOException("Niepotwierdzona para plików.");
        if(version){
            bool named=t.versionKey!=null&&t.versionKey==k.versionKey&&t.versionNumber!=null&&t.versionNumber!=k.versionNumber&&VersionFamily(PathOf(target),out var tn)==t.versionKey&&VersionFamily(PathOf(keeper),out var kn)==k.versionKey&&tn==t.versionNumber&&kn==k.versionNumber;
            bool family=t.familyKey!=null&&t.familyKey==k.familyKey&&NameFamily.Key(PathOf(target))==t.familyKey&&NameFamily.Key(PathOf(keeper))==k.familyKey;
            if(!named&&!family&&!CounterPair(t,k,PathOf(target),PathOf(keeper)))throw new IOException("Brak potwierdzonej rodziny wersji.");
        }else if(t.size!=k.size||t.hash!=k.hash||t.zoneHash==null||k.zoneHash==null||t.zoneHash!=k.zoneHash)throw new IOException("Kopie różnią się zawartością lub metadanymi.");
        if(ZoneHash(PathOf(target),ti)!=t.zoneHash||ZoneHash(PathOf(keeper),ki)!=k.zoneHash)throw new IOException("Metadane pobrania zmieniły się.");
        using var held=Checked(keeper,false);using var source=Checked(target,true);
        if(!version&&!Equal(source,held))throw new IOException("Kopie różnią się.");
        stop.ThrowIfCancellationRequested();
        if(Native.Inspect(source)!=ti||Native.Inspect(held)!=ki)throw new IOException("Plik zmienił się przed usunięciem.");
        if(version){
            // Older revisions go to the Windows Recycle Bin so an automatic plan can always be undone.
            string path=PathOf(target);source.Dispose();held.Dispose();
            Native.Recycle(path);
        }else{Native.DeleteChecked(source);source.Dispose();}
        items.Remove(target);identities.Remove(target);return t.size;
    }
    public long DeleteTemporary(string id,CancellationToken stop){
        var it=Get(id);var p=PathOf(id);
        if(!it.temporaryEligible||!PartialDownload(p)||!Path.GetDirectoryName(p)!.Equals(DownloadRoot,StringComparison.OrdinalIgnoreCase)||File.GetLastWriteTimeUtc(p)>DateTime.UtcNow.AddDays(-30))
            throw new IOException("Nieaktualne niedokończone pobranie.");
        if(ZoneHash(p,identities[id])!=it.zoneHash)throw new IOException("Metadane pobrania zmieniły się.");using var f=Checked(id,true);stop.ThrowIfCancellationRequested();
        if(Native.Inspect(f)!=identities[id])throw new IOException("Plik się zmienił.");
        Native.DeleteChecked(f);f.Dispose();items.Remove(id);identities.Remove(id);return it.size;
    }
    public bool Compare(string a,string b) {
        using var x=Open(PathOf(a));using var y=Open(PathOf(b));return Equal(x,y);
    }
    string PathOf(string id)=>Path.Combine(root,items[id].path);
    public object ZipDiff(string a,string b)=>Archives.Diff(PathOf(a),PathOf(b));
    public string Preview(string id) {
        var p=PathOf(id);if(Path.GetExtension(p).Equals(".docx",StringComparison.OrdinalIgnoreCase))return Archives.DocumentText(p);
        using var f=Open(p); byte[] buf=new byte[Math.Min(f.Length,32768)]; f.ReadExactly(buf);
        return new System.Text.UTF8Encoding(false,true).GetString(buf);
    }
    string Vault=>Path.Combine(DownloadRoot,".myleaner-quarantine");
    void CheckVault() {
        if(!Directory.Exists(DownloadRoot)||Unsafe(DownloadRoot)) throw new IOException("Chroniona lokalizacja.");
        if(Directory.Exists(Vault)&&(File.GetAttributes(Vault)&FileAttributes.ReparsePoint)!=0)throw new IOException("Nieprawidłowa kwarantanna.");
    }
    static string? VersionKey(string name) {
        var m=System.Text.RegularExpressions.Regex.Match(name,@"^(.+?)[ _.-]+v?\d+(?:\.\d+)*(\.(?:txt|md|csv|json|xml))$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
        return m.Success?(m.Groups[1].Value+m.Groups[2].Value).ToLowerInvariant():null;
    }
    public object Move(string id,string keeper,bool manual=false) {
        CheckVault();if(!root.Equals(DownloadRoot,StringComparison.OrdinalIgnoreCase))throw new IOException("Kwarantanna dostępna tylko dla folderu Pobrane.");var it=items[id];var keep=items[keeper];string p=PathOf(id),k=PathOf(keeper);
        bool allowed=manual ? it.versionEligible && keep.versionEligible && VersionKey(it.path)==VersionKey(keep.path) : it.eligible && NumberedCopyOf(p,k);
        if(!allowed||id==keeper||Path.GetDirectoryName(k)!=root||!Plain(p)||!Plain(k)) throw new IOException("Nie potwierdzono pary pobrań.");
        Native.CheckStreams(p);Native.CheckStreams(k);
        Directory.CreateDirectory(Vault);CheckVault();
        string batch=Path.Combine(Vault,Guid.NewGuid().ToString("N"));Directory.CreateDirectory(batch);
        string dest=Path.Combine(batch,Path.GetFileName(p));
        using var held=Open(k);
        // Keep the checked file handle open and rename that exact handle.
        using var source=Native.OpenForMove(p);
        if(!manual&&!Equal(source,held))throw new IOException("Pliki zmieniły się.");
        source.Position=0;if(Convert.ToHexString(SHA256.HashData(source))!=it.hash)throw new IOException("Skan jest nieaktualny.");
        held.Position=0;
        if(Convert.ToHexString(SHA256.HashData(held))!=keep.hash||(!manual&&keep.hash!=it.hash))throw new IOException("Skan jest nieaktualny.");
        File.WriteAllText(Path.Combine(batch,"entry.json"),JsonSerializer.Serialize(new Entry(Path.GetFileName(p),Path.GetFileName(k),it.hash,manual)));
        Native.Rename(source,dest); items.Remove(id);return true;
    }
    static bool NumberedCopyOf(string p,string k)=>string.Equals(System.Text.RegularExpressions.Regex.Replace(Path.GetFileNameWithoutExtension(p),@"(?: *\([1-9][0-9]{0,2}\))+$","")+Path.GetExtension(p),Path.GetFileName(k),StringComparison.OrdinalIgnoreCase);
    record Entry(string name,string keeper,string hash,bool manual=false);
    (string file,Entry entry) FindEntry(string id) {
        CheckVault();if(!Guid.TryParseExact(id,"N",out _))throw new IOException();
        var dir=Path.Combine(Vault,id);if(!Plain(dir))throw new IOException();
        var meta=Path.Combine(dir,"entry.json");if(!Plain(meta))throw new IOException();
        var e=JsonSerializer.Deserialize<Entry>(File.ReadAllText(meta))!;
        foreach(string n in new[]{e.name,e.keeper}) if(string.IsNullOrWhiteSpace(n)||n!=Path.GetFileName(n)||n.Contains(':')||n=="."||n=="..")throw new IOException();
        var p=Path.Combine(dir,e.name);if(!Plain(p))throw new IOException();
        return (p,e);
    }
    public object Quarantine() {
        var rows=new List<object>();if(!Directory.Exists(Vault))return rows;CheckVault();
        foreach(string d in Directory.GetDirectories(Vault))try {string id=Path.GetFileName(d);var (p,e)=FindEntry(id);rows.Add(new{id,path=Path.Combine(DownloadRoot,e.name),size=new FileInfo(p).Length,canPurge=!e.manual});}catch(IOException){} 
        return rows;
    }
    public object Purge(string id) {
        var (p,e)=FindEntry(id);var k=Path.Combine(DownloadRoot,e.keeper);
        if(e.manual||!NumberedCopyOf(e.name,k)||!Plain(k))throw new IOException("Brak potwierdzonej kopii.");
        Native.CheckStreams(p);Native.CheckStreams(k);
        using var keep=Open(k);using var source=Native.OpenForMove(p);
        if(!Equal(source,keep))throw new IOException("Kopia została zmieniona.");
        keep.Position=0;if(Convert.ToHexString(SHA256.HashData(keep))!=e.hash)throw new IOException("Kopia została zmieniona.");
        Native.DeleteChecked(source);return true;
    }
    public string ForPreview(string id,bool quarantined)=>quarantined?FindEntry(id).file:PathOf(id);
    public object Restore(string id) { var (p,e)=FindEntry(id);File.Move(p,Path.Combine(DownloadRoot,e.name),false);return true; }
}
class Window:Form
{
    readonly WebView2 view=new(){Dock=DockStyle.Fill};readonly Files files=new();readonly WipeEngine wipe=new();readonly RecoveryEngine recovery=new();CancellationTokenSource? recovering;CancellationTokenSource? wiping;CancellationTokenSource? cleaning;CancellationTokenSource? benchmarking;CancellationTokenSource? scanning;readonly WindowsCleanup cleanup=new();bool busy,metricsBusy;
    static string ThemeMode(){try{using var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\Myleaner");return key?.GetValue("Theme") as string??"system";}catch{return "system";}}
    static bool DarkSystem(){try{return (int)(Microsoft.Win32.Registry.GetValue(@"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize","AppsUseLightTheme",1)??1)==0;}catch{return false;}}
    public int Result {get;private set;}
    static bool Elevated(){using var id=System.Security.Principal.WindowsIdentity.GetCurrent();return new System.Security.Principal.WindowsPrincipal(id).IsInRole(System.Security.Principal.WindowsBuiltInRole.Administrator);}
    readonly bool startRecovery;
    public Window(bool smoke,bool startRecovery=false){this.startRecovery=startRecovery;
        if(smoke)Result=4;
        var timeout=new System.Windows.Forms.Timer{Interval=60000};
        if(smoke){timeout.Tick+=(_,_)=>{timeout.Stop();Close();};timeout.Start();}
        FormClosed+=(_,_)=>{timeout.Dispose();wiping?.Cancel();recovering?.Cancel();cleaning?.Cancel();benchmarking?.Cancel();scanning?.Cancel();};
        Text="Mylean";Icon=System.Drawing.Icon.ExtractAssociatedIcon(Application.ExecutablePath); Width=1280;Height=840;MinimumSize=new System.Drawing.Size(720,520);Controls.Add(view);Shown+=async (_,_)=>{
          try{
            view.CreationProperties=new(){UserDataFolder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Myleaner",Elevated()?"WebView-admin":"WebView")};
            await view.EnsureCoreWebView2Async();
            view.CoreWebView2.Settings.AreDevToolsEnabled=false;
            bool lastDark=DarkSystem();var themeWatch=new System.Windows.Forms.Timer{Interval=1000};
            themeWatch.Tick+=async (_,_)=>{bool dark=DarkSystem();if(dark!=lastDark){lastDark=dark;try{await view.ExecuteScriptAsync("window.nativeThemeChanged && window.nativeThemeChanged("+(dark?"true":"false")+")");}catch{}}};
            FormClosed+=(_,_)=>themeWatch.Dispose();themeWatch.Start();
            view.CoreWebView2.NewWindowRequested+=(_,e)=>e.Handled=true;
            bool initialNavigation=true;
            view.CoreWebView2.NavigationStarting+=(_,e)=>{if(initialNavigation&&(e.Uri=="about:blank"||e.Uri.StartsWith("data:text/html",StringComparison.OrdinalIgnoreCase))){initialNavigation=false;return;}e.Cancel=true;};
            view.CoreWebView2.FrameNavigationStarting+=(_,e)=>e.Cancel=true;
            view.CoreWebView2.PermissionRequested+=(_,e)=>e.State=Microsoft.Web.WebView2.Core.CoreWebView2PermissionState.Deny;
            view.CoreWebView2.DownloadStarting+=(_,e)=>e.Cancel=true;
            bool smokeRiskAccepted=false;
            bool RiskAccepted()=>smoke?smokeRiskAccepted:Equals(Microsoft.Win32.Registry.GetValue(@"HKEY_CURRENT_USER\Software\Myleaner","AcceptedRisk",""),"data-loss-v1");
            view.CoreWebView2.WebMessageReceived+=async (_,e)=>{
              if(e.Source!="about:blank"&&!e.Source.StartsWith("data:text/html",StringComparison.OrdinalIgnoreCase))return;
              if(e.WebMessageAsJson.Length>4*1024*1024)return;
              using var doc=JsonDocument.Parse(e.WebMessageAsJson);var m=doc.RootElement.Clone();int n=m.GetProperty("n").GetInt32();
              if(m.GetProperty("op").GetString()=="scanCancel"){scanning?.Cancel();Reply(n,true,null);return;}
              if(m.GetProperty("op").GetString()=="benchmarkCancel"){benchmarking?.Cancel();Reply(n,true,null);return;}
              if(m.GetProperty("op").GetString()=="cleanupCancel"){cleaning?.Cancel();Reply(n,true,null);return;}
              if(m.GetProperty("op").GetString()=="recoveryCancel"){recovering?.Cancel();Reply(n,true,null);return;}
              if(m.GetProperty("op").GetString()=="wipeCancel"){wiping?.Cancel();Reply(n,true,null);return;}
              // Read-only telemetry must never reserve the file-operation lock.
              if(m.GetProperty("op").GetString()=="systemMetrics"){
                if(!RiskAccepted()||busy||metricsBusy){Reply(n,null,"Operacja w toku.");return;}
                metricsBusy=true;try{Reply(n,await Task.Run(()=>SystemMetrics.Read()),null);}catch(Exception ex){Reply(n,null,ex.Message);}finally{metricsBusy=false;}return;
              }
              // Advisory cache inspection reads only the persisted cache, not the live scan or cleanup state.
              if(m.GetProperty("op").GetString()=="scanCacheStatus"){
                if(!RiskAccepted()){Reply(n,null,"Najpierw zaakceptuj ostrzeżenie o ryzyku utraty danych.");return;}
                try{using var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\Myleaner");string last=key?.GetValue("LastScanFolder") as string??"";Reply(n,await Task.Run(()=>new {available=new WindowsScanCache(last,false).Available(last)}),null);}catch(Exception ex){Reply(n,null,ex.Message);}return;
              }
              if(busy){Reply(n,null,"Operacja w toku.");return;}busy=true;
              try{
                string op=m.GetProperty("op").GetString()!;var args=m.GetProperty("args").EnumerateArray().Select(a=>a.GetString()!).ToArray();
                object? result;
                if(op=="riskGet")result=args.Length==1&&args[0]=="data-loss-v1"&&RiskAccepted();
                else if(op=="riskAccept"){if(args.Length!=1||args[0]!="data-loss-v1")throw new IOException("Nieprawidłowa wersja ostrzeżenia.");if(smoke)smokeRiskAccepted=true;else{using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");key.SetValue("AcceptedRisk","data-loss-v1");}result=true;}
                else if(op!="languageGet"&&op!="languageSet"&&op!="themeGet"&&op!="themeSet"&&!RiskAccepted())throw new IOException("Najpierw zaakceptuj ostrzeżenie o ryzyku utraty danych.");
                else if(op=="languageGet")result=LocaleText.Language();
                else if(op=="languageSet"){LocaleText.Set(args[0]);result=true;}
                else if(op=="themeGet")result=new{mode=ThemeMode(),dark=DarkSystem()};
                else if(op=="themeSet"){if(args[0]!="system"&&args[0]!="light"&&args[0]!="dark")throw new IOException("Nieznany motyw.");using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");key.SetValue("Theme",args[0]);result=true;}
                else if(op=="checkUpdate")result=await SystemMetrics.CheckUpdate();
                else if(op=="openDownloadPage"){System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("https://myappz.kanik.dev/myleaner/"){UseShellExecute=true});result=true;}
                else if(op=="scanRuleBrowse"){if(args[0]=="dir"){using var dlg=new FolderBrowserDialog();result=dlg.ShowDialog(this)==DialogResult.OK?dlg.SelectedPath:null;}else if(args[0]=="file"){using var dlg=new OpenFileDialog{CheckFileExists=true,Filter="All files|*.*"};result=dlg.ShowDialog(this)==DialogResult.OK?dlg.FileName:null;}else throw new IOException("Nieprawidłowy typ wykluczenia.");}
                else if(op=="scanRulesGet"){using var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\Myleaner");result=key?.GetValue("ScanRules") as string??"[]";}
                else if(op=="scanRulesSet"){new WindowsScanRules(args[0]);using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");key.SetValue("ScanRules",args[0]);files.ResetScan();cleanup.Reset();result=true;}
                else if(op=="historyGet"){using var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\Myleaner");result=key?.GetValue("OperationHistory") as string??"[]";}
                else if(op=="historySet"){if(args[0].Length>32768)throw new IOException("Historia jest zbyt duża.");using var json=JsonDocument.Parse(args[0]);if(json.RootElement.ValueKind!=JsonValueKind.Array||json.RootElement.GetArrayLength()>50)throw new IOException("Nieprawidłowa historia.");using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");key.SetValue("OperationHistory",args[0]);result=true;}
                else if(op=="recoveryInfo")result=new{configured=recovery.Configured,deepConfigured=recovery.DeepConfigured,drives=recovery.Drives(),elevated=Elevated()};
                else if(op=="relaunchElevated"){
                    // Raw disk access (\\.\C:) needs administrator rights; restart elevated on the recovery page.
                    try{System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(Environment.ProcessPath!,"--page-recovery"){UseShellExecute=true,Verb="runas"});result=true;BeginInvoke((Action)Close);}
                    catch(System.ComponentModel.Win32Exception uac)when(uac.NativeErrorCode==1223){result=false;}
                }
                
                else if(op=="recoveryDeep"){
                    bool image=args[0]=="image";
                    if(image){using var input=new OpenFileDialog{Filter="Obrazy RAW (*.img;*.dd;*.raw)|*.img;*.dd;*.raw",CheckFileExists=true};if(input.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}recovery.SelectImage(input.FileName,0);}
                    else recovery.SelectDrive(args[0]);
                    using var dlg=new FolderBrowserDialog{Description=LocaleText.T("Wybierz inny fizyczny nośnik dla odzyskanych danych")};
                    if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}
                    using var token=new CancellationTokenSource();recovering=token;
                    try{result=await Task.Run(()=>recovery.DeepRestore(dlg.SelectedPath,args[1],image,token.Token,p=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.deepRecoveryProgress("+JsonSerializer.Serialize(p)+")");}));}));}finally{recovering=null;}
                }
                else if(op=="recoveryScan"){if(args[0]=="image"){using var dlg=new OpenFileDialog{Filter="Obrazy RAW (*.img;*.dd;*.raw)|*.img;*.dd;*.raw",CheckFileExists=true};if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}recovery.SelectImage(dlg.FileName,long.Parse(args[1]));}else recovery.SelectDrive(args[0]);using var token=new CancellationTokenSource();recovering=token;try{result=await Task.Run(()=>recovery.Scan(token.Token));}finally{recovering=null;}}
                else if(op=="recoveryRestore"){using var dlg=new FolderBrowserDialog{Description=LocaleText.T("Wybierz inny wolumin docelowy")};if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}using var token=new CancellationTokenSource();recovering=token;try{result=await Task.Run(()=>recovery.Restore(args,dlg.SelectedPath,token.Token));}finally{recovering=null;}}
                else if(op=="trashList")result=cleanup.Trash(files.DiskRoot);
                else if(op=="windowsCleanup"){
                    using var token=new CancellationTokenSource();cleaning=token;
                    try{result=await Task.Run(()=>cleanup.Run(files,args,token.Token,p=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.windowsCleanupProgress("+JsonSerializer.Serialize(p)+")");}));}));}finally{cleaning=null;}
                }
                else if(op=="benchmarkStart"){
                    using var dlg=new FolderBrowserDialog{Description=LocaleText.T("Wybierz katalog na dysku do testowania")};
                    if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}
                    using var token=new CancellationTokenSource();benchmarking=token;
                    try{result=await Task.Run(()=>BenchmarkEngine.Run(dlg.SelectedPath,int.Parse(args[0]),token.Token,p=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.benchmarkProgress("+JsonSerializer.Serialize(p)+")");}));}));}finally{benchmarking=null;}
                }
                else if(op=="diskHealth")result=await Task.Run(()=>DiskHealth.Read());
                else if(op=="wipeCapacity")result=wipe.Capacity();
                else if(op=="wipe"){using var token=new CancellationTokenSource();wiping=token;try{result=await Task.Run(()=>wipe.Run(long.Parse(args[0]),args[1].Split(','),bool.Parse(args[2]),token.Token,p=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.wipeProgress("+JsonSerializer.Serialize(p)+")");}));}));}finally{wiping=null;}}
                else if(op=="scan"){using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");using var dlg=new FolderBrowserDialog{Description=LocaleText.Language()=="en"?"Choose a drive or folder to scan":"Wybierz dysk lub folder do skanowania",UseDescriptionForTitle=true};var last=key.GetValue("LastScanFolder") as string;if(last!=null&&Directory.Exists(last))dlg.SelectedPath=last;if(dlg.ShowDialog(this)!=DialogResult.OK){result=null;}else{key.SetValue("LastScanFolder",dlg.SelectedPath);cleanup.Reset();string rules=key.GetValue("ScanRules") as string??"[]";using var token=new CancellationTokenSource();scanning=token;try{result=await Task.Run(()=>files.Scan(dlg.SelectedPath,args.FirstOrDefault()=="full",rules,token.Token,progress=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.scanProgress("+JsonSerializer.Serialize(progress)+")");}));}));}catch(OperationCanceledException){files.ResetScan();result=null;}finally{scanning=null;}}}
                else if(op=="view"){await Task.Yield();using var preview=new PreviewWindow(files.ForPreview(args[0],args.Length>1&&args[1]=="vault"));result=preview.ShowDialog(this)==DialogResult.OK;}
                else result=await Task.Run<object?>(()=>op switch{"capacity"=>files.Capacity(),"equal"=>files.Compare(args[0],args[1]),"zip"=>files.ZipDiff(args[0],args[1]),"purge"=>files.Purge(args[0]),"preview"=>files.Preview(args[0]),"move"=>files.Move(args[0],args[1]),"moveVersion"=>files.Move(args[0],args[1],true),"vault"=>files.Quarantine(),"restore"=>files.Restore(args[0]),_=>throw new IOException()});
                Reply(n,result,null);
              }catch(Exception ex){Reply(n,null,ex.Message);}finally{busy=false;}
            };
            if(smoke)view.CoreWebView2.NavigationCompleted+=async (_,e)=>{
                if(!e.IsSuccess)return;
                try{
                    async Task<bool> WaitFor(string expression){
                        for(int i=0;i<100;i++){if(await view.ExecuteScriptAsync(expression)=="true")return true;await Task.Delay(100);}
                        return false;
                    }
                    bool warning=await WaitFor("Boolean(document.querySelector('#dialog.risk-dialog[open]')) && document.querySelectorAll('.tool-tile').length===0");
                    bool disabled=warning&&await WaitFor("Boolean(document.querySelector('#actions button:disabled'))");
                    if(!disabled){Result=5;Close();return;}
                    await view.ExecuteScriptAsync("document.querySelector('#actions input[type=checkbox]').click();document.querySelector('#actions button').click()");
                    bool ok=await WaitFor("document.querySelectorAll('.tool-tile').length===4 && !document.querySelector('#dialog[open]') && !document.querySelector('#nav') && !document.querySelector('.scan-action')");
                    Result=ok&&smokeRiskAccepted&&PreviewWindow.CheckImage(this)?0:5;
                }catch{Result=5;}Close();
            };
            using var s=Assembly.GetExecutingAssembly().GetManifestResourceStream("Myleaner.index")!;using var r=new StreamReader(s);if(startRecovery)await view.CoreWebView2.AddScriptToExecuteOnDocumentCreatedAsync("window.myleanerStartTab='Odzyskiwanie plików'");view.NavigateToString(r.ReadToEnd());
          }catch(Exception ex){if(!smoke)MessageBox.Show(ex.Message,"Myleaner");Close();}
        };
    }
    static object ReadRecycleBin(){
        var rows=new List<object>();bool partial=false;
        try{
            var type=Type.GetTypeFromProgID("Shell.Application")??throw new IOException("Kosz niedostępny.");
            dynamic shell=Activator.CreateInstance(type)!;
            dynamic bin=shell.NameSpace(10);if(bin==null)throw new IOException("Kosz niedostępny.");
            dynamic items=bin.Items();int count=items.Count;
            for(int i=0;i<count;i++){
                try{dynamic item=items.Item(i);if((bool)item.IsFolder){partial=true;continue;}
                    string path=(string)item.Path;long size=Convert.ToInt64(item.Size);
                    rows.Add(new{name=(string)item.Name,path,size});
                }catch{partial=true;}
            }
            return new{rows,scope=partial?"Dostępne pliki kosza Windows; nie wszystkie elementy lub katalogi udało się odczytać.":"Pliki widoczne w koszu Windows."};
        }catch(Exception ex){return new{rows,scope="Nie można odczytać kosza: "+ex.Message};}
    }
    void Reply(int n,object? value,string? error)=>view.CoreWebView2.PostWebMessageAsJson(JsonSerializer.Serialize(new{n,value,error}));
}