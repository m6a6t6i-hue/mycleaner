package dev.kanik.myleaner;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import org.json.*;
import java.io.*;
import java.util.*;

final class Screenshots {
    final Context c;
    final Map<String,Entry> snapshot=new LinkedHashMap<>();
    final List<Entry> pending=new ArrayList<>();
    static final class Entry {
        final String id,name,path;final Uri uri;final long size,time,generation;
        Entry(String id,Uri uri,String name,String path,long size,long time,long generation){this.id=id;this.uri=uri;this.name=name;this.path=path;this.size=size;this.time=time;this.generation=generation;}
        boolean same(Entry x){return x!=null&&id.equals(x.id)&&uri.equals(x.uri)&&name.equals(x.name)&&path.equals(x.path)&&size==x.size&&time==x.time&&generation==x.generation;}
    }
    Screenshots(Context c){this.c=c;}
    static boolean supported(){return Build.VERSION.SDK_INT>=30;}
    static boolean screenshot(String relative,String name){
        if(relative==null||name==null)return false;
        String p=relative.toLowerCase(Locale.ROOT),n=name.toLowerCase(Locale.ROOT);
        return (p.equals("pictures/screenshots/")||p.equals("dcim/screenshots/"))&&n.matches("(?i).+\\.(png|jpe?g|webp)");
    }
    Uri collection(){return MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);}
    static final String[] COLS={"_id","_display_name","relative_path","_size","date_modified","generation_modified","is_trashed","is_pending"};
    Entry entry(Cursor x){
        if(x.getInt(6)!=0||x.getInt(7)!=0||!screenshot(x.getString(2),x.getString(1))||x.getLong(3)<=0||x.getLong(4)<=0)return null;
        String id=x.getString(0)+":"+x.getLong(5);return new Entry(id,ContentUris.withAppendedId(collection(),x.getLong(0)),x.getString(1),x.getString(2),x.getLong(3),x.getLong(4)*1000,x.getLong(5));
    }
    void checkCutoff(long cutoff)throws IOException{if(!supported())throw new IOException("Funkcja wymaga Androida 11 lub nowszego.");if(cutoff<=0||cutoff>System.currentTimeMillis())throw new IOException("Nieprawidłowa data.");}
    synchronized JSONObject list(long cutoff)throws Exception{
        checkCutoff(cutoff);snapshot.clear();JSONArray rows=new JSONArray();ScanRules rules=ScanRules.load(c);
        try(Cursor x=c.getContentResolver().query(collection(),COLS,"is_trashed=0 AND is_pending=0 AND date_modified < ? AND (relative_path=? OR relative_path=?)",new String[]{Long.toString((cutoff+999)/1000),"Pictures/Screenshots/","DCIM/Screenshots/"},"date_modified ASC")){
            if(x!=null)while(x.moveToNext()&&rows.length()<10000){Entry e=entry(x);if(e==null||e.time>=cutoff||rules.screenshot(e.path,e.name))continue;snapshot.put(e.id,e);rows.put(new JSONObject().put("id",e.id).put("name",e.name).put("size",e.size).put("time",e.time));}
        }
        return new JSONObject().put("rows",rows);
    }
    synchronized String image(String id,boolean preview)throws Exception{
        if(!supported())throw new IOException("Funkcja wymaga Androida 11 lub nowszego.");
        Entry e=snapshot.get(id);if(e==null)throw new IOException("Nieaktualny wybór plików.");
        try(Cursor x=c.getContentResolver().query(e.uri,COLS,null,null,null)){
            if(x==null||!x.moveToFirst()||!e.same(entry(x)))throw new IOException("Plik zmienił się od skanowania.");
        }
        int side=preview?1280:192;
        android.graphics.Bitmap bitmap;
        if(preview){
            android.graphics.ImageDecoder.Source source=android.graphics.ImageDecoder.createSource(c.getContentResolver(),e.uri);
            bitmap=android.graphics.ImageDecoder.decodeBitmap(source,(decoder,info,src)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1f,(float)side/Math.max(w,h));
                decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        }else bitmap=c.getContentResolver().loadThumbnail(e.uri,new android.util.Size(side,side),null);
        try{
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            if(Math.max(w,h)>side){
                float scale=(float)side/Math.max(w,h);
                android.graphics.Bitmap scaled=android.graphics.Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),true);
                if(scaled!=bitmap){bitmap.recycle();bitmap=scaled;}
            }
            ByteArrayOutputStream out=new ByteArrayOutputStream();if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,preview?82:68,out))throw new IOException("Nie można wyświetlić obrazu.");
            return "data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
        }finally{bitmap.recycle();}
    }
    synchronized PendingIntent prepare(long cutoff,JSONArray ids)throws Exception{
        checkCutoff(cutoff);if(ids.length()<1||ids.length()>2000)throw new IOException("Zrzuty ekranu: wybierz maksymalnie 2000 plików jednocześnie.");
        pending.clear();Set<String> seen=new HashSet<>();List<Uri> uris=new ArrayList<>();ScanRules rules=ScanRules.load(c);
        for(int i=0;i<ids.length();i++){
            String id=ids.getString(i);Entry e=snapshot.get(id);if(e==null||e.time>=cutoff||rules.screenshot(e.path,e.name)||!seen.add(id))throw new IOException("Nieaktualny wybór plików.");
            try(Cursor x=c.getContentResolver().query(e.uri,COLS,null,null,null)){
                if(x==null||!x.moveToFirst()||!e.same(entry(x)))throw new IOException("Plik zmienił się od skanowania.");
            }
            pending.add(e);uris.add(e.uri);
        }
        return MediaStore.createTrashRequest(c.getContentResolver(),uris,true);
    }
    synchronized JSONObject finish(boolean accepted)throws Exception{
        int moved=0;try{
            Set<String> affected=new HashSet<>(),confirmed=new HashSet<>();File root=android.os.Environment.getExternalStorageDirectory();
            if(accepted)for(Entry e:pending){
                String path=new File(root,e.path+e.name).getAbsolutePath();affected.add(path);
                android.os.Bundle b=new android.os.Bundle();b.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_ONLY);
                try(Cursor x=c.getContentResolver().query(e.uri,new String[]{"is_trashed"},b,null)){if(x!=null&&x.moveToFirst()&&x.getInt(0)==1){moved++;confirmed.add(path);}}catch(Exception ignored){}
            }
            JSONObject result=new JSONObject().put("moved",moved).put("cancelled",!accepted);
            if(accepted)result.put("scanPatch",OperationService.updateAfterScreenshots(affected,confirmed));
            return result;
        }finally{pending.clear();snapshot.clear();}
    }
}
