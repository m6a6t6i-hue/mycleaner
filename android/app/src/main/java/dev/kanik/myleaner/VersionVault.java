package dev.kanik.myleaner;

import android.os.Environment;
import android.util.Base64;
import android.system.Os;
import android.system.OsConstants;
import android.system.ErrnoException;
import android.system.StructStat;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

final class VersionVault {
    static final Set<String> FORMATS=new HashSet<>(Arrays.asList("doc","docx","odt","rtf","pdf","txt","md","xls","xlsx","ods","csv","ppt","pptx","odp","zip","7z","apk","aab","exe","msi"));
    final Map<String,String> reviewed=new LinkedHashMap<>();
    private File root()throws IOException {
        File base=Environment.getExternalStorageDirectory().getCanonicalFile();
        File dir=new File(base,".myleaner-quarantine");
        if(!dir.exists()&&!dir.mkdir())throw new IOException("Nie można utworzyć kwarantanny.");
        if(!dir.isDirectory()||!dir.getCanonicalFile().equals(dir)||Files.isSymbolicLink(dir.toPath()))throw new IOException("Nieprawidłowy katalog kwarantanny.");
        return dir;
    }
    static String ext(File f){String n=f.getName();int i=n.lastIndexOf('.');return i<0?"":n.substring(i+1).toLowerCase(Locale.ROOT);}
    static String digest(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] b=new byte[131072];
        try(InputStream in=new FileInputStream(f)){int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();md.update(b,0,n);}}
        return Base64.encodeToString(md.digest(),Base64.NO_WRAP);
    }
    static void validatePair(DeviceScan.Item target,DeviceScan.Item keep)throws Exception{
        if(target==keep||target.size<=0||keep.size<=0||!FORMATS.contains(ext(target.path))||!ext(target.path).equals(ext(keep.path)))throw new IOException("Wybierz dwie różne wersje tego samego typu.");
        CleanupEngine.validatePath(target.path);CleanupEngine.validatePath(keep.path);
        for(File path:Arrays.asList(target.path,keep.path))for(File p=path.getParentFile();p!=null&&!p.equals(Environment.getExternalStorageDirectory().getCanonicalFile());p=p.getParentFile()){
            for(String marker:Arrays.asList(".git","package.json","settings.gradle","settings.gradle.kts","pyproject.toml","ProjectSettings",".svn"))
                if(new File(p,marker).exists())throw new IOException("Chroniony katalog projektu.");
        }
        if(ext(target.path).equals("apk")&&target.apk!=null&&keep.apk!=null&&
           (!target.apk.optString("id").equals(keep.apk.optString("id"))||!target.apk.optString("abis").equals(keep.apk.optString("abis"))))
            throw new IOException("Różne aplikacje lub architektury APK.");
        if(!target.unchanged()||!keep.unchanged()||Files.isSameFile(target.path.toPath(),keep.path.toPath()))throw new IOException("Plik zmienił się od skanowania.");
    }
    String review(List<DeviceScan.Item> files,int a,int b)throws Exception{
        DeviceScan.Item target=files.get(a),keep=files.get(b);validatePair(target,keep);
        String token=UUID.randomUUID().toString();
        String hash=digest(target.path),keepHash=digest(keep.path);validatePair(target,keep);
        if(target.digest!=null&&!target.digest.equals(hash)||keep.digest!=null&&!keep.digest.equals(keepHash))throw new IOException("Zawartość zmieniła się od skanowania.");
        if(reviewed.size()>=10000)reviewed.remove(reviewed.keySet().iterator().next());
        reviewed.put(token,a+":"+b+":"+hash+":"+keepHash);
        return token;
    }
    void reset(){reviewed.clear();}
    static void write(File f,JSONObject data)throws IOException{
        try(FileOutputStream out=new FileOutputStream(f)){out.write(data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}
    }
    static JSONObject read(File f)throws Exception{
        if(f.length()>65536)throw new IOException("Nieprawidłowy zapis kwarantanny.");
        return new JSONObject(new String(Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8));
    }
    JSONObject move(List<DeviceScan.Item> files,int a,int b,String token)throws Exception{
        String value=reviewed.remove(token);if(value==null)throw new IOException("Najpierw potwierdź wybraną wersję.");
        String[] parts=value.split(":",4);
        if(parts.length!=4||!parts[0].equals(Integer.toString(a))||!parts[1].equals(Integer.toString(b)))throw new IOException("Plan nie odpowiada sprawdzonym plikom.");
        DeviceScan.Item target=files.get(a),keep=files.get(b);validatePair(target,keep);
        if(!parts[2].equals(digest(target.path))||!parts[3].equals(digest(keep.path)))throw new IOException("Zawartość zmieniła się od sprawdzenia.");
        validatePair(target,keep);
        String id=UUID.randomUUID().toString();File dir=new File(root(),id);
        if(!dir.mkdir())throw new IOException("Nie można przygotować kwarantanny.");
        File manifest=new File(dir,"entry.json"),payload=new File(dir,"payload");
        JSONObject data=new JSONObject().put("id",id).put("path",target.path.getAbsolutePath()).put("name",target.path.getName()).put("size",target.size).put("time",target.time).put("digest",parts[2]);
        // Original path and hash are persisted before moving data. Fail closed if atomic rename is unavailable.
        write(manifest,data);
        validatePair(target,keep);
        if(payload.exists())throw new IOException("Konflikt pliku kwarantanny.");
        Files.move(target.path.toPath(),payload.toPath(),StandardCopyOption.ATOMIC_MOVE);
        return data;
    }
    JSONArray list()throws Exception{
        JSONArray result=new JSONArray();File[] dirs=root().listFiles();if(dirs==null)return result;
        for(File d:dirs){
            try{
                if(!d.isDirectory()||Files.isSymbolicLink(d.toPath())||!d.getName().matches("[0-9a-f-]{36}"))continue;
                File p=new File(d,"payload"),m=new File(d,"entry.json");
                if(!p.isFile()||!m.isFile()||Files.isSymbolicLink(p.toPath())||Files.isSymbolicLink(m.toPath()))continue;
                JSONObject entry=read(m);if(!d.getName().equals(entry.getString("id")))continue;
                result.put(entry);
            }catch(Exception ignored){}
        }return result;
    }
    boolean restore(String id)throws Exception{
        if(!id.matches("[0-9a-f-]{36}"))throw new IOException("Nieprawidłowy identyfikator.");
        File dir=new File(root(),id),payload=new File(dir,"payload"),manifest=new File(dir,"entry.json");
        if(!dir.getCanonicalFile().equals(dir)||Files.isSymbolicLink(payload.toPath())||Files.isSymbolicLink(manifest.toPath()))throw new IOException("Nieprawidłowy wpis.");
        JSONObject entry=read(manifest);if(!id.equals(entry.getString("id")))throw new IOException("Nieprawidłowy wpis.");
        File target=new File(entry.getString("path"));CleanupEngine.validatePath(target);
        if(target.exists()||!target.getParentFile().isDirectory())throw new IOException("Ścieżka docelowa zajęta albo katalog nie istnieje. Nie nadpisano plików.");
        if(!payload.isFile()||payload.length()!=entry.getLong("size")||!digest(payload).equals(entry.getString("digest")))throw new IOException("Zawartość kwarantanny jest niezgodna.");
        // Use the Android POSIX API directly: the FileChannel close path can report EIO
        // on emulated shared storage. O_EXCL guarantees an existing destination is untouched.
        StructStat created=copyExclusive(payload,target);
        CleanupEngine.validatePath(target);
        StructStat actual=Os.stat(target.getPath());
        if(created.st_dev!=actual.st_dev||created.st_ino!=actual.st_ino||
           target.length()!=entry.getLong("size")||!digest(target).equals(entry.getString("digest")))
            throw new IOException("Przywrócona kopia nie przeszła weryfikacji. Oryginał pozostaje w kwarantannie.");
        target.setLastModified(entry.getLong("time"));
        // If deletion fails, both copies remain; the entry can be inspected later.
        // Verify the identity again before removing the only quarantined copy.
        CleanupEngine.validatePath(target);
        StructStat last=Os.stat(target.getPath());
        if(last.st_dev!=created.st_dev||last.st_ino!=created.st_ino||last.st_size!=entry.getLong("size")||
           !digest(target).equals(entry.getString("digest")))throw new IOException("Plik docelowy zmienił się. Oryginał pozostaje w kwarantannie.");
        Files.delete(payload.toPath());manifest.delete();dir.delete();return true;
    }
    private static StructStat copyExclusive(File source,File target)throws Exception{
        FileDescriptor fd;
        try{
            fd=Os.open(target.getPath(),OsConstants.O_RDWR|OsConstants.O_CREAT|OsConstants.O_EXCL|OsConstants.O_NOFOLLOW,0660);
        }catch(ErrnoException ex){
            if(ex.errno==OsConstants.EEXIST)throw new IOException("Ścieżka docelowa zajęta. Nie nadpisano plików.",ex);
            throw new IOException("Nie można utworzyć pliku docelowego: "+ex.getMessage(),ex);
        }
        boolean synced=false;StructStat identity;
        try{
            identity=Os.fstat(fd);
            try(InputStream in=new BufferedInputStream(new FileInputStream(source))){
                byte[] buffer=new byte[131072];int n;
                while((n=in.read(buffer))!=-1){
                    int at=0;while(at<n){int written=Os.write(fd,buffer,at,n-at);if(written<=0)throw new IOException("Niepełny zapis.");at+=written;}
                }
            }
            Os.fsync(fd);synced=true;
        }catch(Exception ex){
            throw new IOException("Zapis lub synchronizacja nieudana. Oryginał pozostaje w kwarantannie: "+ex.getMessage(),ex);
        }finally{
            try{Os.close(fd);}catch(ErrnoException ex){
                if(synced&&ex.errno==OsConstants.EIO){
                    // Some FUSE implementations return EIO on release even after a successful
                    // fsync. The caller MUST independently reopen, hash and check identity.
                    android.util.Log.w("MyleanVault","EIO after fsync; verifying destination independently",ex);
                }else if(synced)throw new IOException("Nie udało się zamknąć pliku docelowego: "+ex.getMessage(),ex);
                else android.util.Log.w("MyleanVault","Close after failed write",ex);
            }
        }
        return identity;
    }
}
