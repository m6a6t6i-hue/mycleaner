package dev.kanik.myleaner;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.os.storage.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class OperationService extends Service {
    private static final String CHANNEL="mylean_operations", ACTION_STOP="dev.kanik.myleaner.STOP";
    private static final int NOTICE=41;
    static volatile List<DeviceScan.Item> files=Collections.emptyList();
    private static volatile String scanId;
    static void requireScan(String id)throws IOException{if(id==null||!id.equals(scanId))throw new IOException("Nieaktualne wyniki skanowania. Wykonaj nowy skan.");}
    static void clearScan(){scanId=null;files=Collections.emptyList();vault.reset();trash.reset();}
    // Called with the local operation lease. Invalidate the previous native IDs before exposing new ones.
    static synchronized JSONObject updateAfterScreenshots(Set<String> affected,Set<String> confirmed)throws Exception{
        String previous=scanId;JSONArray removed=new JSONArray();
        if(previous==null)return new JSONObject().put("scanId",JSONObject.NULL);
        List<DeviceScan.Item> next=new ArrayList<>(files.size());
        for(int i=0;i<files.size();i++){DeviceScan.Item f=files.get(i);String path=f.path.getAbsolutePath();
            if(confirmed.contains(path)||(affected.contains(path)&&!f.unchanged()))removed.put(Integer.toString(i));else next.add(f);
        }
        String id=UUID.randomUUID().toString();JSONObject patch=new JSONObject().put("previousScanId",previous).put("scanId",id).put("removed",removed).put("count",next.size());
        files=Collections.unmodifiableList(next);scanId=id;vault.reset();trash.reset();
        return patch;
    }
    static VersionVault vault;
    static WipeEngine wipe;
    static TrashEngine trash;
    static RecoveryEngine recovery;
    static ImageRecovery imageRecovery;
    private static volatile Job job;
    private static boolean localLease;
    static synchronized void beginLocal()throws IOException{if(busy()||localLease)throw new IOException("Inna operacja już trwa.");localLease=true;}
    static synchronized void endLocal(){localLease=false;}
    private volatile Thread runner;
    private PowerManager.WakeLock wake;
    private long lastNotice;
    private static final class Job {
        final String id=UUID.randomUUID().toString(),kind;
        final JSONArray args;
        final AtomicBoolean stop=new AtomicBoolean();
        volatile boolean done,started;
        volatile JSONObject progress,result;
        volatile String error;
        volatile Thread thread;
        Job(String kind,JSONArray args){this.kind=kind;this.args=args;}
    }
    static synchronized void initialize(Context c){
        if(wipe==null){vault=new VersionVault(c.getFilesDir());wipe=new WipeEngine(c.getFilesDir());wipe.cleanStale();trash=new TrashEngine(c);recovery=new RecoveryEngine(c);imageRecovery=new ImageRecovery(c);}
    }
    static boolean allowed(Context c){return Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager():c.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
    static boolean busy(){Job j=job;return j!=null&&!j.done;}
    static synchronized String start(Context c,String kind,JSONArray args)throws Exception{
        initialize(c);
        if(busy()||localLease)throw new IOException("Inna operacja już trwa.");
        if(!Arrays.asList("scan","cleanup","wipe","recoveryScan","recoveryCopy","recoveryImageScan","recoveryImageCopy","benchmark").contains(kind))throw new IOException("Nieznana operacja.");
        if(!kind.equals("wipe")&&!kind.equals("benchmark")&&!kind.startsWith("recoveryImage")&&!allowed(c))throw new IOException("Brak dostępu do plików.");
        if(kind.equals("cleanup"))requireScan(args.optString(4,null));
        Job previous=job,j=new Job(kind,args);job=j;
        try{c.startForegroundService(new Intent(c,OperationService.class));}
        catch(RuntimeException ex){job=previous;throw ex;}
        return j.id;
    }
    static JSONObject snapshot()throws JSONException{
        Job j=job;if(j==null)return new JSONObject();
        return new JSONObject().put("id",j.id).put("kind",j.kind).put("done",j.done).put("cancelled",j.stop.get())
          .put("progress",j.progress==null?JSONObject.NULL:j.progress).put("result",j.result==null?JSONObject.NULL:j.result)
          .put("error",j.error==null?JSONObject.NULL:j.error);
    }
    static synchronized void ack(Context c,String id){Job j=job;if(j!=null&&j.done&&j.id.equals(id)){job=null;c.getSystemService(NotificationManager.class).cancel(NOTICE);}}
    static void cancel(){Job j=job;if(j==null||j.done)return;j.stop.set(true);if(j.kind.equals("wipe"))wipe.cancel();if(j.kind.equals("scan")&&j.thread!=null)j.thread.interrupt();}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){super.onCreate();initialize(this);NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel(CHANNEL,LocaleText.t(this,"Operacje Mylean"),NotificationManager.IMPORTANCE_LOW));}
    private String title(Job j){return j.kind.equals("benchmark")?"Test prędkości pamięci":j.kind.equals("scan")?"Skanowanie pamięci":j.kind.equals("cleanup")?"Sprzątanie pamięci":j.kind.equals("recoveryImageScan")?"Analiza obrazu nośnika":j.kind.equals("recoveryImageCopy")?"Odzyskiwanie z obrazu":j.kind.equals("recoveryScan")?"Wyszukiwanie danych do odzyskania":j.kind.equals("recoveryCopy")?"Odzyskiwanie plików":"Nadpisywanie wolnego miejsca";}
    private Notification notification(Job j,boolean finished){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,OperationService.class).setAction(ACTION_STOP).setData(android.net.Uri.parse("mylean://operation/"+j.id)),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle(LocaleText.t(this,title(j)))
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(!finished).setAutoCancel(finished);
        JSONObject p=j.progress;
        if(finished){boolean partial=j.result!=null&&j.result.optBoolean("partial");String line=j.stop.get()?"Zatrzymano":j.error!=null?"Operacja nieukończona":partial?"Zakończono częściowo":"Zakończono";line=LocaleText.t(this,line);if(j.result!=null&&j.kind.equals("cleanup"))line+=" · "+android.text.format.Formatter.formatFileSize(this,j.result.optLong("bytes"))+LocaleText.t(this," usunięto");b.setContentText(line+LocaleText.t(this," · Dotknij, aby zobaczyć wynik"));}
        else {String phase=p==null?"Przygotowanie…":p.optString("phase","Przetwarzanie…");long total=p==null?0:p.optLong("total",p.optLong("budget",0)),done=p==null?0:p.optLong("done",p.optLong("written",0));
            int percent=total>0?(int)Math.min(100,Math.max(0,100.0*done/total)):0;
            if(j.kind.equals("wipe")&&percent==100&&p.optInt("completed")<p.optInt("passes"))percent=99;
            b.setContentText(LocaleText.t(this,j.stop.get()?"Zatrzymywanie…":phase)+(total>0?" · "+percent+"%":"")).setProgress(100,percent,total<=0);
            b.addAction(new Notification.Action.Builder(null,LocaleText.t(this,"Zatrzymaj"),stop).build());}
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_STOP.equals(intent.getAction())){Job active=job;if(active!=null&&intent.getData()!=null&&active.id.equals(intent.getData().getLastPathSegment()))cancel();if(!busy())stopSelf();return START_NOT_STICKY;}
        Job j=job;if(j==null||j.done){stopSelf();return START_NOT_STICKY;}
        if(j.started)return START_NOT_STICKY;
        j.started=true;lastNotice=0;
        try{startForeground(NOTICE,notification(j,false));
            PowerManager pm=getSystemService(PowerManager.class);wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Mylean:Operation");wake.setReferenceCounted(false);wake.acquire();
        }catch(Exception ex){j.error="Nie można uruchomić pracy w tle: "+ex.getMessage();j.done=true;stopSelf();return START_NOT_STICKY;}
        runner=new Thread(()->execute(j),"mylean-operation");j.thread=runner;runner.start();return START_NOT_STICKY;
    }
    private void publish(Job j,JSONObject p){j.progress=p;long now=SystemClock.elapsedRealtime();if(now-lastNotice>=750){lastNotice=now;try{getSystemService(NotificationManager.class).notify(NOTICE,notification(j,false));}catch(Exception ignored){}}}
    private void execute(Job j){
        try{
            if(j.kind.equals("benchmark")){j.result=BenchmarkEngine.run(this,j.args.getInt(0),j.stop,p->publish(j,p));history("benchmark",j.result.optLong("written"),1,j.stop.get()?"cancelled":j.result.optBoolean("partial")?"partial":"ok");}
            else if(j.kind.equals("scan")){try{j.result=scan(j);}catch(Exception ex){history("scan",0,0,j.stop.get()?"cancelled":"error");throw ex;}}
            else if(j.kind.equals("cleanup")){try{recovery.reset();imageRecovery.reset();j.result=cleanup(j);JSONObject r=j.result;int processed=r.optInt("copies")+r.optInt("versions")+r.optInt("moved")+r.optInt("trash")+r.optInt("temporary");history("cleanup",r.optLong("bytes"),processed,j.stop.get()?"cancelled":r.optBoolean("partial")||r.optInt("skipped")>0?"partial":"ok");}catch(Exception ex){history("cleanup",0,0,j.stop.get()?"cancelled":"partial");throw ex;}finally{clearScan();}}
            else if(j.kind.equals("recoveryImageScan"))j.result=imageRecovery.scan(android.net.Uri.parse(j.args.getString(0)),j.stop,p->publish(j,p));
            else if(j.kind.equals("recoveryImageCopy")){j.result=imageRecovery.copy(android.net.Uri.parse(j.args.getString(0)),j.args.getJSONArray(1),j.stop,p->publish(j,p));history("recovery",j.result.optLong("bytes"),j.result.optInt("complete"),j.stop.get()?"cancelled":j.result.optBoolean("partial")?"partial":"ok");}
            else if(j.kind.equals("recoveryScan"))j.result=j.args.optString(0).equals("deep")?recovery.deep(j.stop,p->publish(j,p)):recovery.scan(j.stop,p->publish(j,p));
            else if(j.kind.equals("recoveryCopy")){j.result=recovery.copy(j.args.getJSONArray(0),j.stop,p->publish(j,p));history("recovery",j.result.optLong("bytes"),j.result.optInt("complete"),j.stop.get()?"cancelled":j.result.optBoolean("partial")?"partial":"ok");}
            else {recovery.reset();imageRecovery.reset();long bytes=Long.parseLong(j.args.getString(0));String[] patterns=j.args.getString(1).split(",");boolean verify=Boolean.parseBoolean(j.args.getString(2));wipe.cancelled.set(j.stop.get());
                j.result=wipe.run(bytes,patterns,verify,p->publish(j,p));
                if(j.result.optBoolean("cancelled"))j.stop.set(true);
                boolean partial=!j.result.isNull("error")||!j.result.optBoolean("cleaned")||j.result.optInt("completed")!=patterns.length||(verify&&j.result.optInt("verified")!=patterns.length);j.result.put("partial",partial).put("passes",patterns.length).put("verify",verify);
                history("wipe",j.result.optLong("written"),j.result.optInt("completed"),j.stop.get()?"cancelled":partial?"partial":"ok");
            }
        }catch(Exception ex){j.error=ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage();android.util.Log.e("MyleanOperations",j.kind,ex);}
        finally{
            j.thread=null;
            new Handler(Looper.getMainLooper()).post(()->{
                j.done=true;
                try{stopForeground(STOP_FOREGROUND_REMOVE);getSystemService(NotificationManager.class).notify(NOTICE,notification(j,true));}catch(Exception ignored){}
                if(wake!=null&&wake.isHeld())wake.release();
                stopSelf();
            });
        }
    }
    private JSONObject scan(Job j)throws Exception{
        clearScan();
        List<File> roots=new ArrayList<>();JSONArray volumes=new JSONArray();File primary=Environment.getExternalStorageDirectory().getCanonicalFile();
        if(Build.VERSION.SDK_INT>=30){for(StorageVolume v:getSystemService(StorageManager.class).getStorageVolumes()){File root=v.getDirectory();if(root!=null&&(Environment.MEDIA_MOUNTED.equals(v.getState())||Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState()))){roots.add(root);volumes.put(new JSONObject().put("path",root.getAbsolutePath()).put("primary",v.isPrimary()));}}}
        else{for(File dir:getExternalFilesDirs(null)){if(dir==null)continue;File root=dir;for(int i=0;i<4&&root!=null;i++)root=root.getParentFile();if(root!=null){roots.add(root);volumes.put(new JSONObject().put("path",root.getAbsolutePath()).put("primary",root.getCanonicalFile().equals(primary)));}}}
        if(roots.isEmpty())throw new IOException("Brak dostępnej pamięci.");
        boolean full="full".equals(j.args.optString(0));
        ScanCache cache=new ScanCache(getCacheDir(),full);full=full||!cache.available();
        DeviceScan scan=new DeviceScan(getPackageManager(),p->publish(j,p),cache,ScanRules.load(this));
        JSONObject result=scan.run(roots);if(j.stop.get())throw new InterruptedIOException("Skan zatrzymany.");
        files=Collections.unmodifiableList(scan.items);scanId=j.id;result.put("scanId",scanId).put("scanMode",full?"full":"incremental").put("volumes",volumes);long bytes=0;for(DeviceScan.Item f:files)bytes+=f.size;
        history("scan",bytes,files.size(),"ok",result.optInt("skipped"),result.optInt("excluded"),result.optInt("protectedCount"));return result;
    }
    private void history(String kind,long bytes,int count,String status){history(kind,bytes,count,status,0,0,0);}
    private void history(String kind,long bytes,int count,String status,int skipped,int excluded,int protectedCount){
        try{SharedPreferences prefs=getSharedPreferences("Main",MODE_PRIVATE);JSONArray old=new JSONArray(prefs.getString("operationHistory","[]"));JSONArray next=new JSONArray().put(new JSONObject().put("kind",kind).put("at",System.currentTimeMillis()).put("bytes",bytes).put("count",count).put("status",status).put("skipped",skipped).put("excluded",excluded).put("protectedCount",protectedCount));for(int i=0;i<Math.min(49,old.length());i++)next.put(old.get(i));prefs.edit().putString("operationHistory",next.toString()).commit();}catch(Exception ex){android.util.Log.w("MyleanOperations","History",ex);}
    }
    private void cleanupProgress(Job j,int done,int total,String phase,long bytes)throws JSONException{publish(j,new JSONObject().put("done",done).put("total",total).put("phase",phase).put("bytes",bytes));}
    private JSONObject cleanup(Job j)throws Exception{
        requireScan(j.args.optString(4,null));
        JSONArray copies=j.args.getJSONArray(0),versions=j.args.getJSONArray(1),bin=j.args.getJSONArray(2),temporary=j.args.optJSONArray(3);if(temporary==null)temporary=new JSONArray();
        int total=copies.length()+versions.length()+bin.length()+temporary.length();if(total<1||total>30000||copies.length()>10000)throw new IOException("Nieprawidłowa liczba operacji.");
        if(!allowed(this))throw new IOException("Brak dostępu.");
        Set<Integer> targets=new HashSet<>(),copyTargets=new HashSet<>(),versionKeepers=new HashSet<>();Set<String> trashIds=new HashSet<>();
        for(int i=0;i<copies.length();i++){JSONArray p=copies.getJSONArray(i);int f=p.getInt(0),k=p.getInt(1);if(f<0||k<0||f>=files.size()||k>=files.size()||f==k||!targets.add(f))throw new IOException("Nieprawidłowy plan kopii.");copyTargets.add(f);}
        for(int i=0;i<versions.length();i++){JSONArray p=versions.getJSONArray(i);int f=p.getInt(0),k=p.getInt(1);String mode=p.getString(2);if(f<0||k<0||f>=files.size()||k>=files.size()||f==k||!targets.add(f)||!Arrays.asList("delete","move").contains(mode))throw new IOException("Nieprawidłowy plan wersji.");versionKeepers.add(k);}
        for(int i=0;i<temporary.length();i++){int f=temporary.getInt(i);if(f<0||f>=files.size()||files.get(f).temporary==null||!targets.add(f))throw new IOException("Nieprawidłowy plan plików tymczasowych.");}
        for(int i=0;i<copies.length();i++)if(TemporaryEngine.partialName(files.get(copies.getJSONArray(i).getInt(1)).path))throw new IOException("Niedokończone pobranie nie może być zachowywaną kopią.");
        for(int k:versionKeepers)if(targets.contains(k))throw new IOException("Plan usuwa zachowywaną wersję.");
        for(int i=0;i<copies.length();i++){JSONArray pair=copies.getJSONArray(i);DeviceScan.Item f=files.get(pair.getInt(0)),k=files.get(pair.getInt(1));if(!f.cleanupEligible||!CleanupEngine.keeperAllowed(k)||!f.unchanged()||!k.unchanged())throw new IOException("Chroniony lub zmieniony plik.");}
        for(int i=0;i<versions.length();i++){JSONArray pair=versions.getJSONArray(i);VersionVault.validatePair(files.get(pair.getInt(0)),files.get(pair.getInt(1)));}
        for(int i=0;i<bin.length();i++){String id=bin.getString(i);if(!trashIds.add(id)||!trash.trashSnapshot.containsKey(id))throw new IOException("Nieprawidłowy plan kosza.");}
        File disk=Environment.getExternalStorageDirectory();long before=disk.getUsableSpace(),copyBytes=0,versionBytes=0,trashBytes=0,tempBytes=0;
        int copyCount=0,deleted=0,moved=0,trashCount=0,tempCount=0,done=0,moveTotal=0;
        JSONArray failed=new JSONArray();
        for(int i=0;i<versions.length();i++)if(versions.getJSONArray(i).getString(2).equals("move"))moveTotal++;
        if(copies.length()>0&&!j.stop.get()){
            JSONObject r=CleanupEngine.run(files,copies,j.stop,p->{try{cleanupProgress(j,p.optInt("done"),total,"Kopie · "+p.optInt("done")+" / "+total,p.optLong("bytes"));}catch(JSONException ignored){}});
            copyCount=r.getJSONArray("removed").length();copyBytes=r.optLong("bytes");done=r.optInt("processed");JSONArray f=r.getJSONArray("failed");for(int i=0;i<f.length();i++)failed.put(f.get(i));
        }
        if(copies.length()>0)history("copies",copyBytes,copyCount,j.stop.get()?"cancelled":copyCount<copies.length()?"partial":"ok");
        for(int i=0;i<versions.length()&&!j.stop.get();i++){
            JSONArray p=versions.getJSONArray(i);int f=p.getInt(0),k=p.getInt(1);String mode=p.getString(2);
            try{String token=vault.review(files,f,k);if(j.stop.get())break;if(mode.equals("move")){vault.move(files,f,k,token);moved++;}else{versionBytes+=vault.deleteReviewed(files,f,k,token);deleted++;}}
            catch(Exception ex){failed.put(new JSONObject().put("path",files.get(f).path.getAbsolutePath()).put("error",ex.getMessage()==null?"Błąd wersji":ex.getMessage()));}
            cleanupProgress(j,++done,total,"Wersje · "+done+" / "+total,copyBytes+versionBytes);
        }
        if(versions.length()>moveTotal)history("versions",versionBytes,deleted,j.stop.get()?"cancelled":deleted<versions.length()-moveTotal?"partial":"ok");
        if(moveTotal>0)history("quarantine",0,moved,j.stop.get()?"cancelled":moved<moveTotal?"partial":"ok");
        for(int i=0;i<bin.length()&&!j.stop.get();i++){
            String id=bin.getString(i);JSONObject row=trash.trashSnapshot.get(id);
            try{trashBytes+=trash.trashDelete(id);trashCount++;}catch(Exception ex){failed.put(new JSONObject().put("path",row==null?"Kosz":row.optString("path")).put("error",ex.getMessage()==null?"Błąd kosza":ex.getMessage()));}
            cleanupProgress(j,++done,total,"Kosz · "+done+" / "+total,copyBytes+versionBytes+trashBytes);
        }
        if(bin.length()>0)history("trash",trashBytes,trashCount,j.stop.get()?"cancelled":trashCount<bin.length()?"partial":"ok");
        for(int i=0;i<temporary.length()&&!j.stop.get();i++){
            DeviceScan.Item f=files.get(temporary.getInt(i));
            try{tempBytes+=TemporaryEngine.remove(f,j.stop);tempCount++;}
            catch(InterruptedIOException ex){j.stop.set(true);break;}
            catch(Exception ex){failed.put(new JSONObject().put("path",f.path.getAbsolutePath()).put("error",ex.getMessage()==null?"Błąd usuwania":ex.getMessage()));}
            cleanupProgress(j,++done,total,"Pliki tymczasowe · "+done+" / "+total,copyBytes+versionBytes+trashBytes+tempBytes);
        }
        if(temporary.length()>0)history("temporary",tempBytes,tempCount,j.stop.get()?"cancelled":tempCount<temporary.length()?"partial":"ok");
        return new JSONObject().put("bytes",copyBytes+versionBytes+trashBytes+tempBytes).put("freeBefore",before).put("freeAfter",disk.getUsableSpace()).put("copies",copyCount).put("copyTotal",copies.length()).put("versions",deleted).put("versionTotal",versions.length()-moveTotal).put("moved",moved).put("moveTotal",moveTotal).put("trash",trashCount).put("trashTotal",bin.length()).put("temporary",tempCount).put("temporaryTotal",temporary.length()).put("skipped",total-copyCount-deleted-moved-trashCount-tempCount).put("failed",failed).put("partial",failed.length()>0).put("cancelled",j.stop.get());
    }
    @Override public void onDestroy(){if(wake!=null&&wake.isHeld())wake.release();super.onDestroy();}
}
