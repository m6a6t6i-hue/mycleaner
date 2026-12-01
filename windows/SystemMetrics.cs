using System.Runtime.InteropServices;
using System.Text.Json;
namespace Myleaner;
static class SystemMetrics {
    [StructLayout(LayoutKind.Sequential)]struct Mem {public uint length,load;public ulong total,available,pageTotal,pageAvailable,virtualTotal,virtualAvailable,extended;}
    [DllImport("kernel32.dll")]static extern bool GlobalMemoryStatusEx(ref Mem m);
    [DllImport("kernel32.dll")]static extern bool GetSystemTimes(out long idle,out long kernel,out long user);
    static long previousIdle,previousTotal;static bool sampled;
    static IntPtr query,counter;static bool gpuStarted;
    [DllImport("pdh.dll",CharSet=CharSet.Unicode)]static extern uint PdhOpenQuery(string? source,IntPtr data,out IntPtr query);
    [DllImport("pdh.dll",CharSet=CharSet.Unicode)]static extern uint PdhAddEnglishCounter(IntPtr query,string path,IntPtr data,out IntPtr counter);
    [DllImport("pdh.dll")]static extern uint PdhCollectQueryData(IntPtr query);
    [DllImport("pdh.dll")]static extern uint PdhCloseQuery(IntPtr query);
    [DllImport("pdh.dll",CharSet=CharSet.Unicode)]static extern uint PdhGetFormattedCounterArray(IntPtr counter,uint format,ref uint bytes,ref uint count,IntPtr items);
    [StructLayout(LayoutKind.Sequential)]struct CounterValue {public uint status;public double value;}
    [StructLayout(LayoutKind.Sequential)]struct CounterItem {public IntPtr name;public CounterValue value;}
    static double? Gpu(){
        try{
            if(query==IntPtr.Zero){
                if(PdhOpenQuery(null,IntPtr.Zero,out query)!=0)return null;
                if(PdhAddEnglishCounter(query,@"\GPU Engine(*)\Utilization Percentage",IntPtr.Zero,out counter)!=0){PdhCloseQuery(query);query=IntPtr.Zero;return null;}
            }
            if(PdhCollectQueryData(query)!=0)return null;if(!gpuStarted){gpuStarted=true;return null;}
            uint bytes=0,count=0;if(PdhGetFormattedCounterArray(counter,0x200,ref bytes,ref count,IntPtr.Zero)!=0x800007D2||bytes==0||bytes>8*1024*1024)return null;
            IntPtr mem=Marshal.AllocHGlobal((int)bytes);try{
                if(PdhGetFormattedCounterArray(counter,0x200,ref bytes,ref count,mem)!=0)return null;
                var sums=new Dictionary<string,double>();int stride=Marshal.SizeOf<CounterItem>();
                for(int i=0;i<count&&((long)i+1)*stride<=bytes;i++){
                    var item=Marshal.PtrToStructure<CounterItem>(IntPtr.Add(mem,i*stride));if(item.value.status>1||!double.IsFinite(item.value.value)||item.value.value<0)continue;
                    string name=Marshal.PtrToStringUni(item.name)??"";int at=name.IndexOf("luid_",StringComparison.OrdinalIgnoreCase);if(at<0)continue;string engine=name[at..];sums[engine]=sums.GetValueOrDefault(engine)+item.value.value;
                }
                return sums.Count==0?null:Math.Clamp(sums.Values.Max(),0,100);
            }finally{Marshal.FreeHGlobal(mem);}
        }catch{return null;}
    }
    public static object Read(){
        double? cpu=null;if(GetSystemTimes(out long idle,out long kernel,out long user)){long total=kernel+user,dt=total-previousTotal,di=idle-previousIdle;if(sampled&&dt>0&&di>=0)cpu=Math.Clamp(100.0*(dt-di)/dt,0,100);sampled=true;previousIdle=idle;previousTotal=total;}
        var m=new Mem{length=(uint)Marshal.SizeOf<Mem>()};bool ok=GlobalMemoryStatusEx(ref m);
        var volumes=new List<object>();foreach(var disk in DriveInfo.GetDrives()){try{if(disk.IsReady&&(disk.DriveType==DriveType.Fixed||disk.DriveType==DriveType.Removable))volumes.Add(new{name=disk.Name,total=disk.TotalSize,free=disk.AvailableFreeSpace});}catch{}}
        return new{cpu,gpu=Gpu(),ramTotal=ok?m.total:0UL,ramFree=ok?m.available:0UL,volumes};
    }
    public static async Task<object> CheckUpdate(){
        using var client=new System.Net.Http.HttpClient(new System.Net.Http.HttpClientHandler{AllowAutoRedirect=false}){Timeout=TimeSpan.FromSeconds(8)};
        using var response=await client.GetAsync("https://myappz.kanik.dev/versions.json",System.Net.Http.HttpCompletionOption.ResponseHeadersRead);response.EnsureSuccessStatusCode();
        await using var stream=await response.Content.ReadAsStreamAsync();using var data=new MemoryStream();var buf=new byte[4096];int n;while((n=await stream.ReadAsync(buf))>0){if(data.Length+n>131072)throw new IOException("Invalid update metadata");data.Write(buf,0,n);}
        using var doc=JsonDocument.Parse(data.ToArray());string? version=null;if(doc.RootElement.TryGetProperty("myleaner-windows",out var row)&&row.TryGetProperty("version",out var v)&&v.ValueKind==JsonValueKind.String)version=v.GetString();return new{version};
    }
}
