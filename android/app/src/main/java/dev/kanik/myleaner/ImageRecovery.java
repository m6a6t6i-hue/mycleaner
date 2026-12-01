package dev.kanik.myleaner;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class ImageRecovery {
    interface Listener {void report(JSONObject p);}
    private final Context context;
    private Uri source;
    private long size;
    private final Map<String,RawCarver.Hit> hits=new LinkedHashMap<>();
    ImageRecovery(Context c){context=c.getApplicationContext();}
    void reset(){source=null;hits.clear();}
    static String volume(Uri u,boolean tree)throws IOException{
        if(!"com.android.externalstorage.documents".equals(u.getAuthority()))throw new IOException("Wybierz lokalny nośnik w systemowym selektorze.");
        String id=tree?DocumentsContract.getTreeDocumentId(u):DocumentsContract.getDocumentId(u);
        int p=id.indexOf(':');if(p<=0)throw new IOException("Nie można rozpoznać nośnika.");
        return id.substring(0,p).toLowerCase(Locale.ROOT);
    }
    JSONObject scan(Uri uri,AtomicBoolean stop,Listener progress)throws Exception{
        reset();
        // Source is opened read-only, with no writes or temporary image copies.
        try(ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(uri,"r")){
            if(fd==null)throw new IOException("Nie można otworzyć obrazu.");
            try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
                FileChannel c=in.getChannel();size=c.size();if(size<=0)throw new IOException("Obraz nie obsługuje odczytu losowego.");
                RawCarver.Result result=RawCarver.scan(c,stop,(done,total,found)->{
                    try{progress.report(new JSONObject().put("phase","Analiza obrazu RAW").put("done",done).put("total",total).put("found",found));}catch(JSONException ignored){}
                });
                source=uri;JSONArray rows=new JSONArray();long bytes=0;
                for(RawCarver.Hit h:result.hits){String id=UUID.randomUUID().toString();hits.put(id,h);bytes+=h.size;rows.put(new JSONObject().put("id",id).put("name","offset_"+Long.toHexString(h.offset)+"."+h.format).put("offset",h.offset).put("size",h.size).put("format",h.format));}
                return new JSONObject().put("rows",rows).put("bytes",bytes).put("limited",result.limited).put("partial",result.limited).put("cancelled",stop.get());
            }
        }
    }
    JSONObject copy(Uri tree,JSONArray ids,AtomicBoolean stop,Listener listener)throws Exception{
        if(source==null||hits.isEmpty())throw new IOException("Najpierw przeskanuj obraz.");
        if(volume(source,false).equals(volume(tree,true)))throw new IOException("Wybierz inny nośnik niż obraz źródłowy.");
        Set<String> selected=new LinkedHashSet<>();
        if(ids.length()<1||ids.length()>RawCarver.MAX_RESULTS)throw new IOException("Nieprawidłowy wybór.");
        for(int i=0;i<ids.length();i++){String id=ids.getString(i);if(!hits.containsKey(id)||!selected.add(id))throw new IOException("Nieznany wynik.");}
        ContentResolver cr=context.getContentResolver();Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        int complete=0,done=0;long bytes=0;JSONArray failed=new JSONArray();
        try(ParcelFileDescriptor fd=cr.openFileDescriptor(source,"r")){
            if(fd==null)throw new IOException("Brak obrazu źródłowego.");
            try(FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
                RawCarver.Reader r=new RawCarver.Reader(in.getChannel(),stop);if(r.size!=size)throw new IOException("Rozmiar obrazu zmienił się.");
                for(String id:selected){
                    if(stop.get())break;RawCarver.Hit h=hits.get(id);Uri output=null;
                    String name="Mylean_"+id+"_"+Long.toHexString(h.offset)+"."+h.format;
                    try{
                        if(!h.hash.equals(r.hash(h.offset,h.size)))throw new IOException("Zawartość obrazu zmieniła się.");
                        output=DocumentsContract.createDocument(cr,parent,h.format.equals("jpg")?"image/jpeg":h.format.equals("png")?"image/png":"audio/wav",name);
                        if(output==null)throw new IOException("Nie można utworzyć pliku.");
                        try(OutputStream out=cr.openOutputStream(output,"w")){
                            if(out==null)throw new IOException("Brak dostępu do pliku docelowego.");
                            byte[] b=new byte[131072];long at=h.offset,left=h.size;
                            while(left>0){int n=r.read(at,b,0,(int)Math.min(left,b.length));if(n<=0)throw new EOFException();out.write(b,0,n);left-=n;at+=n;}
                            out.flush();
                        }
                        MessageDigest md=MessageDigest.getInstance("SHA-256");long read=0;
                        try(InputStream verify=cr.openInputStream(output)){if(verify==null)throw new IOException("Nie można zweryfikować kopii.");byte[] b=new byte[131072];int n;while((n=verify.read(b))!=-1){if(stop.get())throw new InterruptedIOException();if(n==0)continue;md.update(b,0,n);read+=n;if(read>h.size)throw new IOException("Nieprawidłowy rozmiar.");}}
                        StringBuilder hex=new StringBuilder();for(byte v:md.digest())hex.append(String.format(Locale.ROOT,"%02x",v&255));
                        if(read!=h.size||!h.hash.equals(hex.toString()))throw new IOException("Niepełna kopia.");
                        complete++;bytes+=h.size;
                    }catch(Exception ex){if(output!=null)try{DocumentsContract.deleteDocument(cr,output);}catch(Exception ignored){}failed.put(new JSONObject().put("path",name).put("error",ex.getMessage()==null?"Przerwano odczyt":ex.getMessage()));}
                    listener.report(new JSONObject().put("phase","Zapisywanie plików z obrazu").put("done",++done).put("total",selected.size()).put("bytes",bytes));
                }
            }
        }
        return new JSONObject().put("complete",complete).put("total",selected.size()).put("bytes",bytes).put("folder",DocumentsContract.getTreeDocumentId(tree)).put("failed",failed).put("partial",failed.length()>0).put("cancelled",stop.get());
    }
}
