package dev.kanik.myleaner;
import android.system.StructStat;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

// Private acceleration hints; native destructive operations never trust this cache.
final class ScanCache {
    static final int LIMIT=50000;
    static final long MAX_BYTES=32L*1024*1024;
    final AtomicFile file;
    final Map<String,JSONObject> entries=new HashMap<>();
    ScanCache(File directory,boolean full){
        file=new AtomicFile(new File(directory,"scan-cache-v1.jsonl"));
        if(full)return;
        try(FileInputStream raw=file.openRead()){
            if(raw.getChannel().size()>MAX_BYTES)return;
            BufferedReader in=new BufferedReader(new InputStreamReader(raw,StandardCharsets.UTF_8));
            if(!"MyleanScanCache1".equals(in.readLine()))return;
            String line;while((line=in.readLine())!=null){
                if(entries.size()>=LIMIT||line.length()>32768){entries.clear();return;}
                JSONObject o=new JSONObject(line);entries.put(o.getString("path"),o);
            }
        }catch(Exception ex){entries.clear();}
    }
    boolean available(){for(JSONObject o:entries.values())if(value(o,"digest")!=null||value(o,"sample")!=null)return true;return false;}
    JSONObject match(DeviceScan.Item item){
        if(!DeviceScan.Item.regular(item.identity))return null;
        JSONObject o=entries.get(item.path.getAbsolutePath());if(o==null)return null;
        StructStat s=item.identity;
        return o.optLong("dev",Long.MIN_VALUE)==s.st_dev&&o.optLong("ino",Long.MIN_VALUE)==s.st_ino&&o.optLong("ctime",Long.MIN_VALUE)==s.st_ctime&&o.optLong("mtime",Long.MIN_VALUE)==s.st_mtime&&o.optLong("size",-1)==item.size&&o.optLong("time",-1)==item.time?o:null;
    }
    static String value(JSONObject o,String key){
        if(o==null)return null;String s=o.optString(key,"");
        return s.matches("[A-Za-z0-9+/]{43}=")?s:null;
    }
    void save(List<DeviceScan.Item> items)throws InterruptedIOException{
        FileOutputStream raw=null;
        try{
            raw=file.startWrite();BufferedWriter out=new BufferedWriter(new OutputStreamWriter(raw,StandardCharsets.UTF_8));out.write("MyleanScanCache1\n");
            int count=0;long bytes=16;
            for(DeviceScan.Item item:items){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                if(item.digest==null&&item.sampleHash==null)continue;
                if(count>=LIMIT)break;
                if(!item.unchanged())continue;
                StructStat s=item.identity;
                JSONObject o=new JSONObject().put("path",item.path.getAbsolutePath()).put("dev",s.st_dev).put("ino",s.st_ino).put("ctime",s.st_ctime).put("mtime",s.st_mtime).put("size",item.size).put("time",item.time).put("digest",item.digest).put("sample",item.sampleHash);
                String line=o.toString();bytes+=line.getBytes(StandardCharsets.UTF_8).length+1;if(bytes>MAX_BYTES)break;
                out.write(line);out.newLine();count++;
            }
            out.flush();file.finishWrite(raw);raw=null;
        }catch(InterruptedIOException ex){if(raw!=null)file.failWrite(raw);throw ex;}
        catch(Exception ex){if(raw!=null)file.failWrite(raw);android.util.Log.w("MyleanScan","Cache write",ex);}
    }
}
