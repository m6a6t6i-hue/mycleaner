package dev.kanik.myleaner;

import android.app.*;
import android.content.*;
import android.database.Cursor;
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
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Uri> files=new HashMap<>();
    private int pending=-1;
    public void onCreate(Bundle state){
        super.onCreate(state); web=new WebView(this);setContentView(web);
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
                if("scan".equals(op)){runOnUiThread(()->{if(pending>=0){reply(n,null,"Operacja w toku.");return;}pending=n;startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),91);});return;}
                worker.execute(()->{try{
                    switch(op){
                        case "zip":
                            try(InputStream x=open(files.get(a.getString(0)));InputStream y=open(files.get(a.getString(1)))){reply(n,Archives.diff(getCacheDir(),x,y),null);}break;
                        case "equal": reply(n,equal(files.get(a.getString(0)),files.get(a.getString(1))),null);break;
                        case "document":try(InputStream in=open(files.get(a.getString(0)))){reply(n,Archives.document(getCacheDir(),in),null);}break;
                        case "preview":
                            try(InputStream in=open(files.get(a.getString(0)))) {
                                byte[] data=new byte[32768];int count=fill(in,data);
                                reply(n,java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(data,0,count)).toString(),null);
                            } break;
                        case "vault": reply(n,new JSONArray(),null);break;
                        default:reply(n,null,"Brak potwierdzonej możliwości przywrócenia.");
                    }
                }catch(Exception ex){reply(n,null,"Nie udało się odczytać pliku.");}});
            }catch(JSONException ignored){}
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=91)return;int n=pending;pending=-1;
        if(result!=RESULT_OK||data==null||data.getData()==null){reply(n,null,null);return;}
        Uri uri=data.getData(); if(!"com.android.externalstorage.documents".equals(uri.getAuthority())){reply(n,null,"Wybierz folder w pamięci urządzenia lub na karcie SD.");return;}
        worker.execute(()->{try{reply(n,scan(uri),null);}catch(Exception e){reply(n,null,"Nie można zeskanować folderu.");}});
    }
    static int fill(InputStream in,byte[] b)throws IOException {int total=0;while(total<b.length){int n=in.read(b,total,b.length-total);if(n<0)break;total+=n;}return total;}
    InputStream open(Uri u)throws IOException {InputStream in=getContentResolver().openInputStream(u);if(in==null)throw new IOException();return in;}
    boolean equal(Uri a,Uri b)throws IOException {
        try(InputStream x=open(a);InputStream y=open(b)){byte[] bx=new byte[65536],by=new byte[65536];
            while(true){int n=fill(x,bx),m=fill(y,by);if(n!=m)return false;for(int i=0;i<n;i++)if(bx[i]!=by[i])return false;if(n==0)return true;}
        }
    }
    JSONObject scan(Uri tree)throws Exception {
        files.clear();JSONArray rows=new JSONArray();int skipped=0;String root=DocumentsContract.getTreeDocumentId(tree);
        ArrayDeque<String[]> dirs=new ArrayDeque<>();dirs.push(new String[]{root,""});Set<String> visited=new HashSet<>();
        String[] cols={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_LAST_MODIFIED};
        while(!dirs.isEmpty()){
            String[] dir=dirs.pop();if(!visited.add(dir[0]))continue;
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir[0]);
            try(Cursor c=getContentResolver().query(children,cols,null,null,null)){
                if(c==null){skipped++;continue;}
                while(c.moveToNext())try{
                    String id=c.getString(0),name=c.getString(1),path=dir[1]+name;
                    if(Document.MIME_TYPE_DIR.equals(c.getString(2))){
                        if(name.startsWith(".")||name.equalsIgnoreCase("Android")||name.equalsIgnoreCase("backups")){skipped++;continue;}
                        dirs.push(new String[]{id,path+"/"});continue;
                    }
                    Uri file=DocumentsContract.buildDocumentUriUsingTree(tree,id);MessageDigest md=MessageDigest.getInstance("SHA-256");long size=0;
                    try(InputStream in=open(file)){byte[] buf=new byte[65536];int k;while((k=in.read(buf))!=-1){md.update(buf,0,k);size+=k;}}
                    String key=UUID.randomUUID().toString();files.put(key,file);
                    rows.put(new JSONObject().put("id",key).put("path",path).put("size",size).put("time",c.getLong(3)).put("hash",android.util.Base64.encodeToString(md.digest(),android.util.Base64.NO_WRAP)).put("eligible",false));
                }catch(Exception ex){skipped++;}
            }catch(Exception e){skipped++;}
        }
        return new JSONObject().put("files",rows).put("skipped",skipped).put("root",root);
    }
    void reply(int n,Object value,String error){
        try {String payload=new JSONObject().put("n",n).put("value",value==null?JSONObject.NULL:value).put("error",error==null?JSONObject.NULL:error).toString();
            runOnUiThread(()->web.evaluateJavascript("window.receive(JSON.parse("+JSONObject.quote(payload)+"))",null));
        }catch(Exception ignored){}
    }
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}