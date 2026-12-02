package dev.kanik.myleaner;

import android.content.Context;
import android.os.*;
import android.provider.MediaStore;
import android.database.Cursor;
import android.system.Os;
import android.system.StructStat;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import android.system.OsConstants;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class RecoveryEngine {
    interface Listener {void report(JSONObject progress);}
    private static final int LIMIT=5000, VISIT_LIMIT=100000;
    private final Context context;
    private final Map<String,JSONObject> entries=new LinkedHashMap<>();
    private final Set<String> seen=new HashSet<>();
    private int visited,skipped;
    private boolean limited;
    private static final long DEEP_BUDGET=8L*1024*1024*1024, CONTAINER_LIMIT=256L*1024*1024;
    private static final int DEEP_FILES=20000;
    private final Set<String> contentHashes=new HashSet<>();
    RecoveryEngine(Context c){context=c.getApplicationContext();}
    void reset(){entries.clear();seen.clear();contentHashes.clear();}
    private File root()throws IOException{return Environment.getExternalStorageDirectory().getCanonicalFile();}
    private boolean safe(File f)throws IOException{
        File root=root();String path=f.getAbsolutePath();
        if(!path.startsWith(root.getPath()+File.separator)||!path.equals(f.getCanonicalPath()))return false;
        String relative=path.substring(root.getPath().length()+1);
        if(relative.matches("(?i)^(Android/(data|obb)|\\.myleaner-quarantine)(/.*)?$") )return false;
        File at=root;
        for(String part:relative.split("/")){
            at=new File(at,part);if(Files.isSymbolicLink(at.toPath()))return false;
        }
        return true;
    }
    private void add(File f,String name,String kind,String mediaId)throws Exception{
        // Cache thumbnails have no reliable original-file linkage on public Android APIs.
        if(!"trash".equals(kind)&&!"backup".equals(kind)&&!"hiddenTrash".equals(kind))return;
        if(isThumbnailPath(f))return;
        if(entries.size()>=LIMIT){limited=true;return;}
        if(!safe(f)||!f.isFile()||f.length()<=0||!f.canRead()||!seen.add(f.getPath()))return;
        if(f.getName().equals(".nomedia")||f.getName().equals("is_legacy_not_exist_file"))return;
        StructStat stat=Os.stat(f.getPath());
        String id=UUID.randomUUID().toString();
        entries.put(id,new JSONObject().put("id",id).put("path",f.getAbsolutePath()).put("name",name==null||name.isEmpty()?f.getName():name)
            .put("kind",kind).put("size",stat.st_size).put("time",f.lastModified()).put("dev",stat.st_dev).put("ino",stat.st_ino)
            .put("mediaId",mediaId==null?JSONObject.NULL:mediaId));
    }
    private static boolean isThumbnailPath(File f){
        for(File p=f;p!=null;p=p.getParentFile()){
            String n=p.getName().toLowerCase(Locale.ROOT);
            if(n.equals(".thumbnails")||n.equals("thumbnails")||n.equals(".thumbs")||n.equals("hlthumbs")||n.equals(".hlthumbs")||n.equals("thumbs"))return true;
        }
        return false;
    }
    private boolean candidate(File f,String kind){
        String n=f.getName().toLowerCase(Locale.ROOT);
        if(n.startsWith(".")||n.equals("is_legacy_not_exist_file"))return false;
        if(isThumbnailPath(f))return false;
        if(kind.equals("backup"))return n.endsWith(".bak")||n.endsWith(".backup")||n.endsWith(".old")||n.endsWith(".orig")||n.endsWith(".zip")||n.endsWith(".7z")||n.endsWith(".tar")||n.endsWith(".gz");
        return true;
    }
    private void walk(File start,String kind,AtomicBoolean stop,Listener listener)throws Exception{
        ArrayDeque<File> stack=new ArrayDeque<>();stack.push(start);
        while(!stack.isEmpty()&&!stop.get()&&!limited){
            File dir=stack.pop();if(!safe(dir)||!dir.isDirectory())continue;
            File[] files=dir.listFiles();if(files==null){skipped++;continue;}
            for(File f:files){
                if(stop.get()||limited)break;
                if(++visited>VISIT_LIMIT){limited=true;break;}
                if(visited%128==0)listener.report(new JSONObject().put("phase","Sprawdzanie dostępnych pozostałości").put("found",entries.size()));
                try{
                    if(!safe(f))continue;
                    if(f.isDirectory()){stack.push(f);continue;}
                    if(candidate(f,kind))add(f,f.getName(),kind,null);
                }catch(Exception ex){skipped++;}
            }
        }
    }
    private boolean recoveredOutput(File f)throws IOException{return f.getAbsolutePath().startsWith(root().getPath()+"/Download/Mylean-Recovered-");}
    private void hiddenTrash(File root,AtomicBoolean stop,Listener listener)throws Exception{
        ArrayDeque<File> stack=new ArrayDeque<>();stack.push(root);
        ScanRules rules=ScanRules.load(context);
        while(!stack.isEmpty()&&!stop.get()&&!limited){
            File dir=stack.pop();File[] children=dir.listFiles();if(children==null){skipped++;continue;}
            for(File f:children){if(stop.get()||limited)break;if(++visited>VISIT_LIMIT){limited=true;break;}
                try{if(!safe(f)||recoveredOutput(f)||rules.contains(f))continue;if(f.isDirectory()){stack.push(f);continue;}
                    String n=f.getName();if(n.matches("^\\.trashed-[0-9]+-.+")){String name=n.replaceFirst("^\\.trashed-[0-9]+-","");add(f,name,"hiddenTrash",null);}
                }catch(Exception ex){skipped++;}
            }
            if(visited%128==0)listener.report(new JSONObject().put("phase","Szukanie ukrytych plików kosza").put("found",entries.size()));
        }
    }
    private static boolean cacheContainer(File f){
        String n=f.getName().toLowerCase(Locale.ROOT);
        if(n.equals(".nomedia")||n.startsWith(".trashed-")||n.startsWith(".pending-"))return false;
        if(isThumbnailPath(f))return true;
        if(n.matches(".*\\.(db|sqlite|sqlite3|db-wal|sqlite-wal|cache|tmp|thumb|thumbdata|blob|dat|bin)$")||n.startsWith(".thumbdata")||n.endsWith("-wal"))return true;
        for(File d=f.getParentFile();d!=null;d=d.getParentFile()){String k=d.getName().toLowerCase(Locale.ROOT);if(k.equals("cache")||k.equals(".cache")||k.equals("temp")||k.equals(".temp"))return true;}
        return false;
    }
    JSONObject deep(AtomicBoolean stop,Listener listener)throws Exception{
        reset();visited=0;skipped=0;limited=false;long scanned=0;int containers=0;
        ScanRules rules=ScanRules.load(context);ArrayDeque<File> stack=new ArrayDeque<>();stack.push(root());
        while(!stack.isEmpty()&&!stop.get()&&!limited){
            File dir=stack.pop();File[] children=dir.listFiles();if(children==null){skipped++;continue;}
            for(File f:children){if(stop.get()||limited)break;if(++visited>VISIT_LIMIT){limited=true;break;}
                try{
                    if(!safe(f)||recoveredOutput(f)||rules.contains(f))continue;if(f.isDirectory()){stack.push(f);continue;}
                    if(!cacheContainer(f)||!f.isFile()||!f.canRead())continue;
                    StructStat stat=Os.lstat(f.getPath());if(!OsConstants.S_ISREG(stat.st_mode)||stat.st_size<=0)continue;
                    if(stat.st_size>CONTAINER_LIMIT){skipped++;continue;}
                    if(++containers>DEEP_FILES||stat.st_size>DEEP_BUDGET-scanned){limited=true;break;}
                    final long base=scanned;scanned+=stat.st_size;
                    try(FileInputStream in=new FileInputStream(f)){
                        RawCarver.Result result=RawCarver.scan(in.getChannel(),stop,(done,total,found)->{
                            try{listener.report(new JSONObject().put("phase","Wyszukiwanie osadzonych danych").put("bytes",base+done).put("found",entries.size()+found));}catch(JSONException ignored){}
                        });
                        StructStat after=Os.lstat(f.getPath());if(stat.st_dev!=after.st_dev||stat.st_ino!=after.st_ino||stat.st_size!=after.st_size||stat.st_mtime!=after.st_mtime||stat.st_ctime!=after.st_ctime){skipped++;continue;}
                        for(RawCarver.Hit hit:result.hits){
                            if(stop.get())break;
                            if(entries.size()>=LIMIT){limited=true;break;}
                            boolean whole=hit.offset==0&&hit.size==stat.st_size;
                            // Whole files in generic containers are not evidence of deletion.
                            if(whole&&!isThumbnailPath(f))continue;
                            if(!contentHashes.add(hit.hash))continue;
                            String id=UUID.randomUUID().toString();
                            entries.put(id,new JSONObject().put("id",id).put("path",f.getAbsolutePath()).put("name","Mylean_"+hit.hash.substring(0,12)+"."+hit.format)
                                .put("kind",isThumbnailPath(f)?"thumbnail":"embedded").put("format",hit.format).put("offset",hit.offset).put("size",hit.size)
                                .put("sourceSize",stat.st_size).put("time",f.lastModified()).put("dev",stat.st_dev).put("ino",stat.st_ino).put("ctime",stat.st_ctime)
                                .put("hash",hit.hash).put("mediaId",JSONObject.NULL));
                        }
                        if(result.limited)skipped++;
                    }
                }catch(Exception ex){if(!stop.get())skipped++;}
            }
        }
        JSONArray rows=new JSONArray();long bytes=0;for(JSONObject e:entries.values()){bytes+=e.getLong("size");rows.put(publicRow(e));}
        return new JSONObject().put("rows",rows).put("bytes",bytes).put("scannedBytes",scanned).put("deep",true).put("limited",limited).put("skipped",skipped).put("partial",limited||skipped>0).put("cancelled",stop.get());
    }
    JSONObject scan(AtomicBoolean stop,Listener listener)throws Exception{
        reset();visited=0;skipped=0;limited=false;
        File root=root();
        listener.report(new JSONObject().put("phase","Odczyt kosza systemowego"));
        if(Build.VERSION.SDK_INT>=30&&!stop.get()){
            Bundle q=new Bundle();q.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_ONLY);
            try(Cursor c=context.getContentResolver().query(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                new String[]{"_id","_display_name","_size","_data","is_trashed"},q,null)){
                if(c!=null)while(c.moveToNext()&&!stop.get()&&!limited){
                    if(++visited>VISIT_LIMIT){limited=true;break;}
                    if(c.getInt(4)!=1||c.isNull(3))continue;
                    try{File f=new File(c.getString(3));if(f.length()==c.getLong(2))add(f,c.getString(1),"trash",Long.toString(c.getLong(0)));}catch(Exception ex){skipped++;}
                }
            }catch(Exception ex){skipped++;}
        }
        // Independent of the cleanup scan and never accesses private app directories.
        walk(new File(root,"Android/.Trash"),"trash",stop,listener);
        hiddenTrash(root,stop,listener);
        // Do not enumerate ordinary thumbnail caches: absence from MediaStore is not proof of deletion.
        for(String p:Arrays.asList("Backups","Backup","Download/Backups","Download/Backup","Documents/Backups","Documents/Backup"))
            walk(new File(root,p),"backup",stop,listener);
        JSONArray rows=new JSONArray();long bytes=0;
        for(JSONObject e:entries.values()){bytes+=e.getLong("size");rows.put(publicRow(e));}
        return new JSONObject().put("rows",rows).put("bytes",bytes).put("limited",limited).put("skipped",skipped).put("partial",limited||skipped>0).put("cancelled",stop.get());
    }
    private JSONObject publicRow(JSONObject e)throws JSONException{
        return new JSONObject().put("id",e.getString("id")).put("path",e.getString("path")).put("name",e.getString("name")).put("kind",e.getString("kind")).put("size",e.getLong("size")).put("time",e.getLong("time")).put("format",e.optString("format"));
    }
    private File checked(JSONObject e)throws Exception{
        File f=new File(e.getString("path"));if(!safe(f)||(!e.has("offset")&&isThumbnailPath(f))||!f.isFile())throw new IOException("Plik źródłowy jest niedostępny.");
        StructStat s=Os.lstat(f.getPath());
        if(!OsConstants.S_ISREG(s.st_mode)||s.st_dev!=e.getLong("dev")||s.st_ino!=e.getLong("ino")||s.st_size!=e.optLong("sourceSize",e.getLong("size"))||f.lastModified()!=e.getLong("time")||(e.has("ctime")&&s.st_ctime!=e.getLong("ctime")))throw new IOException("Plik zmienił się od skanowania.");
        if(!e.isNull("mediaId")){
            Bundle q=new Bundle();q.putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_ONLY);
            android.net.Uri uri=android.content.ContentUris.withAppendedId(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),Long.parseLong(e.getString("mediaId")));
            try(Cursor c=context.getContentResolver().query(uri,new String[]{"is_trashed","_data"},q,null)){
                if(c==null||!c.moveToFirst()||c.getInt(0)!=1||!f.getPath().equals(c.getString(1)))throw new IOException("Plik nie jest już w koszu.");
            }
        }
        return f;
    }
    File preview(String id)throws Exception{
        JSONObject e=entries.get(id);if(e==null)throw new IOException("Nieznany wynik.");
        if(e.has("offset"))throw new IOException("Najpierw zapisz kopię osadzonych danych.");
        return checked(e);
    }
    private void extract(JSONObject e,File target,AtomicBoolean stop)throws Exception{
        File source=checked(e);long size=e.getLong("size"),offset=e.getLong("offset");
        try(FileInputStream in=new FileInputStream(source)){
            RawCarver.Reader reader=new RawCarver.Reader(in.getChannel(),stop);
            if(offset<0||size<=0||size>reader.size-offset||!e.getString("hash").equals(reader.hash(offset,size)))throw new IOException("Plik zmienił się od skanowania.");
            if(!target.createNewFile())throw new IOException("Plik docelowy już istnieje.");
            try(FileOutputStream out=new FileOutputStream(target)){byte[] b=new byte[131072];long left=size,at=offset;while(left>0){int n=reader.read(at,b,0,(int)Math.min(left,b.length));if(n<=0)throw new EOFException();out.write(b,0,n);left-=n;at+=n;}out.getFD().sync();}
            checked(e);
            // RawCarver uses hexadecimal SHA-256; VersionVault returns Base64 SHA-256.
            StringBuilder actual=new StringBuilder();
            for(byte v:android.util.Base64.decode(VersionVault.digest(target),android.util.Base64.NO_WRAP))actual.append(String.format(Locale.ROOT,"%02x",v&255));
            if(target.length()!=size||!e.getString("hash").equals(actual.toString()))throw new IOException("Niepełna kopia.");
        }
    }
    String thumbnail(String id)throws Exception{
        JSONObject e=entries.get(id);if(e==null||!e.has("offset")||!Arrays.asList("jpg","png","gif","webp").contains(e.optString("format"))||e.getLong("size")>32L*1024*1024)throw new IOException("Podgląd niedostępny.");
        File source=checked(e);byte[] bytes=new byte[(int)e.getLong("size")];
        try(FileInputStream in=new FileInputStream(source)){RawCarver.Reader reader=new RawCarver.Reader(in.getChannel(),new AtomicBoolean());long at=e.getLong("offset");if(!e.getString("hash").equals(reader.hash(at,bytes.length)))throw new IOException("Plik zmienił się od skanowania.");int n=reader.read(at,bytes,0,bytes.length);if(n!=bytes.length)throw new EOFException();}
        checked(e);android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
        if(options.outWidth<=0||options.outHeight<=0||options.outWidth>50000||options.outHeight>50000)throw new IOException("Podgląd niedostępny.");
        int sample=1;while(Math.max(options.outWidth,options.outHeight)/sample>1024)sample*=2;options.inJustDecodeBounds=false;options.inSampleSize=sample;
        android.graphics.Bitmap bm=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(bm==null)throw new IOException("Podgląd niedostępny.");
        try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!bm.compress(android.graphics.Bitmap.CompressFormat.JPEG,80,out))throw new IOException("Podgląd niedostępny.");return "data:image/jpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);}finally{bm.recycle();}
    }
    private String safeName(String name){
        String n=name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("^[. ]+|[. ]+$","");
        if(n.length()>100)n=n.substring(0,100);
        return n.isEmpty()?"odzyskany.bin":n;
    }
    JSONObject copy(JSONArray ids,AtomicBoolean stop,Listener listener)throws Exception{
        if(ids.length()<1||ids.length()>LIMIT)throw new IOException("Nieprawidłowy wybór.");
        Set<String> selected=new LinkedHashSet<>();
        for(int i=0;i<ids.length();i++){String id=ids.getString(i);if(!entries.containsKey(id)||!selected.add(id))throw new IOException("Nieprawidłowy wynik odzyskiwania.");}
        File downloads=new File(root(),"Download");
        if(!safe(downloads)||!downloads.isDirectory())throw new IOException("Katalog Pobrane jest niedostępny.");
        File dest=new File(downloads,"Mylean-Recovered-"+UUID.randomUUID());if(!dest.mkdir()||!safe(dest))throw new IOException("Nie można przygotować katalogu docelowego.");
        int done=0,complete=0;long bytes=0;JSONArray failed=new JSONArray();
        for(String id:selected){
            if(stop.get())break;
            JSONObject e=entries.get(id);
            File partial=new File(dest,id+".partial");
            try{
                File source=checked(e);long size=e.getLong("size");
                if(dest.getUsableSpace()<size+64L*1024*1024)throw new IOException("Za mało wolnego miejsca.");
                if(e.has("offset"))extract(e,partial,stop);
                else{String hash=VersionVault.digest(source);checked(e);if(stop.get())break;
                    VersionVault.copyExclusive(source,partial);
                    if(partial.length()!=size||!hash.equals(VersionVault.digest(partial))||!hash.equals(VersionVault.digest(checked(e))))
                        throw new IOException("Niepełna kopia lub zmienione źródło.");}
                if(stop.get())throw new InterruptedIOException("Zatrzymano.");
                File target=new File(dest,id+"_"+safeName(e.getString("name")));
                Files.move(partial.toPath(),target.toPath());
                complete++;bytes+=size;
                android.media.MediaScannerConnection.scanFile(context,new String[]{target.getPath()},null,null);
            }catch(Exception ex){try{Files.deleteIfExists(partial.toPath());}catch(Exception ignored){}failed.put(new JSONObject().put("path",e.getString("path")).put("error",ex.getMessage()==null?"Błąd odczytu":ex.getMessage()));}
            listener.report(new JSONObject().put("phase","Kopiowanie dostępnych danych").put("done",++done).put("total",selected.size()).put("bytes",bytes));
        }
        return new JSONObject().put("complete",complete).put("total",selected.size()).put("bytes",bytes).put("folder",dest.getPath()).put("failed",failed).put("partial",failed.length()>0).put("cancelled",stop.get());
    }
}
