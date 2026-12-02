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
    private boolean darkSystem(){return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
    private final ExecutorService worker=Executors.newSingleThreadExecutor();

    private static final String RISK_REVISION="data-loss-v1";
    private boolean riskAccepted(){return RISK_REVISION.equals(getPreferences(0).getString("acceptedRisk",""));}
    private int pending=-1, viewing=-1;
    private String pendingKind="scan";
    private JSONArray pendingScanArgs=new JSONArray();
    private int imageRequest=-1;
    private int screenshotRequest=-1;
    private final Screenshots screenshots=new Screenshots(this);
    private JSONArray imageSelection;
    public void onCreate(Bundle state){
        super.onCreate(state); OperationService.initialize(this);wipe=OperationService.wipe;web=new WebView(this);setContentView(web);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowContentAccess(false);web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowFileAccessFromFileURLs(false);web.getSettings().setAllowUniversalAccessFromFileURLs(false);
        web.getSettings().setBlockNetworkLoads(true);web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        WebView.setWebContentsDebuggingEnabled(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                String url=r.getUrl().toString();
                if(r.isForMainFrame()&&"file:///android_asset/index.html".equals(url))return null;
                if(url.startsWith("data:image/"))return null;
                return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
        });
        web.addJavascriptInterface(new Bridge(),"MyleanerAndroid");
        web.loadUrl("file:///android_asset/index.html");
        if(riskAccepted())requestNotifications();
    }
    private void requestNotifications(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(0).getBoolean("askedNotifications",false)){getPreferences(0).edit().putBoolean("askedNotifications",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},93);}
    }
    class Bridge {
        @JavascriptInterface public void send(String raw){
            try{
                JSONObject req=new JSONObject(raw);int n=req.getInt("n");String op=req.getString("op");JSONArray a=req.getJSONArray("args");
                if("languageGet".equals(op)){reply(n,LocaleText.language(Main.this),null);return;}
                if("languageSet".equals(op)){String lang=a.getString(0);if(!LocaleText.set(Main.this,lang)){reply(n,null,"Nieprawidłowy język.");return;}reply(n,true,null);return;}
                if("riskGet".equals(op)){reply(n,riskAccepted()&&RISK_REVISION.equals(a.optString(0)),null);return;}
                if("riskAccept".equals(op)){if(!RISK_REVISION.equals(a.optString(0))){reply(n,null,"Nieprawidłowa wersja ostrzeżenia.");return;}if(!getPreferences(0).edit().putString("acceptedRisk",RISK_REVISION).commit()){reply(n,null,"Nie można zapisać akceptacji. Spróbuj ponownie.");return;}reply(n,true,null);runOnUiThread(()->requestNotifications());return;}
                if(!riskAccepted()&&!Arrays.asList("themeGet","themeSet","operationCancel","cleanupCancel","wipeCancel").contains(op)){reply(n,null,"Najpierw zaakceptuj ostrzeżenie o ryzyku utraty danych.");return;}
                if("operationSnapshot".equals(op)){reply(n,OperationService.snapshot(),null);return;}
                if("operationAck".equals(op)){OperationService.ack(Main.this,a.getString(0));reply(n,true,null);return;}
                if("operationCancel".equals(op)||"cleanupCancel".equals(op)||"wipeCancel".equals(op)){OperationService.cancel();reply(n,true,null);return;}
                if("screenshotsTrash".equals(op)){runOnUiThread(()->trashScreenshots(n,a));return;}
                if("openDownloadPage".equals(op)){runOnUiThread(()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://myappz.kanik.dev/myleaner/")));reply(n,true,null);}catch(Exception ex){reply(n,null,ex.getMessage());}});return;}
                if("scan".equals(op)||"recoveryScan".equals(op)){runOnUiThread(()->requestScan(n,op,a));return;}
                if("recoveryImageScan".equals(op)||"recoveryImageCopy".equals(op)){runOnUiThread(()->pickImage(n,op,a));return;}
                if("benchmarkStart".equals(op)){runOnUiThread(()->startOperation(n,"benchmark",a));return;}
                if("recoveryCopy".equals(op)){runOnUiThread(()->startOperation(n,op,a));return;}
                if("cleanupStart".equals(op)||"wipeStart".equals(op)){runOnUiThread(()->startOperation(n,op.equals("cleanupStart")?"cleanup":"wipe",a));return;}
                if(OperationService.busy()&&!Arrays.asList("themeGet","themeSet","historyGet","capacity").contains(op)){reply(n,null,"Trwa operacja w tle.");return;}
                worker.execute(()->{boolean leased=false;try{
                    if(Arrays.asList("versionRestore","versionVault","trashList","screenshotsList","screenshotImage","scanRulesSet","page","equal","zip","document","preview","view","recoveryPreview","recoveryThumb").contains(op)){OperationService.beginLocal();leased=true;}
                    switch(op){
                        case "themeGet": reply(n,new JSONObject().put("mode",getPreferences(0).getString("theme","system")).put("dark",darkSystem()),null);break;
                        case "themeSet": {String mode=a.getString(0);if(!Arrays.asList("system","light","dark").contains(mode))throw new IOException("Nieznany motyw.");getPreferences(0).edit().putString("theme",mode).apply();reply(n,true,null);break;}
                        case "historyGet": reply(n,getPreferences(0).getString("operationHistory","[]"),null);break;
                        case "scanCacheStatus":reply(n,new JSONObject().put("available",new ScanCache(getCacheDir(),false).available()),null);break;
                        case "scanRulesGet":reply(n,getPreferences(0).getString("scanRules","[]"),null);break;
                        case "scanRuleBrowse":reply(n,ScanRules.browse(Main.this,a.optString(0),a.optString(1)),null);break;
                        case "scanRulesSet":{String json=a.getString(0);new ScanRules(json);if(!getPreferences(0).edit().putString("scanRules",json).commit())throw new IOException("Nie zapisano wykluczeń.");OperationService.clearScan();reply(n,true,null);break;}
                        case "historySet": {String value=a.getString(0);if(value.length()>32768||new JSONArray(value).length()>50)throw new IOException("Nieprawidłowa historia.");if(!getPreferences(0).edit().putString("operationHistory",value).commit())throw new IOException("Nie zapisano historii.");reply(n,true,null);break;}
                        case "diskHealth": reply(n,DiskHealth.read(Main.this),null);break;
                        case "wipeCapacity": reply(n,wipe.capacity(),null);break;

                        case "recoveryThumb":reply(n,OperationService.recovery.thumbnail(a.getString(0)),null);break;
                        case "recoveryPreview":
                        case "view": { File selected=op.equals("recoveryPreview")?OperationService.recovery.preview(a.getString(0)):file(a,0);runOnUiThread(()->{if(viewing!=-1){reply(n,false,null);return;}viewing=n;startActivityForResult(new Intent(Main.this,PreviewActivity.class).putExtra("path",selected.getPath()),92);});break; }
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
                            OperationService.requireScan(a.optString(1,null));int from=a.getInt(0);if(from<0||from>=OperationService.files.size()||from%256!=0)throw new IOException("Nieaktualne wyniki skanowania. Wykonaj nowy skan.");JSONArray page=new JSONArray();
                            for(int i=from;i<OperationService.files.size()&&i<from+256;i++)page.put(OperationService.files.get(i).json(i));
                            reply(n,page,null);break;
                        }
                        case "systemMetrics":reply(n,SystemMetrics.read(Main.this),null);break;
                        case "checkUpdate":reply(n,SystemMetrics.checkUpdate(),null);break;
                        case "screenshotsList":if(!allowed())throw new IOException("Brak dostępu.");reply(n,screenshots.list(Long.parseLong(a.getString(0))),null);break;
                        case "screenshotImage":if(!allowed())throw new IOException("Brak dostępu.");reply(n,screenshots.image(a.getString(0),"preview".equals(a.optString(1))),null);break;
                        case "capacity":{File disk=Environment.getExternalStorageDirectory();
                            reply(n,new JSONObject().put("label","Pamięć telefonu").put("total",disk.getTotalSpace()).put("free",disk.getUsableSpace()),null);break;}



                        case "versionVault": if(!allowed())throw new IOException("Brak dostępu. Rozpocznij skanowanie pamięci.");reply(n,OperationService.vault.list(),null);break;
                        case "versionRestore": if(!allowed())throw new IOException("Brak dostępu.");reply(n,OperationService.vault.restore(a.getString(0)),null);break;
                        case "trashList": reply(n,OperationService.trash.trashList(),null);break;

                        case "vault": reply(n,new JSONArray(),null);break;
                        default:reply(n,null,"Brak potwierdzonej możliwości przywrócenia.");
                    }
                }catch(Exception ex){if(op.startsWith("version"))android.util.Log.e("MyleanVault",op,ex);reply(n,null,ex.getMessage()==null?"Operacja nieudana.":ex.getMessage());}finally{if(leased)OperationService.endLocal();}});
            }catch(JSONException ignored){}
        }
    }
    private File file(JSONArray args,int index)throws Exception {return OperationService.files.get(args.getInt(index)).path;}
    private boolean allowed(){return OperationService.allowed(this);}
    private void requestScan(int n,String kind,JSONArray args){
        if(pending!=-1||screenshotRequest!=-1||imageRequest!=-1){reply(n,null,"Skan już trwa.");return;}
        pending=n;pendingKind=kind;pendingScanArgs=args;
        if(allowed()){startScan();return;}
        try {
            if(Build.VERSION.SDK_INT>=30){
                try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())),91);}
                catch(ActivityNotFoundException ex){startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),91);}
            }else requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},91);
        }catch(Exception ex){pending=-1;reply(n,null,"Nie można otworzyć ustawień dostępu do pamięci.");}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==96){int n=screenshotRequest;if(n!=-1){worker.execute(()->{boolean leased=false;try{OperationService.beginLocal();leased=true;reply(n,screenshots.finish(result==RESULT_OK),null);}catch(Exception ex){OperationService.clearScan();reply(n,null,ex.getMessage());}finally{if(leased)OperationService.endLocal();runOnUiThread(()->screenshotRequest=-1);}});}return;}if(req==94||req==95){finishImagePick(req,result,data);return;}if(req==91)afterPermission();if(req==92&&viewing!=-1){reply(viewing,result==RESULT_OK,null);viewing=-1;}}
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] r){super.onRequestPermissionsResult(req,p,r);if(req==91)afterPermission();}
    private void afterPermission(){
        if(pending==-1)return;
        if(allowed())startScan();else{int n=pending;pending=-1;reply(n,null,"Pełny skan wymaga dostępu do plików w pamięci urządzenia.");}
    }
    private void pickImage(int n,String kind,JSONArray args){
        if(imageRequest!=-1||screenshotRequest!=-1||pending!=-1||OperationService.busy()){reply(n,null,"Inna operacja już trwa.");return;}
        imageRequest=n;imageSelection=args;
        try{Intent intent=new Intent(kind.equals("recoveryImageScan")?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT_TREE);
            if(kind.equals("recoveryImageScan")){intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            else intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(intent,kind.equals("recoveryImageScan")?94:95);
        }catch(Exception ex){imageRequest=-1;reply(n,null,ex.getMessage());}
    }
    private void finishImagePick(int req,int result,Intent data){
        int n=imageRequest;imageRequest=-1;if(n<0)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){reply(n,null,null);return;}
        try{Uri uri=data.getData();JSONArray args=new JSONArray().put(uri.toString());
            if(req==95)args.put(imageSelection.getJSONArray(0));
            startOperation(n,req==94?"recoveryImageScan":"recoveryImageCopy",args);
        }catch(Exception ex){reply(n,null,ex.getMessage());}
        finally{imageSelection=null;}
    }
    private void startScan(){
        int n=pending;pending=-1;JSONArray args=pendingScanArgs;pendingScanArgs=new JSONArray();startOperation(n,pendingKind,args);
    }
    private void trashScreenshots(int n,JSONArray args){
        if(screenshotRequest!=-1||imageRequest!=-1||pending!=-1||OperationService.busy()||!allowed()){reply(n,null,"Inna operacja już trwa.");return;}
        screenshotRequest=n;worker.execute(()->{boolean leased=false;try{OperationService.beginLocal();leased=true;PendingIntent request=screenshots.prepare(Long.parseLong(args.getString(0)),new JSONArray(args.getString(1)));runOnUiThread(()->{try{startIntentSenderForResult(request.getIntentSender(),96,null,0,0,0);}catch(Exception ex){screenshotRequest=-1;reply(n,null,ex.getMessage());}});}catch(Exception ex){runOnUiThread(()->screenshotRequest=-1);reply(n,null,ex.getMessage());}finally{if(leased)OperationService.endLocal();}});
    }
    private void startOperation(int n,String kind,JSONArray args){
        if(screenshotRequest!=-1){reply(n,null,"Inna operacja już trwa.");return;}
        try{reply(n,OperationService.start(this,kind,args),null);}
        catch(Exception ex){reply(n,null,ex.getMessage()==null?"Nie można rozpocząć operacji.":ex.getMessage());}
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
            runOnUiThread(()->{if(!isDestroyed()&&web!=null)web.evaluateJavascript("window.receive(JSON.parse("+JSONObject.quote(payload)+"))",null);});
        }catch(Exception ignored){}
    }
    @Override public void onBackPressed(){web.evaluateJavascript("window.goBack ? window.goBack() : false",result->{if(!"true".equals(result))super.onBackPressed();});}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);if(web!=null)web.evaluateJavascript("window.nativeThemeChanged && window.nativeThemeChanged("+darkSystem()+")",null);}
    @Override protected void onDestroy(){worker.shutdownNow();if(web!=null){web.destroy();web=null;}super.onDestroy();}
}