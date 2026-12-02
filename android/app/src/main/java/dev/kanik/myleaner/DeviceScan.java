package dev.kanik.myleaner;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Base64;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

final class DeviceScan {
    interface Listener {void report(JSONObject event);}
    static final class Item {
        final File path;
        final long size,time;
        int group=-1;
        String digest;
        JSONObject apk;
        final boolean versionEligible,cleanupEligible;
        final StructStat identity;
        TemporaryEngine.Snapshot temporary;
        Item(File file){
            path=file;size=file.length();time=file.lastModified();
            StructStat s=null;try{s=Os.lstat(file.getPath());}catch(Exception ignored){}
            identity=s;
            boolean safe=false;try{VersionVault.validateLocation(file);safe=regular(s)&&s.st_size==size&&!TemporaryEngine.partialName(file);}catch(Exception ignored){}
            cleanupEligible=safe;
            versionEligible=safe&&VersionVault.eligible(file);
        }
        static boolean regular(StructStat s){return s!=null&&OsConstants.S_ISREG(s.st_mode)&&s.st_nlink==1;}
        boolean unchanged(){try{StructStat s=Os.lstat(path.getPath());return regular(identity)&&regular(s)&&identity.st_dev==s.st_dev&&identity.st_ino==s.st_ino&&identity.st_ctime==s.st_ctime&&identity.st_mtime==s.st_mtime&&s.st_size==size&&path.lastModified()==time;}catch(Exception e){return false;}}
        VersionSafety.Release release(){
            if(!versionEligible)return null;
            if(VersionVault.ext(path).equals("apk")){
                if(apk==null)return null;
                String id=apk.optString("id"),code=apk.optString("code"),abis=apk.optString("abis"),signer=apk.optString("signer");
                if(id.isEmpty()||!code.matches("[0-9]+")||signer.isEmpty())return null;
                return new VersionSafety.Release(path.getParent()+"|apk|"+id+"|"+abis+"|"+signer,code);
            }
            return VersionSafety.parse(path.getParent(),path.getName());
        }
        JSONObject json(int i)throws JSONException{
            VersionSafety.Release release=release();
            return new JSONObject().put("cleanupEligible",cleanupEligible).put("versionKey",release==null?JSONObject.NULL:release.key).put("versionNumber",release==null?JSONObject.NULL:release.number).put("id",Integer.toString(i)).put("path",path.getAbsolutePath())
                .put("apk",apk).put("temporaryEligible",temporary!=null).put("versionEligible",versionEligible).put("hash",digest).put("size",size).put("time",time).put("group",group);
        }
    }
    final List<Item> items=new ArrayList<>();
    final Listener listener;
    final byte[] left=new byte[131072],right=new byte[left.length];
    long last=-1000,start,done,budget,consumed;
    int folders,skipped,checked,count;
    String phase="Wyszukiwanie plików";
    private final PackageManager packages;
    DeviceScan(PackageManager packages,Listener listener){this.packages=packages;this.listener=listener;}
    private JSONObject apkInfo(File file) throws JSONException {
        try {
            PackageInfo info=packages.getPackageArchiveInfo(file.getPath(),Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);
            if(info==null||info.packageName==null)return null;
            long code=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
            Set<String> abis=new TreeSet<>();
            try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(file)){
                Enumeration<? extends java.util.zip.ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()){
                    String name=entries.nextElement().getName();
                    if(name.startsWith("lib/")&&name.endsWith(".so")){
                        int end=name.indexOf('/',4);
                        if(end>4)abis.add(name.substring(4,end));
                    }
                }
            }
            Set<String> signers=new TreeSet<>();
            android.content.pm.Signature[] signatures=Build.VERSION.SDK_INT>=28?(info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
            if(signatures!=null)for(android.content.pm.Signature s:signatures)try{signers.add(Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(s.toByteArray()),Base64.NO_WRAP));}catch(java.security.NoSuchAlgorithmException ignored){}
            return new JSONObject().put("signer",String.join(",",signers)).put("id",info.packageName).put("code",Long.toString(code))
                .put("name",info.versionName).put("abis",String.join("+",abis));
        } catch(IOException|RuntimeException ignored){return null;}
    }
    void progress(File f,boolean force)throws IOException,JSONException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        long now=SystemClock.elapsedRealtime();
        if(!force&&now-last<250)return;
        last=now;
        double rate=start==0?0:consumed*1000.0/Math.max(1,now-start);
        long eta=rate>0&&now-start>=600?(long)Math.ceil(Math.max(0,budget-done)/rate):-1;
        listener.report(new JSONObject().put("phase",phase).put("path",f==null?"":f.getAbsolutePath())
            .put("files",items.size()).put("folders",folders).put("checked",checked).put("count",count)
            .put("done",done).put("budget",budget).put("eta",eta));
    }
    void readBytes(int n,File f)throws Exception {consumed+=n;done+=n;progress(f,false);}
    JSONObject run(List<File> roots)throws Exception {
        ArrayDeque<File> dirs=new ArrayDeque<>();Set<String> seen=new HashSet<>();
        for(File root:roots)if(seen.add(root.getCanonicalPath()))dirs.add(root);
        Map<Long,List<Item>> sizes=new HashMap<>();progress(null,true);
        while(!dirs.isEmpty()){
            File dir=dirs.removeLast();folders++;progress(dir,false);File[] children=dir.listFiles();
            if(children==null){skipped++;continue;}
            for(File f:children){
                progress(dir,false);
                if(Files.isSymbolicLink(f.toPath())){skipped++;continue;}
                if(f.isDirectory()){
                    String name=f.getName();File parent=f.getParentFile();
                    if(name.equals(".git")||name.equals(".myleaner-quarantine")||(parent.getName().equals("Android")&&(name.equals("data")||name.equals("obb")))){skipped++;continue;}
                    if(seen.add(f.getCanonicalPath()))dirs.add(f);
                }else if(f.isFile()&&f.canRead()){
                    Item i=new Item(f);
                    if(TemporaryEngine.partialName(f))try{i.temporary=TemporaryEngine.inspect(f);}catch(Exception ignored){}
                    if(f.getName().toLowerCase(Locale.ROOT).endsWith(".apk"))i.apk=apkInfo(f);
                    items.add(i);if(i.size>0&&!f.getName().startsWith(".")&&!TemporaryEngine.partialName(f))sizes.computeIfAbsent(i.size,k->new ArrayList<>()).add(i);
                }else skipped++;
            }
        }
        Map<String,List<Item>> hashes=new HashMap<>();MessageDigest md=MessageDigest.getInstance("SHA-256");
        long maximumVerify=0;
        for(List<Item> list:sizes.values())if(list.size()>1){long size=list.get(0).size;budget+=size*list.size();maximumVerify+=2L*size*(list.size()-1);count+=list.size();}
        budget+=maximumVerify;start=SystemClock.elapsedRealtime();phase="Odczytywanie plików";progress(null,true);
        for(List<Item> list:sizes.values()){
            if(list.size()<2)continue;
            for(Item item:list){
                long before=done;md.reset();
                try(InputStream in=new FileInputStream(item.path)){
                    int n;while((n=in.read(left))!=-1){md.update(left,0,n);readBytes(n,item.path);if(done-before>item.size)throw new IOException();}
                    if(done-before!=item.size||!item.unchanged())throw new IOException();
                    String hash=Base64.encodeToString(md.digest(),Base64.NO_WRAP);item.digest=hash;
                    hashes.computeIfAbsent(hash,k->new ArrayList<>()).add(item);
                }catch(InterruptedIOException ex){throw ex;}catch(IOException ex){skipped++;}
                checked++;done=before+item.size;progress(item.path,false);
            }
        }
        sizes.clear();budget=done;count=checked=0;
        for(List<Item> g:hashes.values()){budget+=2L*g.get(0).size*(g.size()-1);count+=g.size()-1;}
        phase="Porównywanie kopii";progress(null,true);int group=0;
        for(List<Item> g:hashes.values()){
            Item a=g.get(0);
            for(int i=1;i<g.size();i++){
                Item b=g.get(i);long before=done;
                try{if(equal(a,b))a.group=b.group=group;}
                catch(InterruptedIOException ex){throw ex;}catch(IOException ex){skipped++;}
                done=before+2L*b.size;checked++;progress(b.path,false);
            }group++;
        }
        return new JSONObject().put("root","Pamięć urządzenia").put("count",items.size()).put("skipped",skipped);
    }
    boolean equal(Item a,Item b)throws Exception{
        if(!a.unchanged()||!b.unchanged())return false;
        long read=0;try(InputStream x=new FileInputStream(a.path);InputStream y=new FileInputStream(b.path)){
            while(true){int n=Main.fill(x,left),m=Main.fill(y,right);readBytes(n+m,b.path);
                if(n!=m)return false;for(int i=0;i<n;i++)if(left[i]!=right[i])return false;if(n==0)break;read+=n;if(read>a.size)return false;}
        }
        return read==a.size&&a.unchanged()&&b.unchanged();
    }
}