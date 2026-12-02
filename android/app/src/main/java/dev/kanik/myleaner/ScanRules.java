package dev.kanik.myleaner;
import android.content.Context;
import android.os.Environment;
import org.json.*;
import java.io.*;
import java.util.*;

final class ScanRules {
    private final Set<String> files=new HashSet<>(),dirs=new HashSet<>();
    ScanRules(String json)throws Exception{
        if(json.length()>65536)throw new IOException("Zbyt wiele wykluczeń.");
        JSONArray list=new JSONArray(json);if(list.length()>500)throw new IOException("Zbyt wiele wykluczeń.");
        for(int i=0;i<list.length();i++){JSONObject row=list.getJSONObject(i);String kind=row.getString("kind"),raw=row.getString("path");File f=new File(raw);
            if(!f.isAbsolute()||raw.length()>4096||raw.indexOf(0)>=0||!f.getAbsolutePath().equals(raw)||Arrays.asList(raw.split("/")).contains("..")||Arrays.asList(raw.split("/")).contains("."))throw new IOException("Nieprawidłowa ścieżka wykluczenia.");
            if(kind.equals("dir"))dirs.add(raw);else if(kind.equals("file"))files.add(raw);else throw new IOException("Nieprawidłowy typ wykluczenia.");
        }
    }
    static ScanRules load(Context c)throws Exception{return new ScanRules(c.getSharedPreferences("Main",0).getString("scanRules","[]"));}
    boolean contains(File path){
        if(files.contains(path.getAbsolutePath()))return true;
        for(File d=path;d!=null;d=d.getParentFile())if(dirs.contains(d.getAbsolutePath()))return true;
        return false;
    }
    boolean screenshot(String relative,String name){return contains(new File(Environment.getExternalStorageDirectory(),relative+name));}
}
