package dev.kanik.myleaner;
import android.content.Context;
import android.os.Environment;
import android.os.Build;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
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
            String path=f.getCanonicalPath();if(kind.equals("dir"))dirs.add(path);else if(kind.equals("file"))files.add(path);else throw new IOException("Nieprawidłowy typ wykluczenia.");
        }
    }
    static ScanRules load(Context c)throws Exception{return new ScanRules(c.getSharedPreferences("Main",0).getString("scanRules","[]"));}
    boolean contains(File path){
        if(files.contains(path.getAbsolutePath()))return true;
        for(File d=path;d!=null;d=d.getParentFile())if(dirs.contains(d.getAbsolutePath()))return true;
        return false;
    }
    static JSONObject browse(Context c,String raw,String kind)throws Exception{
        if(!OperationService.allowed(c))throw new IOException("Najpierw przyznaj dostęp do plików podczas skanowania.");
        if(!kind.equals("dir")&&!kind.equals("file"))throw new IOException("Nieprawidłowy typ wykluczenia.");
        List<File> roots=new ArrayList<>();roots.add(Environment.getExternalStorageDirectory().getCanonicalFile());
        if(Build.VERSION.SDK_INT>=30)for(StorageVolume v:c.getSystemService(StorageManager.class).getStorageVolumes()){File root=v.getDirectory();if(root!=null){root=root.getCanonicalFile();if(!roots.contains(root))roots.add(root);}}
        JSONArray entries=new JSONArray();JSONObject result=new JSONObject().put("path","").put("parent",JSONObject.NULL).put("entries",entries);
        if(raw.isEmpty()){for(File root:roots)entries.put(new JSONObject().put("name",root.getPath()).put("path",root.getPath()).put("kind","dir"));return result;}
        File dir=new File(raw).getCanonicalFile(),root=null;
        for(File candidate:roots)if(dir.equals(candidate)||dir.getPath().startsWith(candidate.getPath()+File.separator)){root=candidate;break;}
        if(root==null||!dir.isDirectory()||!dir.getPath().equals(raw))throw new IOException("Nieprawidłowa ścieżka wykluczenia.");
        String relative=dir.getPath().substring(root.getPath().length());
        if(relative.equals("/Android/data")||relative.startsWith("/Android/data/")||relative.equals("/Android/obb")||relative.startsWith("/Android/obb/"))throw new IOException("Chroniona lokalizacja.");
        result.put("path",dir.getPath()).put("parent",dir.equals(root)?"":dir.getParent());
        File[] children=dir.listFiles();if(children==null)throw new IOException("Brak dostępu do folderu.");
        Arrays.sort(children,Comparator.comparing((File f)->!f.isDirectory()).thenComparing(File::getName,String.CASE_INSENSITIVE_ORDER));
        int count=0;for(File f:children){if(java.nio.file.Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().equals(f)||!f.canRead())continue;boolean folder=f.isDirectory();if(!folder&&(!kind.equals("file")||!f.isFile()))continue;if(++count>1000){result.put("truncated",true);break;}entries.put(new JSONObject().put("name",f.getName()).put("path",f.getPath()).put("kind",folder?"dir":"file"));}
        return result;
    }
    boolean screenshot(String relative,String name){return contains(new File(Environment.getExternalStorageDirectory(),relative+name));}
}
