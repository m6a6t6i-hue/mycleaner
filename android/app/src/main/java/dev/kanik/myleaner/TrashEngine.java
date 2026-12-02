package dev.kanik.myleaner;
import android.content.*;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.io.*;
import java.util.*;

final class TrashEngine {
    final Context context;
    final Map<String,JSONObject> trashSnapshot=new LinkedHashMap<>();
    TrashEngine(Context c){context=c.getApplicationContext();}
    void reset(){trashSnapshot.clear();}
    private boolean trashLocation(File f,boolean vendor)throws IOException{
        File root=Environment.getExternalStorageDirectory().getCanonicalFile();
        String path=f.getAbsolutePath();
        if(!path.equals(f.getCanonicalPath())||!path.startsWith(root.getPath()+File.separator)||!f.isFile())return false;
        String relative=path.substring(root.getPath().length()+1);
        if(vendor&&!relative.startsWith("Android/.Trash/"))return false;
        if(!vendor&&(relative.startsWith("Android/data/")||relative.startsWith("Android/obb/")||relative.startsWith(".myleaner-quarantine/")))return false;
        if(f.getName().equals("is_legacy_not_exist_file")||f.getName().equals(".nomedia"))return false;
        File current=root;
        for(String part:relative.split("/")){
            current=new File(current,part);
            if(java.nio.file.Files.isSymbolicLink(current.toPath()))return false;
        }
        return true;
    }
    JSONObject trashList() throws JSONException {
        Map<String,JSONObject> rows=new LinkedHashMap<>();ScanRules rules;
        try{rules=ScanRules.load(context);}catch(Exception ex){throw new JSONException("Nie można sprawdzić wykluczeń.");}
        trashSnapshot.clear();boolean queried=false;
        if(Build.VERSION.SDK_INT>=30&&OperationService.allowed(context)){
            String volume=android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY;
            Bundle query=new Bundle();
            query.putInt(android.provider.MediaStore.QUERY_ARG_MATCH_TRASHED,android.provider.MediaStore.MATCH_ONLY);
            try(android.database.Cursor c=context.getContentResolver().query(android.provider.MediaStore.Files.getContentUri(volume),
                new String[]{"_id","_display_name","_size","_data","is_trashed"},query,null)){
                if(c!=null){queried=true;
                    while(c.moveToNext()){
                        String path=c.getString(3);if(path==null||c.getInt(4)!=1)continue;
                        File f=new File(path);try{
                            if(rules.contains(f)||!trashLocation(f,false)||f.length()<=0||f.length()!=c.getLong(2))continue;
                            JSONObject row=new JSONObject().put("id","media:"+c.getLong(0)).put("name",c.getString(1)).put("path",path).put("size",f.length()).put("time",f.lastModified()).put("deletable",true);
                            rows.put(path,row);
                        }catch(IOException ignored){}
                    }
                }
            }catch(Exception ex){android.util.Log.w("MyleanTrash","MediaStore trash query failed",ex);}
        }
        for(DeviceScan.Item item:OperationService.files){
            File f=item.path;String path=f.getAbsolutePath();
            if(item.size<=0||!path.contains("/Android/.Trash/")||f.getName().startsWith("."))continue;
            try{
                if(rules.contains(f)||!trashLocation(f,true)||!item.unchanged()||!f.getParentFile().canWrite())continue;
                rows.putIfAbsent(path,new JSONObject().put("id","file:"+UUID.randomUUID()).put("name",f.getName()).put("path",path).put("size",item.size).put("time",item.time).put("deletable",true));
            }catch(IOException ignored){}
        }
        List<JSONObject> ordered=new ArrayList<>(rows.values());
        ordered.sort(Comparator.comparingLong((JSONObject row)->row.optLong("size")).reversed().thenComparing(row->row.optString("path")));
        long totalBytes=0;for(JSONObject row:ordered){trashSnapshot.put(row.getString("id"),row);totalBytes+=row.getLong("size");}
        return new JSONObject().put("rows",new JSONArray(ordered)).put("totalBytes",totalBytes).put("scope",queried?
            "Kosz pamięci głównej: dostępne pliki MediaStore i Android/.Trash. Prywatne kosze aplikacji mogą być niedostępne.":
            "Dostępny katalog Android/.Trash. Inne kosze mogą być niedostępne.");
    }
    long trashDelete(String id)throws Exception{
        JSONObject row=trashSnapshot.remove(id);
        if(row==null)throw new IOException("Wpis kosza nie należy do aktualnego skanu.");
        File f=new File(row.getString("path"));long size=row.getLong("size");boolean vendor=id.startsWith("file:");
        if(ScanRules.load(context).contains(f)||!trashLocation(f,vendor)||f.length()!=size||f.lastModified()!=row.getLong("time"))
            throw new IOException("Plik kosza zmienił się albo został przywrócony.");
        if(vendor){
            java.nio.file.Files.delete(f.toPath());return size;
        }
        if(!id.startsWith("media:")||Build.VERSION.SDK_INT<30)throw new IOException("Nieznany wpis kosza.");
        long mediaId=Long.parseLong(id.substring(6));
        Uri uri=ContentUris.withAppendedId(android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),mediaId);
        // Keep the trashed predicate on the DELETE itself, not just a previous query.
        int count=context.getContentResolver().delete(uri,"is_trashed=? AND _data=? AND _size=?",new String[]{"1",f.getAbsolutePath(),Long.toString(size)});
        if(count!=1||f.exists())throw new IOException("Android nie potwierdził usunięcia pliku z kosza.");
        return size;
    }

}
