package dev.kanik.myleaner;
import android.content.Context;
import android.os.*;
import android.os.storage.*;
import org.json.*;
import java.io.File;
import java.util.*;

final class DiskHealth {
    static JSONObject read(Context c)throws JSONException{
        JSONArray rows=new JSONArray();String error=null;
        try{
            StorageManager manager=c.getSystemService(StorageManager.class);
            if(manager==null)throw new IllegalStateException("Menedżer pamięci niedostępny.");
            for(StorageVolume volume:manager.getStorageVolumes()){
                JSONObject row=new JSONObject().put("name",volume.getDescription(c))
                    .put("state",volume.getState()).put("removable",volume.isRemovable())
                    .put("emulated",volume.isEmulated()).put("primary",volume.isPrimary());
                File directory=Build.VERSION.SDK_INT>=30?volume.getDirectory():volume.isPrimary()?Environment.getExternalStorageDirectory():null;
                String state=volume.getState();
                if(directory!=null&&(Environment.MEDIA_MOUNTED.equals(state)||Environment.MEDIA_MOUNTED_READ_ONLY.equals(state))){
                    try{StatFs fs=new StatFs(directory.getAbsolutePath());long total=fs.getTotalBytes(),free=fs.getAvailableBytes();if(total>0&&free>=0&&free<=total)row.put("total",total).put("free",free);}
                    catch(Exception ignored){}
                }
                rows.put(row);
            }
        }catch(Exception ex){error=ex.getMessage()==null?"Nie można odczytać woluminów.":ex.getMessage();}
        return new JSONObject().put("source","Android StorageManager").put("physical",new JSONArray()).put("volumes",rows).put("error",error==null?JSONObject.NULL:error).put("at",System.currentTimeMillis());
    }
}
