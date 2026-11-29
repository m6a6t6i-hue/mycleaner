using System.IO.Compression;
namespace Myleaner;
static class Archives
{
    public static object Diff(string a,string b) {
        using var x=ZipFile.OpenRead(a);using var y=ZipFile.OpenRead(b);
        var left=Index(x);var right=Index(y);
        var rows=new List<object>();
        foreach(var name in left.Keys.Union(right.Keys).Order()){
            var l=left.GetValueOrDefault(name);var r=right.GetValueOrDefault(name);
            string status;
            if(l==null)status="Tylko w B";
            else if(r==null)status="Tylko w A";
            else if(l.Length!=r.Length)status="Zmieniono";
            else{using var s=l.Open();using var t=r.Open();status=Files.Equal(s,t)?"Bez zmian":"Zmieniono";}
            rows.Add(new{path=name,status});
        }
        return rows;
    }
    static Dictionary<string,ZipArchiveEntry> Index(ZipArchive z) {
        if(z.Entries.Count>10000)throw new IOException("Archiwum przekracza limit 10 000 wpisów.");
        var map=new Dictionary<string,ZipArchiveEntry>();long total=0;
        foreach(var e in z.Entries){total=checked(total+e.Length);if(total>1L<<30)throw new IOException("Limit analizy wynosi 1 GiB na archiwum.");
            if(!map.TryAdd(e.FullName,e))throw new IOException("Powtarzające się ścieżki w paczce.");}
        return map;
    }
}