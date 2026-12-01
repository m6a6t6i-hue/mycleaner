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
                        case "vault": reply(n,new JSONArray(),null);break;
                        default:reply(n,null,"Brak potwierdzonej możliwości przywrócenia.");
                    }
                }catch(Exception ex){if(op.startsWith("version"))android.util.Log.e("MyleanVault",op,ex);reply(n,null,ex.getMessage()==null?"Operacja nieudana.":ex.getMessage());}});
            }catch(JSONException ignored){}
        }
    }
    private JSONObject trashList() throws JSONException {
        Map<String,JSONObject> rows=new LinkedHashMap<>();
        boolean queried=false;
        if(Build.VERSION.SDK_INT>=30) {
            for(String volume:android.provider.MediaStore.getExternalVolumeNames(this)) {
                Bundle query=new Bundle();
                query.putInt(android.provider.MediaStore.QUERY_ARG_MATCH_TRASHED,android.provider.MediaStore.MATCH_ONLY);
                try(android.database.Cursor c=getContentResolver().query(android.provider.MediaStore.Files.getContentUri(volume),
                    new String[]{"_id","_display_name","_size","_data"},query,null)){
                    if(c==null)continue;queried=true;
                    while(c.moveToNext()){
                        long size=c.getLong(2);String path=c.getString(3);
                        if(size<=0||path==null||path.isEmpty())continue;
                        rows.put(path,new JSONObject().put("name",c.getString(1)).put("path",path).put("size",size));
                    }
                }catch(Exception ignored){}
            }
        }
        for(DeviceScan.Item f:files){
            String path=f.path.getAbsolutePath();
            if(f.size>0&&path.contains("/Android/.Trash/")&&!f.path.getName().startsWith(".")&&!f.path.getName().equals("is_legacy_not_exist_file"))
                rows.putIfAbsent(path,new JSONObject().put("name",f.path.getName()).put("path",path).put("size",f.size));
        }
        return new JSONObject().put("rows",new JSONArray(rows.values())).put("scope",queried?
            "Pliki kosza widoczne w MediaStore i dostępnej pamięci. Inne aplikacje mogą mieć własny, niedostępny kosz.":
            "Tylko dostępne pliki z katalogu Android/.Trash; pozostałe kosze mogą być niedostępne.");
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
                JSONObject result=scan.run(roots);versionVault.reset();files=scan.items;reply(n,result,null);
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