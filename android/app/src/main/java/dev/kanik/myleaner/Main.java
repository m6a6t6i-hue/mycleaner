package dev.kanik.myleaner;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.os.storage.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public final class Main extends Activity {
    private WebView web;
    private WipeEngine wipe;
    private final VersionVault versionVault=new VersionVault();
    private final java.util.concurrent.atomic.AtomicBoolean cleanupStop=new java.util.concurrent.atomic.AtomicBoolean();
    private final java.util.concurrent.atomic.AtomicBoolean cleanupBusy=new java.util.concurrent.atomic.AtomicBoolean();
    private boolean darkSystem(){return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private List<DeviceScan.Item> files=Collections.emptyList();
    private final Map<String,JSONObject> trashSnapshot=new LinkedHashMap<>();
    private int pending=-1, viewing=-1;
    public void onCreate(Bundle state){
        super.onCreate(state); wipe=new WipeEngine(getFilesDir());wipe.cleanStale();web=new WebView(this);setContentView(web);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowContentAccess(false);web.getSettings().setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
        });
        web.addJavascriptInterface(new Bridge(),"MyleanerAndroid");
        web.loadUrl("file:///android_asset/index.html");
    }
    class Bridge {
        @JavascriptInterface public void send(String raw){
            try{
                JSONObject req=new JSONObject(raw);int n=req.getInt("n");String op=req.getString("op");JSONArray a=req.getJSONArray("args");
                if("cleanupCancel".equals(op)){cleanupStop.set(true);reply(n,true,null);return;}
                if("cleanupCopies".equals(op)){if(!cleanupBusy.compareAndSet(false,true)){reply(n,null,"Sprzątanie już trwa.");return;}cleanupStop.set(false);worker.execute(()->{try{if(!allowed())throw new IOException("Brak dostępu do plików.");JSONObject result=CleanupEngine.run(files,new JSONArray(a.getString(0)),cleanupStop,event->runOnUiThread(()->{if(!isDestroyed())web.evaluateJavascript("window.cleanupProgress("+event.toString()+")",null);}));reply(n,result,null);}catch(Exception ex){reply(n,null,ex.getMessage());}finally{cleanupBusy.set(false);}});return;}
                if("wipeCancel".equals(op)){wipe.cancel();reply(n,true,null);return;}
                if("wipe".equals(op))wipe.cancelled.set(false);
                if("scan".equals(op)){runOnUiThread(()->requestScan(n));return;}
                worker.execute(()->{try{
                    switch(op){
                        case "themeGet": reply(n,new JSONObject().put("mode",getPreferences(0).getString("theme","system")).put("dark",darkSystem()),null);break;
                        case "themeSet": {String mode=a.getString(0);if(!Arrays.asList("system","light","dark").contains(mode))throw new IOException("Nieznany motyw.");getPreferences(0).edit().putString("theme",mode).apply();reply(n,true,null);break;}
                        case "historyGet": reply(n,getPreferences(0).getString("operationHistory","[]"),null);break;
                        case "historySet": {String value=a.getString(0);if(value.length()>32768||new JSONArray(value).length()>50)throw new IOException("Nieprawidłowa historia.");if(!getPreferences(0).edit().putString("operationHistory",value).commit())throw new IOException("Nie zapisano historii.");reply(n,true,null);break;}
                        case "wipeCapacity": reply(n,wipe.capacity(),null);break;
                        case "wipe": {JSONObject result=wipe.run(Long.parseLong(a.getString(0)),a.getString(1).split(","),Boolean.parseBoolean(a.getString(2)),event->runOnUiThread(()->{if(!isDestroyed())web.evaluateJavascript("window.wipeProgress("+event.toString()+")",null);}));reply(n,result,null);break;}
                        case "view": { File selected=file(a,0);runOnUiThread(()->{if(viewing!=-1){reply(n,false,null);return;}viewing=n;startActivityForResult(new Intent(Main.this,PreviewActivity.class).putExtra("path",selected.getPath()),92);});break; }
                        case "zip":
                            try(InputStream x=open(file(a,0));InputStream y=open(file(a,1))){reply(n,Archives.diff(getCacheDir(),x,y),null);}break;
                        case "equal": reply(n,equal(file(a,0),file(a,1)),null);break;
                        case "document":try(InputStream in=open(file(a,0))){reply(n,Archives.document(getCacheDir(),in),null);}break;
                        case "preview":
                            try(InputStream in=open(file(a,0))) {
                                byte[] data=new byte[32768];int count=fill(in,data);
                                reply(n,java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data,0,count)).toString(),null);
                            } break;
                        case "page":{
                            int from=a.getInt(0);JSONArray page=new JSONArray();
                            for(int i=from;i<files.size()&&i<from+256;i++)page.put(files.get(i).json(i));
                            reply(n,page,null);break;
                        }
                        case "capacity":{File disk=Environment.getExternalStorageDirectory();
                            reply(n,new JSONObject().put("label","Pamięć telefonu").put("total",disk.getTotalSpace()).put("free",disk.getUsableSpace()),null);break;}
                        case "versionReview": if(!allowed())throw new IOException("Brak dostępu.");reply(n,versionVault.review(files,a.getInt(0),a.getInt(1)),null);break;
                        case "versionDelete": if(!allowed())throw new IOException("Brak dostępu.");reply(n,versionVault.deleteReviewed(files,a.getInt(0),a.getInt(1),a.getString(2)),null);break;
                        case "versionMove": if(!allowed())throw new IOException("Brak dostępu.");reply(n,versionVault.move(files,a.getInt(0),a.getInt(1),a.getString(2)),null);break;
                        case "versionVault": if(!allowed())throw new IOException("Brak dostępu. Rozpocznij skanowanie pamięci.");reply(n,versionVault.list(),null);break;
                        case "versionRestore": if(!allowed())throw new IOException("Brak dostępu.");reply(n,versionVault.restore(a.getString(0)),null);break;
                        case "trashList": reply(n,trashList(),null);break;
                        case "trashDelete": if(!allowed())throw new IOException("Brak dostępu.");reply(n,trashDelete(a.getString(0)),null);break;
                        case "vault": reply(n,new JSONArray(),null);break;
                        default:reply(n,null,"Brak potwierdzonej możliwości przywrócenia.");
                    }
                }catch(Exception ex){if(op.startsWith("version"))android.util.Log.e("MyleanVault",op,ex);reply(n,null,ex.getMessage()==null?"Operacja nieudana.":ex.getMessage());}});
            }catch(JSONException ignored){}
        }
    }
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
    private JSONObject trashList() throws JSONException {
        Map<String,JSONObject> rows=new LinkedHashMap<>();
        trashSnapshot.clear();boolean queried=false;
        if(Build.VERSION.SDK_INT>=30&&allowed()){
            String volume=android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY;
            Bundle query=new Bundle();
            query.putInt(android.provider.MediaStore.QUERY_ARG_MATCH_TRASHED,android.provider.MediaStore.MATCH_ONLY);
            try(android.database.Cursor c=getContentResolver().query(android.provider.MediaStore.Files.getContentUri(volume),
                new String[]{"_id","_display_name","_size","_data","is_trashed"},query,null)){
                if(c!=null){queried=true;
                    while(c.moveToNext()){
                        String path=c.getString(3);if(path==null||c.getInt(4)!=1)continue;
                        File f=new File(path);try{
                            if(!trashLocation(f,false)||f.length()<=0||f.length()!=c.getLong(2))continue;
                            JSONObject row=new JSONObject().put("id","media:"+c.getLong(0)).put("name",c.getString(1)).put("path",path).put("size",f.length()).put("time",f.lastModified()).put("deletable",true);
                            rows.put(path,row);
                        }catch(IOException ignored){}
                    }
                }
            }catch(Exception ex){android.util.Log.w("MyleanTrash","MediaStore trash query failed",ex);}
        }
        for(DeviceScan.Item item:files){
            File f=item.path;String path=f.getAbsolutePath();
            if(item.size<=0||!path.contains("/Android/.Trash/")||f.getName().startsWith("."))continue;
            try{
                if(!trashLocation(f,true)||!item.unchanged()||!f.getParentFile().canWrite())continue;
                rows.putIfAbsent(path,new JSONObject().put("id","file:"+UUID.randomUUID()).put("name",f.getName()).put("path",path).put("size",item.size).put("time",item.time).put("deletable",true));
            }catch(IOException ignored){}
        }
        for(JSONObject row:rows.values())trashSnapshot.put(row.getString("id"),row);
        return new JSONObject().put("rows",new JSONArray(rows.values())).put("scope",queried?
            "Kosz pamięci głównej: dostępne pliki MediaStore i Android/.Trash. Prywatne kosze aplikacji mogą być niedostępne.":
            "Dostępny katalog Android/.Trash. Inne kosze mogą być niedostępne.");
    }
    private long trashDelete(String id)throws Exception{
        JSONObject row=trashSnapshot.remove(id);
        if(row==null)throw new IOException("Wpis kosza nie należy do aktualnego skanu.");
        File f=new File(row.getString("path"));long size=row.getLong("size");boolean vendor=id.startsWith("file:");
        if(!trashLocation(f,vendor)||f.length()!=size||f.lastModified()!=row.getLong("time"))
            throw new IOException("Plik kosza zmienił się albo został przywrócony.");
        if(vendor){
            java.nio.file.Files.delete(f.toPath());return size;
        }
        if(!id.startsWith("media:")||Build.VERSION.SDK_INT<30)throw new IOException("Nieznany wpis kosza.");
        long mediaId=Long.parseLong(id.substring(6));
        Uri uri=ContentUris.withAppendedId(android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),mediaId);
        // Keep the trashed predicate on the DELETE itself, not just a previous query.
        int count=getContentResolver().delete(uri,"is_trashed=? AND _data=? AND _size=?",new String[]{"1",f.getAbsolutePath(),Long.toString(size)});
        if(count!=1||f.exists())throw new IOException("Android nie potwierdził usunięcia pliku z kosza.");
        return size;
    }
    private File file(JSONArray args,int index)throws Exception {return files.get(args.getInt(index)).path;}
    private boolean allowed(){
        return Build.VERSION.SDK_INT>=30 ? Environment.isExternalStorageManager()
            : checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;
    }
    private void requestScan(int n){
        if(pending!=-1){reply(n,null,"Skan już trwa.");return;}
        pending=n;
        if(allowed()){startScan();return;}
        try {
            if(Build.VERSION.SDK_INT>=30){
                try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())),91);}
                catch(ActivityNotFoundException ex){startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),91);}
            }else requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},91);
        }catch(Exception ex){pending=-1;reply(n,null,"Nie można otworzyć ustawień dostępu do pamięci.");}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==91)afterPermission();if(req==92&&viewing!=-1){reply(viewing,result==RESULT_OK,null);viewing=-1;}}
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] r){super.onRequestPermissionsResult(req,p,r);if(req==91)afterPermission();}
    private void afterPermission(){
        if(pending==-1)return;
        if(allowed())startScan();else{int n=pending;pending=-1;reply(n,null,"Pełny skan wymaga dostępu do plików w pamięci urządzenia.");}
    }
    private void startScan(){
        final int n=pending;
        worker.execute(()->{
            try{
                List<File> roots=new ArrayList<>();
                if(Build.VERSION.SDK_INT>=30){
                    for(StorageVolume v:getSystemService(StorageManager.class).getStorageVolumes()){
                        File root=v.getDirectory();
                        if(root!=null&&(Environment.MEDIA_MOUNTED.equals(v.getState())||Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState())))roots.add(root);
                    }
                }else{
                    for(File dir:getExternalFilesDirs(null)){
                        if(dir==null)continue;
                        File root=dir;for(int i=0;i<4&&root!=null;i++)root=root.getParentFile();
                        if(root!=null)roots.add(root);
                    }
                }
                if(roots.isEmpty())throw new IOException("Brak dostępnej pamięci.");
                DeviceScan scan=new DeviceScan(getPackageManager(),(event)->runOnUiThread(()->{
                    if(!isDestroyed())web.evaluateJavascript("window.scanProgress("+event.toString()+")",null);
                }));
                JSONObject result=scan.run(roots);versionVault.reset();trashSnapshot.clear();files=scan.items;reply(n,result,null);
            }catch(Exception ex){reply(n,null,"Skan przerwany: "+ex.getMessage());}
            finally{runOnUiThread(()->pending=-1);}
        });
    }
    static int fill(InputStream in,byte[] b)throws IOException {int total=0;while(total<b.length){int n=in.read(b,total,b.length-total);if(n<0)break;total+=n;}return total;}
    InputStream open(File file)throws IOException {return new FileInputStream(file);}
    boolean equal(File a,File b)throws IOException {
        try(InputStream x=open(a);InputStream y=open(b)){byte[] bx=new byte[65536],by=new byte[65536];
            while(true){int n=fill(x,bx),m=fill(y,by);if(n!=m)return false;for(int i=0;i<n;i++)if(bx[i]!=by[i])return false;if(n==0)return true;}
        }
    }
    void reply(int n,Object value,String error){
        try {String payload=new JSONObject().put("n",n).put("value",value==null?JSONObject.NULL:value).put("error",error==null?JSONObject.NULL:error).toString();
            runOnUiThread(()->web.evaluateJavascript("window.receive(JSON.parse("+JSONObject.quote(payload)+"))",null));
        }catch(Exception ignored){}
    }
    @Override public void onBackPressed(){web.evaluateJavascript("window.goBack ? window.goBack() : false",result->{if(!"true".equals(result))super.onBackPressed();});}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(web!=null)web.evaluateJavascript("window.nativeThemeChanged && window.nativeThemeChanged("+darkSystem()+")",null);}
    @Override protected void onDestroy(){if(wipe!=null)wipe.cancel();cleanupStop.set(true);worker.shutdownNow();super.onDestroy();}
}