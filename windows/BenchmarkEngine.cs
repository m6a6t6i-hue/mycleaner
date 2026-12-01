using System.Diagnostics;
using System.Security.Cryptography;
namespace Myleaner;

static class BenchmarkEngine {
    const int MiB=1024*1024;
    public static object Run(string folder,int mib,CancellationToken stop,Action<object> progress){
        if(mib is not (64 or 256 or 512))throw new IOException("Nieprawidłowy rozmiar testu.");
        string full=Path.GetFullPath(folder);if(!Directory.Exists(full))throw new IOException("Katalog niedostępny.");
        for(var d=new DirectoryInfo(full);d!=null;d=d.Parent)if((d.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Katalog zawiera przekierowanie.");
        var drive=new DriveInfo(Path.GetPathRoot(full)!);
        if(!drive.IsReady||drive.DriveType is not (DriveType.Fixed or DriveType.Removable))throw new IOException("Wybierz lokalny dysk.");
        long bytes=(long)mib*MiB,reserve=Math.Max(1024L*MiB,drive.TotalSize/20);
        if(drive.AvailableFreeSpace<bytes+reserve)throw new IOException("Za mało wolnego miejsca na bezpieczny test.");
        byte[] data=RandomNumberGenerator.GetBytes(8*MiB),buffer=new byte[MiB];
        string work=Path.Combine(full,"Mylean-benchmark-"+Guid.NewGuid().ToString("N")+".tmp");
        long written=0,read=0,last=0;double writeMs=0,readMs=0;bool cleaned=false,created=false;string? error=null;
        var clock=Stopwatch.StartNew();
        void Report(string phase,long done){if(clock.ElapsedMilliseconds-last>=250||done==bytes||done==2*bytes){last=clock.ElapsedMilliseconds;progress(new{phase,done,total=2*bytes});}}
        try{
            // The one exclusive stream owns the unique new file for the whole test.
            using(var f=new FileStream(work,FileMode.CreateNew,FileAccess.ReadWrite,FileShare.None,MiB,FileOptions.SequentialScan|FileOptions.DeleteOnClose)){
                created=true;var timer=Stopwatch.StartNew();
                while(written<bytes&&!stop.IsCancellationRequested){
                    if(drive.AvailableFreeSpace<reserve+MiB)throw new IOException("Osiągnięto rezerwę miejsca.");
                    int offset=(int)(written%data.Length);
                    System.Buffers.Binary.BinaryPrimitives.WriteInt64LittleEndian(data.AsSpan(offset,8),written);
                    f.Write(data,offset,MiB);written+=MiB;Report("Zapis sekwencyjny",written);
                }
                f.Flush(true);writeMs=timer.Elapsed.TotalMilliseconds;
                if(!stop.IsCancellationRequested&&written==bytes){
                    f.Position=0;timer.Restart();
                    while(read<bytes&&!stop.IsCancellationRequested){
                        int n=f.Read(buffer,0,buffer.Length);if(n==0)throw new EndOfStreamException();read+=n;Report("Odczyt sekwencyjny",bytes+read);
                    }
                    readMs=timer.Elapsed.TotalMilliseconds;
                }
            }
        }catch(Exception ex){error=ex.Message;}
        finally{cleaned=!created||!File.Exists(work);}
        bool complete=written==bytes&&read==bytes&&!stop.IsCancellationRequested&&error==null&&cleaned;
        return new{label=drive.Name,testBytes=bytes,written,read,
            writeMBps=written==bytes&&writeMs>0&&!stop.IsCancellationRequested&&error==null?(double?)(written/writeMs/1000):null,
            readMBps=read==bytes&&readMs>0&&!stop.IsCancellationRequested&&error==null?(double?)(read/readMs/1000):null,
            writeMs,readMs,cleaned,cancelled=stop.IsCancellationRequested,partial=!complete,error};
    }
    public static int SelfTest(string folder){
        var r=System.Text.Json.JsonSerializer.SerializeToElement(Run(folder,64,CancellationToken.None,_=>{}));
        if(r.GetProperty("partial").GetBoolean()||r.GetProperty("written").GetInt64()!=64L*MiB||r.GetProperty("read").GetInt64()!=64L*MiB||r.GetProperty("writeMBps").GetDouble()<=0||r.GetProperty("readMBps").GetDouble()<=0||Directory.GetFiles(folder,"Mylean-benchmark-*.tmp").Length!=0)return 21;
        using var stop=new CancellationTokenSource();stop.Cancel();
        var c=System.Text.Json.JsonSerializer.SerializeToElement(Run(folder,64,stop.Token,_=>{}));
        return c.GetProperty("cancelled").GetBoolean()&&c.GetProperty("written").GetInt64()==0&&Directory.GetFiles(folder,"Mylean-benchmark-*.tmp").Length==0?0:22;
    }
}
