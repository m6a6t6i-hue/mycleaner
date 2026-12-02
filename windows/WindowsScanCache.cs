using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
namespace Myleaner;

sealed class WindowsScanCache
{
    const int Limit=50000;
    const long MaxBytes=32L*1024*1024;
    internal sealed record Entry(Native.Identity Identity,string Hash);
    readonly string file;
    readonly Dictionary<string,Entry> previous=new(StringComparer.OrdinalIgnoreCase),next=new(StringComparer.OrdinalIgnoreCase);
    public WindowsScanCache(string root,bool full)
    {
        file=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Myleaner","scan-cache-v1.json");
        if(full)return;
        try{
            var info=new FileInfo(file);if(!info.Exists||info.Length>MaxBytes)return;
            var data=JsonSerializer.Deserialize<Dictionary<string,Entry>>(File.ReadAllText(file));
            if(data==null||data.Count>Limit)return;
            foreach(var pair in data)if(pair.Value!=null&&pair.Value.Identity!=null&&pair.Value.Hash!=null&&pair.Value.Hash.Length==64&&pair.Value.Hash.All(Uri.IsHexDigit))previous[pair.Key]=pair.Value;
        }catch{previous.Clear();}
    }
    public bool Available(string root){
        if(string.IsNullOrWhiteSpace(root)||!Directory.Exists(root))return false;
        string prefix=Path.TrimEndingDirectorySeparator(Path.GetFullPath(root))+Path.DirectorySeparatorChar;
        if(prefix.Length>=2&&prefix[^2]==Path.DirectorySeparatorChar)prefix=prefix[..^1];
        return previous.Any(p=>p.Value.Identity.change>0&&p.Key.StartsWith(prefix,StringComparison.OrdinalIgnoreCase));
    }
    public string? Match(string path,Native.Identity identity)=>identity.change>0&&previous.TryGetValue(path,out var entry)&&entry.Identity==identity?entry.Hash:null;
    public void Add(string path,Native.Identity identity,string hash){if(next.Count<Limit&&identity.change>0)next[path]=new(identity,hash);}
    public void Save()
    {
        string? temp=null;
        try{
            Directory.CreateDirectory(Path.GetDirectoryName(file)!);temp=file+"."+Guid.NewGuid().ToString("N")+".tmp";
            using(var output=new FileStream(temp,FileMode.CreateNew,FileAccess.Write,FileShare.None)){JsonSerializer.Serialize(output,next);output.Flush(true);}
            if(new FileInfo(temp).Length<=MaxBytes)File.Move(temp,file,true);
        }catch{}finally{if(temp!=null)try{File.Delete(temp);}catch{}}
    }
}
