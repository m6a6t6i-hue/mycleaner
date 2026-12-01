using System.Security.Cryptography;
using System.Reflection;
using System.Text.Json;
using Microsoft.Web.WebView2.WinForms;

namespace Myleaner;
static class Program
{
    [STAThread] static int Main(string[] args)
    {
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
            var temp=Directory.CreateTempSubdirectory("Myleaner-test");
            try {
                string p=Path.Combine(temp.FullName,"source.txt"),q=Path.Combine(temp.FullName,"moved.txt");
                File.WriteAllText(p,"fixture");
                Native.CheckStreams(p);
                using(var stream=Native.OpenForMove(p))Native.Rename(stream,q);
                if(File.Exists(p)||File.ReadAllText(q)!="fixture")return 2;
                using(var stream=Native.OpenForMove(q))Native.DeleteChecked(stream);
                return File.Exists(q)?3:0;
            }finally{temp.Delete(true);}
        }
        ApplicationConfiguration.Initialize();
        using var window=new Window(args.Contains("--ui-test"));Application.Run(window);
        return window.Result;
    }
}
record Item(string id,string path,long size,long time,string hash,bool eligible,bool versionEligible);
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
    string root="";
    public object Capacity(){
        var drive=new DriveInfo(Path.GetPathRoot(root.Length>0?root:Environment.SystemDirectory)!);
        return new {label="Dysk "+drive.Name,total=drive.TotalSize,free=drive.AvailableFreeSpace};
    }
    Dictionary<string,Item> items=new();
    static bool Plain(string p)=>(File.GetAttributes(p)&(FileAttributes.ReparsePoint|FileAttributes.System|FileAttributes.Hidden|FileAttributes.ReadOnly|FileAttributes.Offline|FileAttributes.Encrypted))==0;
    static FileStream Open(string p)=>new(p,FileMode.Open,FileAccess.Read,FileShare.Read,131072,FileOptions.SequentialScan);
    public object Scan(string folder) {
        root=folder; items.Clear(); int skipped=0;
        var dirs=new Stack<string>(); dirs.Push(root);
        bool downloads=string.Equals(root,Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),"Downloads"),StringComparison.OrdinalIgnoreCase);
        while(dirs.Count>0) {
            var dir=dirs.Pop();
            try {
                if(Unsafe(dir)) {skipped++;continue;}
                if (Directory.Exists(Path.Combine(dir,".git")) || File.Exists(Path.Combine(dir,".git")) || File.Exists(Path.Combine(dir,"package.json")) || File.Exists(Path.Combine(dir,"settings.gradle")) || File.Exists(Path.Combine(dir,"pyproject.toml")) || Directory.Exists(Path.Combine(dir,"ProjectSettings"))) {skipped++;continue;}
                foreach(string p in Directory.GetFileSystemEntries(dir)) try {
                    if(!Plain(p)){skipped++;continue;}
                    if(Directory.Exists(p)){dirs.Push(p);continue;}
                    var f=new FileInfo(p);using var stream=Open(p);
                    string hash=Convert.ToHexString(SHA256.HashData(stream)); string id=Guid.NewGuid().ToString("N");
                    // Only loose numbered downloads may become candidates.
                    bool eligible=downloads && dir==root && System.Text.RegularExpressions.Regex.IsMatch(f.Name,@"(?: *\([1-9][0-9]{0,2}\))+\.(pdf|txt|docx|xlsx|jpg|jpeg|png|mp3|mp4|msi|exe)$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
                    if(eligible){try{Native.CheckStreams(p);}catch(IOException){eligible=false;}}
                    bool manual=downloads && dir==root && VersionKey(f.Name)!=null && stream.Length<=32768;
                    items[id]=new(id,Path.GetRelativePath(root,p),stream.Length,new DateTimeOffset(f.LastWriteTimeUtc).ToUnixTimeMilliseconds(),hash,eligible,manual);
                } catch(Exception){skipped++;}
            } catch(Exception){skipped++;}
        }
        return new {files=items.Values.ToArray(),skipped,root};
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
    string Vault=>Path.Combine(root,".myleaner-quarantine");
    void CheckVault() {
        if(!string.Equals(root,Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.UserProfile),"Downloads"),StringComparison.OrdinalIgnoreCase)||Unsafe(root)) throw new IOException("Chroniona lokalizacja.");
        if(Directory.Exists(Vault)&&(File.GetAttributes(Vault)&FileAttributes.ReparsePoint)!=0)throw new IOException("Nieprawidłowa kwarantanna.");
    }
    static string? VersionKey(string name) {
        var m=System.Text.RegularExpressions.Regex.Match(name,@"^(.+?)[ _.-]+v?\d+(?:\.\d+)*(\.(?:txt|md|csv|json|xml))$",System.Text.RegularExpressions.RegexOptions.IgnoreCase);
        return m.Success?(m.Groups[1].Value+m.Groups[2].Value).ToLowerInvariant():null;
    }
    public object Move(string id,string keeper,bool manual=false) {
        CheckVault();var it=items[id];var keep=items[keeper];string p=PathOf(id),k=PathOf(keeper);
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
        var rows=new List<object>();if(root==""||!Directory.Exists(Vault))return rows;CheckVault();
        foreach(string d in Directory.GetDirectories(Vault))try {string id=Path.GetFileName(d);var (p,e)=FindEntry(id);rows.Add(new{id,path=Path.Combine(root,e.name),size=new FileInfo(p).Length,canPurge=!e.manual});}catch(IOException){} 
        return rows;
    }
    public object Purge(string id) {
        var (p,e)=FindEntry(id);var k=Path.Combine(root,e.keeper);
        if(e.manual||!NumberedCopyOf(e.name,k)||!Plain(k))throw new IOException("Brak potwierdzonej kopii.");
        Native.CheckStreams(p);Native.CheckStreams(k);
        using var keep=Open(k);using var source=Native.OpenForMove(p);
        if(!Equal(source,keep))throw new IOException("Kopia została zmieniona.");
        keep.Position=0;if(Convert.ToHexString(SHA256.HashData(keep))!=e.hash)throw new IOException("Kopia została zmieniona.");
        Native.DeleteChecked(source);return true;
    }
    public string ForPreview(string id,bool quarantined)=>quarantined?FindEntry(id).file:PathOf(id);
    public object Restore(string id) { var (p,e)=FindEntry(id);File.Move(p,Path.Combine(root,e.name),false);return true; }
}
class Window:Form
{
    readonly WebView2 view=new(){Dock=DockStyle.Fill};readonly Files files=new();readonly WipeEngine wipe=new();readonly RecoveryEngine recovery=new();CancellationTokenSource? recovering;CancellationTokenSource? wiping;bool busy;
    static string ThemeMode(){try{using var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\Myleaner");return key?.GetValue("Theme") as string??"system";}catch{return "system";}}
    static bool DarkSystem(){try{return (int)(Microsoft.Win32.Registry.GetValue(@"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize","AppsUseLightTheme",1)??1)==0;}catch{return false;}}
    public int Result {get;private set;}
    public Window(bool smoke){
        if(smoke)Result=4;
        var timeout=new System.Windows.Forms.Timer{Interval=60000};
        if(smoke){timeout.Tick+=(_,_)=>{timeout.Stop();Close();};timeout.Start();}
        FormClosed+=(_,_)=>{timeout.Dispose();wiping?.Cancel();recovering?.Cancel();};
        Text="Mylean";Icon=System.Drawing.Icon.ExtractAssociatedIcon(Application.ExecutablePath); Width=1120;Height=760;Controls.Add(view);Shown+=async (_,_)=>{
          try{
            view.CreationProperties=new(){UserDataFolder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Myleaner","WebView")};
            await view.EnsureCoreWebView2Async();
            view.CoreWebView2.Settings.AreDevToolsEnabled=false;
            bool lastDark=DarkSystem();var themeWatch=new System.Windows.Forms.Timer{Interval=1000};
            themeWatch.Tick+=async (_,_)=>{bool dark=DarkSystem();if(dark!=lastDark){lastDark=dark;try{await view.ExecuteScriptAsync("window.nativeThemeChanged && window.nativeThemeChanged("+(dark?"true":"false")+")");}catch{}}};
            FormClosed+=(_,_)=>themeWatch.Dispose();themeWatch.Start();
            view.CoreWebView2.NewWindowRequested+=(_,e)=>e.Handled=true;
            view.CoreWebView2.NavigationStarting+=(_,e)=>{if(e.Uri!="about:blank"&&!e.Uri.StartsWith("data:text/html",StringComparison.OrdinalIgnoreCase))e.Cancel=true;};
            view.CoreWebView2.WebMessageReceived+=async (_,e)=>{
              using var doc=JsonDocument.Parse(e.WebMessageAsJson);var m=doc.RootElement.Clone();int n=m.GetProperty("n").GetInt32();
              if(m.GetProperty("op").GetString()=="recoveryCancel"){recovering?.Cancel();Reply(n,true,null);return;}
              if(m.GetProperty("op").GetString()=="wipeCancel"){wiping?.Cancel();Reply(n,true,null);return;}
              if(busy){Reply(n,null,"Operacja w toku.");return;}busy=true;
              try{
                string op=m.GetProperty("op").GetString()!;var args=m.GetProperty("args").EnumerateArray().Select(a=>a.GetString()!).ToArray();
                object? result;
                if(op=="themeGet")result=new{mode=ThemeMode(),dark=DarkSystem()};
                else if(op=="themeSet"){if(args[0]!="system"&&args[0]!="light"&&args[0]!="dark")throw new IOException("Nieznany motyw.");using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");key.SetValue("Theme",args[0]);result=true;}
                else if(op=="historyGet"){using var key=Microsoft.Win32.Registry.CurrentUser.OpenSubKey(@"Software\Myleaner");result=key?.GetValue("OperationHistory") as string??"[]";}
                else if(op=="historySet"){if(args[0].Length>32768)throw new IOException("Historia jest zbyt duża.");using var json=JsonDocument.Parse(args[0]);if(json.RootElement.ValueKind!=JsonValueKind.Array||json.RootElement.GetArrayLength()>50)throw new IOException("Nieprawidłowa historia.");using var key=Microsoft.Win32.Registry.CurrentUser.CreateSubKey(@"Software\Myleaner");key.SetValue("OperationHistory",args[0]);result=true;}
                else if(op=="recoveryInfo")result=new{configured=recovery.Configured,deepConfigured=recovery.DeepConfigured,drives=recovery.Drives()};
                else if(op=="recoveryConfigure"){using var dlg=new OpenFileDialog{Filter="The Sleuth Kit (fls.exe)|fls.exe",CheckFileExists=true};if(dlg.ShowDialog(this)==DialogResult.OK)recovery.Configure(dlg.FileName);result=recovery.Configured;}
                else if(op=="recoveryDeepConfigure"){using var dlg=new OpenFileDialog{Filter="PhotoRec (photorec_win.exe)|photorec_win.exe",CheckFileExists=true};if(dlg.ShowDialog(this)==DialogResult.OK)recovery.ConfigureDeep(dlg.FileName);result=recovery.DeepConfigured;}
                else if(op=="recoveryDeep"){
                    bool image=args[0]=="image";
                    if(image){using var input=new OpenFileDialog{Filter="Obrazy RAW (*.img;*.dd;*.raw)|*.img;*.dd;*.raw",CheckFileExists=true};if(input.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}recovery.SelectImage(input.FileName,0);}
                    else recovery.SelectDrive(args[0]);
                    using var dlg=new FolderBrowserDialog{Description="Wybierz inny fizyczny nośnik dla odzyskanych danych"};
                    if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}
                    using var token=new CancellationTokenSource();recovering=token;
                    try{result=await Task.Run(()=>recovery.DeepRestore(dlg.SelectedPath,args[1],image,token.Token,p=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.deepRecoveryProgress("+JsonSerializer.Serialize(p)+")");}));}));}finally{recovering=null;}
                }
                else if(op=="recoveryScan"){if(args[0]=="image"){using var dlg=new OpenFileDialog{Filter="Obrazy RAW (*.img;*.dd;*.raw)|*.img;*.dd;*.raw",CheckFileExists=true};if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}recovery.SelectImage(dlg.FileName,long.Parse(args[1]));}else recovery.SelectDrive(args[0]);using var token=new CancellationTokenSource();recovering=token;try{result=await Task.Run(()=>recovery.Scan(token.Token));}finally{recovering=null;}}
                else if(op=="recoveryRestore"){using var dlg=new FolderBrowserDialog{Description="Wybierz inny wolumin docelowy"};if(dlg.ShowDialog(this)!=DialogResult.OK){Reply(n,null,null);return;}using var token=new CancellationTokenSource();recovering=token;try{result=await Task.Run(()=>recovery.Restore(args,dlg.SelectedPath,token.Token));}finally{recovering=null;}}
                else if(op=="trashList")result=ReadRecycleBin();
                else if(op=="wipeCapacity")result=wipe.Capacity();
                else if(op=="wipe"){using var token=new CancellationTokenSource();wiping=token;try{result=await Task.Run(()=>wipe.Run(long.Parse(args[0]),args[1].Split(','),bool.Parse(args[2]),token.Token,p=>{if(!IsDisposed)BeginInvoke((Action)(()=>{if(!IsDisposed)_=view.ExecuteScriptAsync("window.wipeProgress("+JsonSerializer.Serialize(p)+")");}));}));}finally{wiping=null;}}
                else if(op=="scan"){using var dlg=new FolderBrowserDialog();result=dlg.ShowDialog(this)==DialogResult.OK?await Task.Run(()=>files.Scan(dlg.SelectedPath)):null;}
                else if(op=="view"){await Task.Yield();using var preview=new PreviewWindow(files.ForPreview(args[0],args.Length>1&&args[1]=="vault"));result=preview.ShowDialog(this)==DialogResult.OK;}
                else result=await Task.Run<object?>(()=>op switch{"capacity"=>files.Capacity(),"equal"=>files.Compare(args[0],args[1]),"zip"=>files.ZipDiff(args[0],args[1]),"purge"=>files.Purge(args[0]),"preview"=>files.Preview(args[0]),"move"=>files.Move(args[0],args[1]),"moveVersion"=>files.Move(args[0],args[1],true),"vault"=>files.Quarantine(),"restore"=>files.Restore(args[0]),_=>throw new IOException()});
                Reply(n,result,null);
              }catch(Exception ex){Reply(n,null,ex.Message);}finally{busy=false;}
            };
            if(smoke)view.CoreWebView2.NavigationCompleted+=async (_,e)=>{
                if(!e.IsSuccess)return;
                var ok=await view.ExecuteScriptAsync("document.querySelectorAll('.tool-tile').length === 4 && !document.querySelector('#nav') && !document.querySelector('.scan-action')");
                Result=ok=="true"&&PreviewWindow.CheckImage(this)?0:5;Close();
            };
            using var s=Assembly.GetExecutingAssembly().GetManifestResourceStream("Myleaner.index")!;using var r=new StreamReader(s);view.NavigateToString(r.ReadToEnd());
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