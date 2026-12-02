using System.Text.Json;
namespace Myleaner;
sealed class WindowsScanRules
{
    readonly HashSet<string> files=new(StringComparer.OrdinalIgnoreCase),dirs=new(StringComparer.OrdinalIgnoreCase);
    public WindowsScanRules(string json)
    {
        if(json.Length>65536)throw new IOException("Zbyt wiele wykluczeń.");
        using var doc=JsonDocument.Parse(json);if(doc.RootElement.ValueKind!=JsonValueKind.Array||doc.RootElement.GetArrayLength()>500)throw new IOException("Nieprawidłowe wykluczenia.");
        foreach(var row in doc.RootElement.EnumerateArray()){
            string raw=row.GetProperty("path").GetString()??"",kind=row.GetProperty("kind").GetString()??"";
            if(raw.Length>4096||!Path.IsPathFullyQualified(raw))throw new IOException("Nieprawidłowa ścieżka wykluczenia.");
            var path=Path.TrimEndingDirectorySeparator(Path.GetFullPath(raw));
            if(kind=="file")files.Add(path);else if(kind=="dir")dirs.Add(path);else throw new IOException("Nieprawidłowy typ wykluczenia.");
        }
    }
    public bool Contains(string path){
        path=Path.TrimEndingDirectorySeparator(Path.GetFullPath(path));if(files.Contains(path))return true;
        for(string? d=path;d!=null;d=Path.GetDirectoryName(d))if(dirs.Contains(d))return true;
        return false;
    }
}
