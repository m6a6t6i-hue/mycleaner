package dev.kanik.myleaner;
import android.content.Context;
import android.os.Environment;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class BenchmarkEngine {
    interface Listener {void report(JSONObject progress);}
    static final int MIB=1024*1024;
    static JSONObject run(Context context,int mib,AtomicBoolean stop,Listener progress)throws Exception{
        if(mib!=64&&mib!=256&&mib!=512)throw new IOException("Nieprawidłowy rozmiar testu.");
        File root=context.getFilesDir();
        long bytes=(long)mib*MIB,reserve=Math.max(1024L*MIB,root.getTotalSpace()/20);
        if(root.getUsableSpace()<bytes+reserve)throw new IOException("Za mało wolnego miejsca na bezpieczny test.");
        byte[] data=new byte[8*MIB],buffer=new byte[MIB];
        new SecureRandom().nextBytes(data);
        File work=File.createTempFile("benchmark-",".mylean",root);
        long written=0,read=0,last=0;double writeMs=0,readMs=0;String error=null;boolean cleaned=false;
        try{
            try(FileOutputStream out=new FileOutputStream(work)){
                long start=SystemClock.elapsedRealtimeNanos();
                while(written<bytes&&!stop.get()){
                    if(root.getUsableSpace()<reserve+MIB)throw new IOException("Osiągnięto rezerwę miejsca.");
                    int offset=(int)(written%data.length);
                    // Vary block prefix so the entire test is not a sequence of identical blocks.
                    java.nio.ByteBuffer.wrap(data,offset,8).putLong(written);
                    out.write(data,offset,MIB);written+=MIB;
                    long now=SystemClock.elapsedRealtime();if(now-last>=250||written==bytes){last=now;progress.report(event("Zapis sekwencyjny",written,bytes));}
                }
                out.getFD().sync();writeMs=(SystemClock.elapsedRealtimeNanos()-start)/1e6;
            }
            if(!stop.get()&&written==bytes){
                try(FileInputStream in=new FileInputStream(work)){
                    long start=SystemClock.elapsedRealtimeNanos();
                    while(read<bytes&&!stop.get()){
                        int n=in.read(buffer);if(n<0)throw new EOFException("Niepełny odczyt pliku testowego.");
                        read+=n;long now=SystemClock.elapsedRealtime();if(now-last>=250||read==bytes){last=now;progress.report(event("Odczyt sekwencyjny",bytes+read,bytes));}
                    }
                    readMs=(SystemClock.elapsedRealtimeNanos()-start)/1e6;
                }
            }
        }catch(Exception ex){error=ex.getMessage()==null?"Błąd testu":ex.getMessage();}
        finally{cleaned=work.delete()||!work.exists();}
        boolean complete=written==bytes&&read==bytes&&!stop.get()&&error==null&&cleaned;
        return new JSONObject().put("label","Pamięć wewnętrzna aplikacji").put("testBytes",bytes)
            .put("written",written).put("read",read)
            .put("writeMBps",written==bytes&&writeMs>0&&!stop.get()&&error==null?written/writeMs/1000:JSONObject.NULL)
            .put("readMBps",read==bytes&&readMs>0&&!stop.get()&&error==null?read/readMs/1000:JSONObject.NULL)
            .put("writeMs",writeMs).put("readMs",readMs).put("cleaned",cleaned).put("cancelled",stop.get())
            .put("partial",!complete).put("error",error==null?JSONObject.NULL:error);
    }
    static JSONObject event(String phase,long done,long bytes)throws JSONException{return new JSONObject().put("phase",phase).put("done",done).put("total",bytes*2);}
}
