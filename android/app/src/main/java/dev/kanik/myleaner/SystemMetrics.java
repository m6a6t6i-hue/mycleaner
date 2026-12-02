package dev.kanik.myleaner;
import android.app.ActivityManager;
import android.content.Context;
import android.os.Environment;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
final class SystemMetrics {
    static synchronized JSONObject read(Context c)throws Exception{
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();c.getSystemService(ActivityManager.class).getMemoryInfo(m);
        File disk=Environment.getExternalStorageDirectory();
        return new JSONObject().put("cpu",JSONObject.NULL).put("gpu",JSONObject.NULL).put("ramTotal",m.totalMem).put("ramFree",m.availMem).put("volumes",new JSONArray().put(new JSONObject().put("name","Internal").put("total",disk.getTotalSpace()).put("free",disk.getUsableSpace())));
    }
    static JSONObject checkUpdate()throws Exception{
        HttpsURLConnection cn=(HttpsURLConnection)new URL("https://myappz.kanik.dev/versions.json").openConnection();
        cn.setInstanceFollowRedirects(false);cn.setConnectTimeout(5000);cn.setReadTimeout(5000);cn.setUseCaches(false);
        try{if(cn.getResponseCode()!=200)throw new IOException("Update metadata unavailable");ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=cn.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){if(b.size()+n>131072)throw new IOException("Invalid update metadata");b.write(buf,0,n);}}JSONObject data=new JSONObject(b.toString("UTF-8"));JSONObject row=data.optJSONObject("myleaner-android");return new JSONObject().put("version",row==null?JSONObject.NULL:row.optString("version"));}finally{cn.disconnect();}
    }
}
