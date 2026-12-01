package dev.kanik.myleaner;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

final class WipeEngine {
    interface Listener {void report(JSONObject progress);}
    static final int BLOCK=1024*1024;
    static byte fixedByte(String p)throws IOException{switch(p){case "zero":return 0;case "one":return (byte)255;case "alt55":return (byte)0x55;case "altaa":return (byte)0xaa;default:throw new IOException("Nieznany wzór.");}}
    final File directory;
    final AtomicBoolean cancelled=new AtomicBoolean();
    WipeEngine(File root){directory=new File(root,"mylean-wipe");}
    long reserve(){return Math.max(1024L*1024*1024,directory.getParentFile().getTotalSpace()/20);}
    JSONObject capacity()throws JSONException{File root=directory.getParentFile();return new JSONObject().put("label","Pamięć wewnętrzna aplikacji").put("free",root.getUsableSpace()).put("reserve",reserve());}
    void cancel(){cancelled.set(true);}
    boolean stopped(){return cancelled.get()||Thread.currentThread().isInterrupted();}
    JSONObject run(long bytes,String[] patterns,boolean verify,Listener listener)throws Exception {
        if(bytes<BLOCK||patterns.length<1||patterns.length>35||bytes>Math.max(0,directory.getParentFile().getUsableSpace()-reserve()))throw new IOException("Nieprawidłowy zakres nadpisywania.");
        for(String pattern:patterns)if(!Arrays.asList("zero","one","random","alt55","altaa").contains(pattern))throw new IOException("Nieznany wzór.");
        if(!directory.isDirectory()&&!directory.mkdir())throw new IOException("Nie można przygotować katalogu.");
        File work=File.createTempFile("wipe-",".tmp",directory);
        long written=0,read=0,last=0,total=Math.multiplyExact(Math.multiplyExact(bytes,(long)patterns.length),verify?2L:1L);int completed=0,verified=0;String error=null;boolean cleaned=false;
        try(RandomAccessFile out=new RandomAccessFile(work,"rw")){
            byte[] buffer=new byte[BLOCK];SecureRandom rng=new SecureRandom();MessageDigest hash=MessageDigest.getInstance("SHA-256");
            for(int p=0;p<patterns.length&&!stopped();p++){
                out.seek(0);hash.reset();String pattern=patterns[p];
                if(!pattern.equals("random"))Arrays.fill(buffer,fixedByte(pattern));
                long offset=0;
                while(offset<bytes&&!stopped()){
                    int count=(int)Math.min(buffer.length,bytes-offset);
                    if(directory.getUsableSpace()<reserve()+(p==0?count:0))throw new IOException("Osiągnięto rezerwę wolnego miejsca.");
                    if(pattern.equals("random"))rng.nextBytes(buffer);
                    out.write(buffer,0,count);if(verify)hash.update(buffer,0,count);offset+=count;written+=count;
                    long now=android.os.SystemClock.elapsedRealtime();if(now-last>=250||offset==bytes){last=now;listener.report(event(p+1,written,read,total,"Zapis",bytes,patterns.length,verify,completed,verified));}
                }
                listener.report(event(p+1,written,read,total,"Synchronizacja",bytes,patterns.length,verify,completed,verified));out.getFD().sync();if(stopped())break;
                if(verify){
                    byte[] expected=hash.digest();hash.reset();out.seek(0);long left=bytes;listener.report(event(p+1,written,read,total,"Weryfikacja",bytes,patterns.length,verify,completed,verified));
                    while(left>0&&!stopped()){int n=out.read(buffer,0,(int)Math.min(buffer.length,left));if(n<0)throw new EOFException();hash.update(buffer,0,n);left-=n;read+=n;long now=android.os.SystemClock.elapsedRealtime();if(now-last>=250||left==0){last=now;listener.report(event(p+1,written,read,total,"Weryfikacja",bytes,patterns.length,verify,completed,verified));}}
                    if(stopped())break;if(!MessageDigest.isEqual(expected,hash.digest()))throw new IOException("Weryfikacja zapisu nieudana.");verified++;
                }
                completed++;
                listener.report(event(p+1,written,read,total,"Przebieg zakończony",bytes,patterns.length,verify,completed,verified));
            }
        }catch(Exception e){error=e.getMessage()==null?"Błąd zapisu":e.getMessage();}
        finally{cleaned=work.delete()||!work.exists();}
        return new JSONObject().put("written",written).put("read",read).put("requestedBytes",bytes).put("completed",completed).put("verified",verified).put("cancelled",stopped()).put("cleaned",cleaned).put("error",error==null?JSONObject.NULL:error);
    }
    static JSONObject event(int pass,long written,long read,long total,String phase,long requestedBytes,int passes,boolean verify,int completed,int verified)throws JSONException{return new JSONObject().put("pass",pass).put("written",written).put("read",read).put("done",written+read).put("total",total).put("phase",phase).put("requestedBytes",requestedBytes).put("passes",passes).put("verify",verify).put("completed",completed).put("verified",verified);}
    void cleanStale(){File[] files=directory.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&f.getName().matches("wipe-[0-9]+\\.tmp"))f.delete();}
}
