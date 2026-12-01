using System.Security.Cryptography;
namespace Myleaner;
sealed class WipeEngine
{
    const int Block=1024*1024;
    readonly string folder;
    public WipeEngine():this(Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Myleaner","wipe")){}
    WipeEngine(string folder){this.folder=folder;}
    static byte FixedByte(string p)=>p switch{"zero"=>0,"one"=>255,"alt55"=>0x55,"altaa"=>0xaa,_=>throw new IOException("Nieznany wzór.")};
    DriveInfo Drive=>new(Path.GetPathRoot(folder)!);
    long Reserve=>Math.Max(1024L*1024*1024,Drive.TotalSize/20);
    public object Capacity()=>new{label="Dysk "+Drive.Name+" (dane aplikacji)",free=Drive.AvailableFreeSpace,reserve=Reserve};
    public object Run(long bytes,string[] patterns,bool verify,CancellationToken cancel,Action<object> progress)
    {
        if(bytes<Block||patterns.Length<1||patterns.Length>35||bytes>Math.Max(0,Drive.AvailableFreeSpace-Reserve))throw new IOException("Nieprawidłowy zakres nadpisywania.");
        if(patterns.Any(p=>p!="zero"&&p!="one"&&p!="random"&&p!="alt55"&&p!="altaa"))throw new IOException("Nieznany wzór.");
        Directory.CreateDirectory(folder);
        for(DirectoryInfo? d=new(folder);d!=null;d=d.Parent)if((d.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Nieprawidłowa lokalizacja robocza.");
        string work=Path.Combine(folder,"wipe-"+Guid.NewGuid().ToString("N")+".tmp");
        long written=0,read=0,last=0;long total=checked(bytes*patterns.Length*(verify?2L:1L));int completed=0,verified=0;string? error=null;bool cleaned=false;
        void Report(int pass,string phase)=>progress(new{pass,written,read,done=written+read,total,phase,requestedBytes=bytes,passes=patterns.Length,verify,completed,verified});
        try {
            using var stream=new FileStream(work,FileMode.CreateNew,FileAccess.ReadWrite,FileShare.None,Block,FileOptions.DeleteOnClose);
            var buffer=new byte[Block];using var hash=IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
            for(int p=0;p<patterns.Length&&!cancel.IsCancellationRequested;p++){
                stream.Position=0;string pattern=patterns[p];if(pattern!="random")Array.Fill(buffer,FixedByte(pattern));
                long offset=0;
                while(offset<bytes&&!cancel.IsCancellationRequested){
                    int count=(int)Math.Min(buffer.Length,bytes-offset);
                    if(Drive.AvailableFreeSpace<Reserve+(p==0?count:0))throw new IOException("Osiągnięto rezerwę wolnego miejsca.");
                    if(pattern=="random")RandomNumberGenerator.Fill(buffer);
                    stream.Write(buffer,0,count);if(verify)hash.AppendData(buffer,0,count);offset+=count;written+=count;
                    long now=Environment.TickCount64;if(now-last>=250||offset==bytes){last=now;Report(p+1,"Zapis");}
                }
                Report(p+1,"Synchronizacja");stream.Flush(true);if(cancel.IsCancellationRequested)break;
                if(verify){
                    byte[] expected=hash.GetHashAndReset();stream.Position=0;long left=bytes;Report(p+1,"Weryfikacja");
                    while(left>0&&!cancel.IsCancellationRequested){int n=stream.Read(buffer,0,(int)Math.Min(buffer.Length,left));if(n==0)throw new EndOfStreamException();hash.AppendData(buffer,0,n);left-=n;read+=n;long now=Environment.TickCount64;if(now-last>=250||left==0){last=now;Report(p+1,"Weryfikacja");}}
                    if(cancel.IsCancellationRequested)break;if(!CryptographicOperations.FixedTimeEquals(expected,hash.GetHashAndReset()))throw new IOException("Weryfikacja zapisu nieudana.");verified++;
                }
                completed++;
                Report(p+1,"Przebieg zakończony");
            }
        }catch(Exception ex){error=ex.Message;}
        finally{cleaned=!File.Exists(work);}
        return new{written,read,completed,verified,requestedBytes=bytes,passes=patterns.Length,verify,cancelled=cancel.IsCancellationRequested,cleaned,error};
    }
    public static int SelfTest(string parent){
        if(FixedByte("alt55")!=0x55||FixedByte("altaa")!=0xaa||FixedByte("zero")!=0||FixedByte("one")!=255)return 41;
        string folder=Path.Combine(parent,"wipe-fixture");var engine=new WipeEngine(folder);
        long last=0;bool bad=false;
        var r=System.Text.Json.JsonSerializer.SerializeToElement(engine.Run(Block,new[]{"zero","alt55","altaa","random"},true,CancellationToken.None,p=>{
            var e=System.Text.Json.JsonSerializer.SerializeToElement(p);long done=e.GetProperty("done").GetInt64();if(done<last||done>8L*Block||e.GetProperty("total").GetInt64()!=8L*Block)bad=true;last=done;
        }));
        if(bad||last!=8L*Block||r.GetProperty("completed").GetInt32()!=4||r.GetProperty("verified").GetInt32()!=4||r.GetProperty("read").GetInt64()!=4L*Block||!r.GetProperty("cleaned").GetBoolean()||Directory.GetFiles(folder).Length!=0)return 42;
        using var stop=new CancellationTokenSource();stop.Cancel();
        var c=System.Text.Json.JsonSerializer.SerializeToElement(engine.Run(Block,new[]{"random"},true,stop.Token,_=>{}));
        if(!c.GetProperty("cancelled").GetBoolean()||c.GetProperty("written").GetInt64()!=0||Directory.GetFiles(folder).Length!=0)return 43;
        return 0;
    }
}
