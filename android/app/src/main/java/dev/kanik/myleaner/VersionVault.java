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
    private final File privateBase;
    VersionVault(File files){privateBase=files;}
    private File checkedRoot(File base,String name,boolean create)throws IOException{
        File dir=new File(base.getCanonicalFile(),name);
        if(!dir.exists()){
            if(!create)return null;
            if(!dir.mkdir())throw new IOException("Nie można utworzyć kwarantanny.");
        }
        if(!dir.isDirectory()||!dir.getCanonicalFile().equals(dir)||Files.isSymbolicLink(dir.toPath()))throw new IOException("Nieprawidłowy katalog kwarantanny.");
        return dir;
    }
    private File root()throws IOException{return checkedRoot(privateBase,"quarantine",true);}
    private File legacyRoot()throws IOException{return checkedRoot(Environment.getExternalStorageDirectory(),".myleaner-quarantine",false);}
    private File findDirectory(String id)throws IOException{
        File d=new File(root(),id);if(d.exists())return d;
        File old=legacyRoot();if(old==null)throw new IOException("Nie znaleziono pliku kwarantanny.");
        return new File(old,id);
    }
    static String ext(File f){String n=f.getName();int i=n.lastIndexOf('.');return i<0?"":n.substring(i+1).toLowerCase(Locale.ROOT);}
    interface Chunk {void accept(byte[] bytes,int n)throws Exception;}
    // FUSE can report an EIO on release of a read-only descriptor after all
    // data was delivered. Never accept a short read, read error or changed file.
    // The returned data is subsequently checked against the recorded SHA-256.
    private static void readStable(File f,Chunk consumer)throws Exception{
        FileDescriptor fd=Os.open(f.getPath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW,0);
        boolean complete=false;StructStat before;
        try{
            before=Os.fstat(fd);
            if(!OsConstants.S_ISREG(before.st_mode))throw new IOException("Nie jest zwykłym plikiem.");
            byte[] buffer=new byte[131072];long total=0;
            while(true){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                int n=Os.read(fd,buffer,0,buffer.length);
                if(n==0)break;
                total+=n;if(total>before.st_size)throw new IOException("Plik zmienił rozmiar.");
                consumer.accept(buffer,n);
            }
            StructStat after=Os.fstat(fd);
            if(total!=before.st_size||before.st_size!=after.st_size||before.st_mtime!=after.st_mtime||
               before.st_ino!=after.st_ino||before.st_dev!=after.st_dev||before.st_ctime!=after.st_ctime)
                throw new IOException("Plik zmienił się podczas odczytu.");
            complete=true;
        }finally{
            try{Os.close(fd);}catch(ErrnoException ex){
                if(complete&&ex.errno!=OsConstants.EIO)throw ex;
                android.util.Log.w("MyleanVault","Read-only descriptor close, complete="+complete,ex);
            }
        }
        StructStat current=Os.stat(f.getPath());
        if(current.st_dev!=before.st_dev||current.st_ino!=before.st_ino||current.st_size!=before.st_size||
           current.st_mtime!=before.st_mtime||current.st_ctime!=before.st_ctime)throw new IOException("Plik zmienił się po odczycie.");
    }
    static String digest(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        readStable(f,(bytes,n)->md.update(bytes,0,n));
        return Base64.encodeToString(md.digest(),Base64.NO_WRAP);
    }
    static void validateLocation(File path)throws IOException{
        CleanupEngine.validatePath(path);validateProjectAncestors(path.getParentFile());
    }
    static void validateScanDirectory(File dir)throws IOException{
        CleanupEngine.validateScanDirectory(dir);validateProjectAncestors(dir);
    }
    private static void validateProjectAncestors(File directory)throws IOException{
        File root=Environment.getExternalStorageDirectory().getCanonicalFile();
        for(File p=directory;p!=null&&!p.equals(root);p=p.getParentFile()){
            for(String marker:Arrays.asList(".git","package.json","settings.gradle","settings.gradle.kts","pyproject.toml","ProjectSettings",".svn","Cargo.toml","CMakeLists.txt","go.mod","project.godot","pom.xml","build.gradle","build.gradle.kts"))
                if(new File(p,marker).exists())throw new IOException("Chroniony katalog projektu.");
        }
    }
    static boolean eligible(File path){
        if(!FORMATS.contains(ext(path)))return false;
        try{validateLocation(path);return path.isFile()&&path.getParentFile().canWrite();}catch(Exception ex){return false;}
    }
    static void validatePair(DeviceScan.Item target,DeviceScan.Item keep)throws Exception{
        if(target==keep||target.size<=0||keep.size<=0||!FORMATS.contains(ext(target.path))||!ext(target.path).equals(ext(keep.path)))throw new IOException("Wybierz dwie różne wersje tego samego typu.");
        CleanupEngine.validatePath(target.path);CleanupEngine.validatePath(keep.path);
        validateLocation(target.path);validateLocation(keep.path);
        String family=target.familyKey();
        if(!VersionSafety.pair(target.release(),keep.release())&&(family==null||!family.equals(keep.familyKey())))throw new IOException("Brak potwierdzonej rodziny wersji.");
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
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        readStable(f,(bytes,n)->{if(data.size()+n>65536)throw new IOException("Zbyt duży zapis kwarantanny.");data.write(bytes,0,n);});
        return new JSONObject(new String(data.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
    }
    long deleteReviewed(List<DeviceScan.Item> files,int a,int b,String token)throws Exception{
        String value=reviewed.remove(token);if(value==null)throw new IOException("Najpierw potwierdź wybraną wersję.");
        String[] parts=value.split(":",4);
        if(parts.length!=4||!parts[0].equals(Integer.toString(a))||!parts[1].equals(Integer.toString(b)))throw new IOException("Plan nie odpowiada sprawdzonym plikom.");
        DeviceScan.Item target=files.get(a),keep=files.get(b);validatePair(target,keep);
        if(!parts[2].equals(digest(target.path))||!parts[3].equals(digest(keep.path)))throw new IOException("Zawartość zmieniła się od sprawdzenia.");
        validatePair(target,keep);
        Files.delete(target.path.toPath());
        return target.size;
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
        // Copy and verify before removal instead of renaming into a hidden folder.
        // On shared Android storage a rename can leave stale MediaProvider/FUSE state.
        // The manifest is written first so a verified payload is recoverable after a crash.
        write(manifest,data);
        validatePair(target,keep);
        if(payload.exists())throw new IOException("Konflikt pliku kwarantanny.");
        copyExclusive(target.path,payload);
        if(payload.length()!=target.size||!digest(payload).equals(parts[2]))
            throw new IOException("Kopia kwarantanny niezgodna. Oryginał zachowany.");
        validatePair(target,keep);
        if(!parts[2].equals(digest(target.path))||!parts[3].equals(digest(keep.path)))
            throw new IOException("Pliki zmieniły się podczas przenoszenia. Oryginał zachowany.");
        validatePair(target,keep);
        Files.delete(target.path.toPath());
        return data;
    }
    JSONArray list()throws Exception{
        JSONArray result=new JSONArray();Set<String> seen=new HashSet<>();
        ArrayList<File> dirs=new ArrayList<>();File[] current=root().listFiles();if(current!=null)Collections.addAll(dirs,current);
        File old=legacyRoot();if(old!=null){File[] legacy=old.listFiles();if(legacy!=null)Collections.addAll(dirs,legacy);}
        for(File d:dirs){
            try{
                if(!d.isDirectory()||Files.isSymbolicLink(d.toPath())||!d.getName().matches("[0-9a-f-]{36}"))continue;
                File p=new File(d,"payload"),m=new File(d,"entry.json");
                if(!p.isFile()||!m.isFile()||Files.isSymbolicLink(p.toPath())||Files.isSymbolicLink(m.toPath()))continue;
                JSONObject entry=read(m);if(!d.getName().equals(entry.getString("id"))||p.length()!=entry.getLong("size"))continue;
                if(seen.add(d.getName()))result.put(entry.put("legacy",old!=null&&old.equals(d.getParentFile())));
            }catch(Exception ignored){}
        }return result;
    }
    boolean restore(String id)throws Exception{
        String stage="Odczyt metadanych";
        try{
        if(!id.matches("[0-9a-f-]{36}"))throw new IOException("Nieprawidłowy identyfikator.");
        File dir=findDirectory(id),payload=new File(dir,"payload"),manifest=new File(dir,"entry.json");
        if(!dir.getCanonicalFile().equals(dir)||Files.isSymbolicLink(payload.toPath())||Files.isSymbolicLink(manifest.toPath()))throw new IOException("Nieprawidłowy wpis.");
        JSONObject entry=read(manifest);if(!id.equals(entry.getString("id")))throw new IOException("Nieprawidłowy wpis.");
        File target=new File(entry.getString("path"));CleanupEngine.validatePath(target);
        if(target.exists()||!target.getParentFile().isDirectory())throw new IOException("Ścieżka docelowa zajęta albo katalog nie istnieje. Nie nadpisano plików.");
        stage="Odczyt danych z kwarantanny";
        if(!payload.isFile()||payload.length()!=entry.getLong("size")||!digest(payload).equals(entry.getString("digest")))throw new IOException("Zawartość kwarantanny jest niezgodna.");
        // Use the Android POSIX API directly: the FileChannel close path can report EIO
        // on emulated shared storage. O_EXCL guarantees an existing destination is untouched.
        stage="Zapis pliku docelowego";
        StructStat created=copyExclusive(payload,target);
        stage="Weryfikacja pliku docelowego";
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
        stage="Usuwanie zweryfikowanej kopii kwarantanny";
        Files.delete(payload.toPath());manifest.delete();dir.delete();return true;
        }catch(Exception ex){
            android.util.Log.e("MyleanVault","Restore failed at "+stage,ex);
            throw new IOException(stage+": "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage()),ex);
        }
    }
    static StructStat copyExclusive(File source,File target)throws Exception{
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
            readStable(source,(buffer,n)->{
                int at=0;while(at<n){int written=Os.write(fd,buffer,at,n-at);if(written<=0)throw new IOException("Niepełny zapis.");at+=written;}
            });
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
