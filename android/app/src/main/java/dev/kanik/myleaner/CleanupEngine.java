package dev.kanik.myleaner;

import android.os.Environment;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class CleanupEngine {
    interface Listener {void report(JSONObject progress);}
    private static final Set<String> PUBLIC = new HashSet<>(Arrays.asList("Download","Documents","DCIM","Pictures","Movies","Music","Podcasts","Audiobooks","Recordings"));
    static boolean protectedPart(String s){
        return s.startsWith(".")||Arrays.asList("android","whatsapp","backup","backups","node_modules","windows","appdata","programdata","program files","program files (x86)").contains(s.toLowerCase(Locale.ROOT));
    }
    static void validatePath(File path)throws IOException{validatePath(path,false);}
    // A retained copy is only read, never modified. It may live in an app media folder
    // (Android/media/..., WhatsApp, Telegram) so the duplicate in a public folder can go.
    // Hidden folders (.Trash, .thumbnails, caches) and Android/data stay excluded.
    static void validateKeeper(File path)throws IOException{
        File root=Environment.getExternalStorageDirectory().getCanonicalFile();
        String actual=path.getAbsolutePath(),canonical=path.getCanonicalPath();
        if(!canonical.equals(actual)||!canonical.startsWith(root.getPath()+File.separator))throw new IOException("Ścieżka poza dozwoloną pamięcią lub dowiązanie.");
        String[] parts=canonical.substring(root.getPath().length()+1).split("/");
        if(parts.length<2)throw new IOException("Nieprawidłowa lokalizacja kopii.");
        if(parts[0].equals("Android")&&!parts[1].equals("media"))throw new IOException("Chroniona lokalizacja.");
        File current=root;
        for(String part:parts){
            if(part.startsWith("."))throw new IOException("Ukryta lokalizacja.");
            current=new File(current,part);
            if(Files.isSymbolicLink(current.toPath()))throw new IOException("Dowiązanie symboliczne.");
        }
    }
    static boolean keeperAllowed(DeviceScan.Item keep){
        if(keep.cleanupEligible)return true;
        try{validateKeeper(keep.path);return DeviceScan.Item.regular(keep.identity)&&!TemporaryEngine.partialName(keep.path);}catch(Exception ex){return false;}
    }
    static void validateScanDirectory(File dir)throws IOException{validatePath(dir,true);}
    private static void validatePath(File path,boolean directory)throws IOException{
        File root=Environment.getExternalStorageDirectory().getCanonicalFile();
        String actual=path.getAbsolutePath();
        String canonical=path.getCanonicalPath();
        if(!canonical.equals(actual)||!canonical.startsWith(root.getPath()+File.separator))
            throw new IOException("Ścieżka poza dozwoloną pamięcią lub dowiązanie.");
        String[] parts=canonical.substring(root.getPath().length()+1).split("/");
        if(parts.length<(directory?1:2)||!PUBLIC.contains(parts[0]))throw new IOException("Katalog poza zakresem bezpiecznego sprzątania.");
        File current=root;
        for(String part:parts){
            if(protectedPart(part))throw new IOException("Chroniona lokalizacja.");
            current=new File(current,part);
            if(Files.isSymbolicLink(current.toPath()))throw new IOException("Dowiązanie symboliczne.");
        }
    }
    static void verify(DeviceScan.Item target,DeviceScan.Item keep,AtomicBoolean stop)throws Exception{
        if(target==keep||target.group<0||target.group!=keep.group||target.size<=0||target.size!=keep.size
            ||target.digest==null||!target.digest.equals(keep.digest))throw new IOException("Brak potwierdzenia identyczności ze skanu.");
        if(!target.cleanupEligible||!keeperAllowed(keep))throw new IOException("Chroniona lokalizacja lub plik.");
        VersionVault.validateLocation(target.path);if(keep.cleanupEligible)VersionVault.validateLocation(keep.path);else validateKeeper(keep.path);
        if(TemporaryEngine.partialName(target.path)||TemporaryEngine.partialName(keep.path))throw new IOException("Niedokończone pobrania wymagają osobnego wyboru.");
        if(!target.unchanged()||!keep.unchanged()||Files.isSameFile(target.path.toPath(),keep.path.toPath()))
            throw new IOException("Plik zmienił się od skanowania albo wskazano ten sam plik.");
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] a=new byte[131072],b=new byte[a.length];
        long read=0;
        try(InputStream x=new FileInputStream(target.path);InputStream y=new FileInputStream(keep.path)){
            while(true){
                if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Zatrzymano.");
                int n=Main.fill(x,a),m=Main.fill(y,b);
                if(n!=m)throw new IOException("Kopie różnią się.");
                for(int i=0;i<n;i++)if(a[i]!=b[i])throw new IOException("Kopie różnią się.");
                if(n==0)break;
                md.update(a,0,n);read+=n;
                if(read>target.size)throw new IOException("Plik zmienił rozmiar.");
            }
        }
        if(read!=target.size||!target.digest.equals(Base64.encodeToString(md.digest(),Base64.NO_WRAP))
            ||!target.unchanged()||!keep.unchanged())throw new IOException("Zawartość zmieniła się od skanu.");
    }
    static JSONObject run(List<DeviceScan.Item> files,JSONArray pairs,AtomicBoolean stop,Listener listener)throws Exception{
        if(pairs.length()<1||pairs.length()>10000)throw new IOException("Nieprawidłowa liczba plików.");
        LinkedHashMap<Integer,Integer> plan=new LinkedHashMap<>();
        for(int i=0;i<pairs.length();i++){
            JSONArray p=pairs.getJSONArray(i);if(p.length()!=2)throw new IOException("Nieprawidłowy plan.");
            int a=p.getInt(0),b=p.getInt(1);
            if(a<0||b<0||a>=files.size()||b>=files.size()||a==b||plan.putIfAbsent(a,b)!=null)
                throw new IOException("Nieprawidłowe identyfikatory plików.");
        }
        for(int b:plan.values())if(plan.containsKey(b))throw new IOException("Plan usuwa zachowywaną kopię.");
        JSONArray removed=new JSONArray(),failed=new JSONArray();long bytes=0;
        int done=0;
        for(Map.Entry<Integer,Integer> e:plan.entrySet()){
            if(stop.get()||Thread.currentThread().isInterrupted())break;
            int id=e.getKey();DeviceScan.Item target=files.get(id),keep=files.get(e.getValue());
            try{
                verify(target,keep,stop);
                if(stop.get())break;
                VersionVault.validateLocation(target.path);if(keep.cleanupEligible)VersionVault.validateLocation(keep.path);else validateKeeper(keep.path);
                if(!target.unchanged()||!keep.unchanged())throw new IOException("Plik zmienił się przed usunięciem.");
                Files.delete(target.path.toPath());
                removed.put(Integer.toString(id));bytes+=target.size;
            }catch(InterruptedIOException ex){stop.set(true);break;}
            catch(Exception ex){failed.put(new JSONObject().put("id",Integer.toString(id)).put("path",target.path.getAbsolutePath()).put("error",ex.getMessage()==null?"Nie można usunąć":ex.getMessage()));}
            listener.report(new JSONObject().put("done",++done).put("total",plan.size()).put("bytes",bytes).put("path",target.path.getName()));
        }
        return new JSONObject().put("removed",removed).put("failed",failed).put("bytes",bytes).put("cancelled",stop.get()).put("total",plan.size()).put("processed",done);
    }
}
