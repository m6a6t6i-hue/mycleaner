using System.Security.Cryptography;
namespace Myleaner;
sealed class WipeEngine
{
    const int Block=1024*1024;
    readonly string folder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Myleaner","wipe");
    DriveInfo Drive=>new(Path.GetPathRoot(folder)!);
    long Reserve=>Math.Max(1024L*1024*1024,Drive.TotalSize/20);
    public object Capacity()=>new{label="Dysk "+Drive.Name+" (dane aplikacji)",free=Drive.AvailableFreeSpace,reserve=Reserve};
    public object Run(long bytes,string[] patterns,bool verify,CancellationToken cancel,Action<object> progress)
    {
        if(bytes<Block||patterns.Length<1||patterns.Length>35||bytes>Math.Max(0,Drive.AvailableFreeSpace-Reserve))throw new IOException("Nieprawidłowy zakres nadpisywania.");
        if(patterns.Any(p=>p!="zero"&&p!="one"&&p!="random"))throw new IOException("Nieznany wzór.");
        Directory.CreateDirectory(folder);
        for(DirectoryInfo? d=new(folder);d!=null;d=d.Parent)if((d.Attributes&FileAttributes.ReparsePoint)!=0)throw new IOException("Nieprawidłowa lokalizacja robocza.");
        string work=Path.Combine(folder,"wipe-"+Guid.NewGuid().ToString("N")+".tmp");
        long written=0,last=0;int completed=0,verified=0;string? error=null;bool cleaned=false;
        try {
            using var stream=new FileStream(work,FileMode.CreateNew,FileAccess.ReadWrite,FileShare.None,Block,FileOptions.DeleteOnClose);
            var buffer=new byte[Block];using var hash=IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
            for(int p=0;p<patterns.Length&&!cancel.IsCancellationRequested;p++){
                stream.Position=0;string pattern=patterns[p];if(pattern!="random")Array.Fill(buffer,pattern=="one"?(byte)255:(byte)0);
                long offset=0;
                while(offset<bytes&&!cancel.IsCancellationRequested){
                    int count=(int)Math.Min(buffer.Length,bytes-offset);
                    if(Drive.AvailableFreeSpace<Reserve+(p==0?count:0))throw new IOException("Osiągnięto rezerwę wolnego miejsca.");
                    if(pattern=="random")RandomNumberGenerator.Fill(buffer);
                    stream.Write(buffer,0,count);if(verify)hash.AppendData(buffer,0,count);offset+=count;written+=count;
                    long now=Environment.TickCount64;if(now-last>=250||offset==bytes){last=now;progress(new{pass=p+1,written,phase="Zapis"});}
                }
                stream.Flush(true);if(cancel.IsCancellationRequested)break;
                if(verify){
                    byte[] expected=hash.GetHashAndReset();stream.Position=0;long left=bytes;progress(new{pass=p+1,written,phase="Weryfikacja"});
                    while(left>0&&!cancel.IsCancellationRequested){int n=stream.Read(buffer,0,(int)Math.Min(buffer.Length,left));if(n==0)throw new EndOfStreamException();hash.AppendData(buffer,0,n);left-=n;}
                    if(cancel.IsCancellationRequested)break;if(!CryptographicOperations.FixedTimeEquals(expected,hash.GetHashAndReset()))throw new IOException("Weryfikacja zapisu nieudana.");verified++;
                }
                completed++;
            }
        }catch(Exception ex){error=ex.Message;}
        finally{cleaned=!File.Exists(work);}
        return new{written,completed,verified,cancelled=cancel.IsCancellationRequested,cleaned,error};
    }
}
