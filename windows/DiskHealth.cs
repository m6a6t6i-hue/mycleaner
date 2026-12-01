using System.Diagnostics;
using System.Text;
using System.Text.Json;
namespace Myleaner;

static class DiskHealth {
    // No disk identifier or command comes from the WebView. Read-only system query.
    const string Script = """
$ErrorActionPreference='Stop'
$ProgressPreference='SilentlyContinue'
$WarningPreference='SilentlyContinue'
[Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false)
$env:PSModulePath=Join-Path $PSHOME 'Modules'
Import-Module Storage -ErrorAction Stop
$rows=@(Get-PhysicalDisk -ErrorAction Stop | Select-Object -First 64 | ForEach-Object {
  $p=$_
  $r=$null
  try { $r=Get-StorageReliabilityCounter -PhysicalDisk $p -ErrorAction Stop | Select-Object -First 1 } catch {}
  [pscustomobject]@{
    name=[string]$p.FriendlyName
    size=$p.Size
    media=[string]$p.MediaType
    bus=[string]$p.BusType
    health=[string]$p.HealthStatus
    operational=(@($p.OperationalStatus | ForEach-Object { [string]$_ }) -join ', ')
    counters=($null -ne $r)
    temperature=$r.Temperature
    temperatureMax=$r.TemperatureMax
    wear=$r.Wear
    hours=$r.PowerOnHours
    readErrors=$r.ReadErrorsUncorrected
    writeErrors=$r.WriteErrorsUncorrected
  }
})
ConvertTo-Json -InputObject $rows -Depth 3 -Compress
""";
    public record Disk(string name,long? size,string media,string bus,string health,string operational,bool counters,long? temperature,long? temperatureMax,long? wear,long? hours,string? readErrors,string? writeErrors);
    static string Str(JsonElement e,string key,int max=160){
        if(!e.TryGetProperty(key,out var v)||v.ValueKind!=JsonValueKind.String)return "";
        var s=v.GetString()??"";return new string(s.Where(c=>!char.IsControl(c)).Take(max).ToArray());
    }
    static long? Number(JsonElement e,string key,long min,long max){
        if(!e.TryGetProperty(key,out var v)||v.ValueKind!=JsonValueKind.Number||!v.TryGetInt64(out long n)||n<min||n>max)return null;
        return n;
    }
    static string? Counter(JsonElement e,string key){
        if(!e.TryGetProperty(key,out var v)||v.ValueKind!=JsonValueKind.Number||!v.TryGetUInt64(out ulong n)||n==ulong.MaxValue)return null;
        return n.ToString(System.Globalization.CultureInfo.InvariantCulture);
    }
    public static Disk[] Parse(string json){
        using var d=JsonDocument.Parse(json);
        if(d.RootElement.ValueKind!=JsonValueKind.Array||d.RootElement.GetArrayLength()>64)throw new IOException("Nieprawidłowa odpowiedź dostawcy pamięci.");
        return d.RootElement.EnumerateArray().Select(e=>{
            if(e.ValueKind!=JsonValueKind.Object)throw new IOException("Nieprawidłowy rekord dysku.");
            bool ok=e.TryGetProperty("counters",out var c)&&c.ValueKind==JsonValueKind.True;
            var name=Str(e,"name");
            return new Disk(name.Length==0?"Nośnik fizyczny":name,Number(e,"size",1,long.MaxValue),Str(e,"media"),Str(e,"bus"),Str(e,"health"),Str(e,"operational"),ok,
              ok?Number(e,"temperature",1,150):null,ok?Number(e,"temperatureMax",1,150):null,
              ok?Number(e,"wear",0,254):null,ok?Number(e,"hours",0,65534):null,
              ok?Counter(e,"readErrors"):null,ok?Counter(e,"writeErrors"):null);
        }).ToArray();
    }
    static object[] Volumes(){
        var rows=new List<object>();
        foreach(var d in DriveInfo.GetDrives()){
            if(d.DriveType!=DriveType.Fixed&&d.DriveType!=DriveType.Removable)continue;
            try{if(d.IsReady)rows.Add(new{name=d.Name,state="mounted",format=d.DriveFormat,total=d.TotalSize,free=d.AvailableFreeSpace,removable=d.DriveType==DriveType.Removable});
                else rows.Add(new{name=d.Name,state="unavailable",removable=d.DriveType==DriveType.Removable});}
            catch{rows.Add(new{name=d.Name,state="unavailable",removable=d.DriveType==DriveType.Removable});}
        }
        return rows.ToArray();
    }
    public static async Task<object> Read(){
        var volumes=Volumes();Disk[] disks=Array.Empty<Disk>();string? error=null;
        try{
            string exe=Path.Combine(Environment.SystemDirectory,"WindowsPowerShell","v1.0","powershell.exe");
            if(!File.Exists(exe))throw new IOException("Systemowy PowerShell jest niedostępny.");
            var psi=new ProcessStartInfo(exe){UseShellExecute=false,CreateNoWindow=true,RedirectStandardOutput=true,RedirectStandardError=true,StandardOutputEncoding=Encoding.UTF8,StandardErrorEncoding=Encoding.UTF8,WorkingDirectory=Environment.SystemDirectory};
            foreach(string arg in new[]{"-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",Convert.ToBase64String(Encoding.Unicode.GetBytes(Script))})psi.ArgumentList.Add(arg);
            using var p=new Process{StartInfo=psi};if(!p.Start())throw new IOException("Nie uruchomiono diagnostyki.");
            var stdout=p.StandardOutput.ReadToEndAsync();var stderr=p.StandardError.ReadToEndAsync();
            using var timeout=new CancellationTokenSource(TimeSpan.FromSeconds(25));
            try{await p.WaitForExitAsync(timeout.Token);await Task.WhenAll(stdout,stderr).WaitAsync(timeout.Token);}
            catch(OperationCanceledException){try{if(!p.HasExited)p.Kill(true);}catch{}throw new IOException("Przekroczono czas odczytu parametrów dysku.");}
            if(p.ExitCode!=0)throw new IOException("Dostawca pamięci Windows odmówił odczytu. Dane mogą wymagać uprawnień administratora lub obsługi przez sterownik.");
            if(stdout.Result.Length>262144)throw new IOException("Zbyt duża odpowiedź diagnostyczna.");
            disks=Parse(stdout.Result);
        }catch(Exception ex){error=ex.Message;}
        return new{source="Windows Storage Management",physical=disks,volumes,error,at=DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()};
    }
    public static int SelfTest(){
        var d=Parse("""[{"name":"Fixture","size":1000,"health":"Healthy","counters":true,"temperature":42,"wear":0,"hours":123,"readErrors":18446744073709551614,"writeErrors":0},{"name":"Unknown","counters":false,"temperature":50,"wear":20},{"name":"Sentinels","counters":true,"temperature":0,"wear":255,"hours":65535,"readErrors":18446744073709551615}]""");
        if(d.Length!=3||d[0].temperature!=42||d[0].wear!=0||d[0].readErrors!="18446744073709551614"||d[1].temperature!=null||d[1].wear!=null||d[2].temperature!=null||d[2].wear!=null||d[2].hours!=null||d[2].readErrors!=null)return 31;
        try{Parse("{}");return 32;}catch(IOException){}
        return 0;
    }
}
