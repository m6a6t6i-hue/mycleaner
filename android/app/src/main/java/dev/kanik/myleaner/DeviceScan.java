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
        String digest,sampleHash;
        JSONObject cached;
        JSONObject apk;
        final boolean versionEligible,cleanupEligible;
        final StructStat identity;
        TemporaryEngine.Snapshot temporary;
        Item(File file,StructStat s,boolean safeDirectory,boolean writableDirectory){
            path=file;size=s.st_size;time=file.lastModified();identity=s;
            cleanupEligible=safeDirectory&&regular(s)&&!CleanupEngine.protectedPart(file.getName())&&!TemporaryEngine.partialName(file);
            versionEligible=cleanupEligible&&writableDirectory&&VersionVault.FORMATS.contains(VersionVault.ext(file));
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
        String familyKey(){
            if(!versionEligible)return null;
            if(VersionVault.ext(path).equals("apk")){VersionSafety.Release r=release();return r==null?null:r.key;}
            return VersionFamily.key(path);
        }
        JSONObject json(int i)throws JSONException{
            VersionSafety.Release release=release();
            return new JSONObject().put("cleanupEligible",cleanupEligible).put("versionKey",release==null?JSONObject.NULL:release.key).put("versionNumber",release==null?JSONObject.NULL:release.number).put("familyKey",familyKey()==null?JSONObject.NULL:familyKey()).put("id",Integer.toString(i)).put("path",path.getAbsolutePath())
                .put("apk",apk).put("temporaryEligible",temporary!=null).put("versionEligible",versionEligible).put("hash",digest).put("sampleHash",sampleHash).put("size",size).put("time",time).put("group",group);
        }
    }
    final List<Item> items=new ArrayList<>();
    final Listener listener;
    final byte[] left=new byte[131072],right=new byte[left.length];
    long last=-1000,start,done,budget,consumed,sampledBytes,hashedBytes,comparedBytes;
    int folders,skipped,checked,count;
    String phase="Wyszukiwanie plików";
    private final PackageManager packages;
    private final ScanCache cache;
    private final ScanRules rules;
    long verifiedCopyBytes;int verifiedCopies,excluded,protectedCount;
    int reusedSamples,reusedHashes;
    DeviceScan(PackageManager packages,Listener listener,ScanCache cache,ScanRules rules){this.packages=packages;this.listener=listener;this.cache=cache;this.rules=rules;}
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
            .put("done",done).put("budget",budget).put("eta",eta).put("verifiedCopyBytes",verifiedCopyBytes).put("verifiedCopies",verifiedCopies).put("reusedHashes",reusedHashes).put("excluded",excluded).put("protectedCount",protectedCount));
    }
    void readBytes(int n,File f)throws Exception {consumed+=n;done+=n;progress(f,false);}
    JSONObject run(List<File> roots)throws Exception {
        long scanStart=SystemClock.elapsedRealtime();ArrayDeque<File> dirs=new ArrayDeque<>();Set<String> seen=new HashSet<>();
        for(File root:roots)if(seen.add(root.getCanonicalPath()))dirs.add(root);
        Map<Long,List<Item>> sizes=new HashMap<>();progress(null,true);
        while(!dirs.isEmpty()){
            File dir=dirs.removeLast();if(rules.contains(dir)){excluded++;continue;}folders++;progress(dir,false);File[] children=dir.listFiles();
            if(children==null){skipped++;continue;}
            boolean directoryChecked=false,safeDirectory=false,writableDirectory=false;
            for(File f:children){
                progress(dir,false);
                if(rules.contains(f)){excluded++;continue;}
                StructStat stat;
                try{stat=Os.lstat(f.getPath());}catch(Exception ex){skipped++;continue;}
                if(OsConstants.S_ISLNK(stat.st_mode)){protectedCount++;continue;}
                if(OsConstants.S_ISDIR(stat.st_mode)){
                    String name=f.getName();File parent=f.getParentFile();
                    if(name.equals(".git")||name.equals(".myleaner-quarantine")||(parent.getName().equals("Android")&&(name.equals("data")||name.equals("obb")))){protectedCount++;continue;}
                    if(seen.add(f.getCanonicalPath()))dirs.add(f);
                }else if(OsConstants.S_ISREG(stat.st_mode)&&f.canRead()){
                    if(!directoryChecked){directoryChecked=true;try{VersionVault.validateScanDirectory(dir);safeDirectory=true;writableDirectory=dir.canWrite();}catch(Exception ignored){}}
                    Item i=new Item(f,stat,safeDirectory,writableDirectory);i.cached=cache.match(i);
                    if(TemporaryEngine.partialName(f))try{i.temporary=TemporaryEngine.inspect(f);}catch(Exception ignored){}
                    if(f.getName().toLowerCase(Locale.ROOT).endsWith(".apk"))i.apk=apkInfo(f);
                    items.add(i);if(i.size>0&&!f.getName().startsWith(".")&&!TemporaryEngine.partialName(f))sizes.computeIfAbsent(i.size,k->new ArrayList<>()).add(i);
                }else skipped++;
            }
        }
        long metadataMs=SystemClock.elapsedRealtime()-scanStart;
        List<List<Item>> candidates=new ArrayList<>();
        for(List<Item> list:sizes.values())if(list.size()>1){
            long size=list.get(0).size;
            if(ScanFingerprint.useSample(size)){budget+=ScanFingerprint.BYTES*list.size();count+=list.size();}
            else candidates.add(list);
        }
        start=SystemClock.elapsedRealtime();phase="Wstępne porównanie";progress(null,true);
        byte[] sampleBuffer=new byte[ScanFingerprint.BLOCK];
        for(List<Item> list:sizes.values()){
            if(list.size()<2||!ScanFingerprint.useSample(list.get(0).size))continue;
            Map<String,List<Item>> samples=new HashMap<>();
            for(Item item:list){
                progress(item.path,false);long before=done;
                try{
                    if(!item.unchanged())throw new IOException();
                    String sample=ScanCache.value(item.cached,"sample");
                    if(sample==null){sample=ScanFingerprint.read(item.path,item.size,sampleBuffer);sampledBytes+=ScanFingerprint.BYTES;readBytes(ScanFingerprint.BYTES,item.path);}else{reusedSamples++;}
                    if(!item.unchanged())throw new IOException();
                    item.sampleHash=sample;samples.computeIfAbsent(sample,k->new ArrayList<>()).add(item);
                }catch(InterruptedIOException ex){throw ex;}catch(IOException ex){skipped++;}
                checked++;done=before+ScanFingerprint.BYTES;progress(item.path,false);
            }
            for(List<Item> matches:samples.values())if(matches.size()>1)candidates.add(matches);
        }
        long sampleMs=SystemClock.elapsedRealtime()-scanStart-metadataMs;
        sizes.clear();budget=done;count=checked=0;
        Map<String,List<Item>> hashes=new HashMap<>();MessageDigest md=MessageDigest.getInstance("SHA-256");
        for(List<Item> list:candidates){budget+=list.get(0).size*list.size();count+=list.size();}
        phase="Odczytywanie plików";progress(null,true);
        long hashStart=SystemClock.elapsedRealtime();
        for(List<Item> list:candidates){
            if(list.size()<2)continue;
            for(Item item:list){
                long before=done;md.reset();
                try{
                    String hash=ScanCache.value(item.cached,"digest");
                    if(!item.unchanged())throw new IOException();
                    if(hash==null){
                        try(InputStream in=new FileInputStream(item.path)){
                            int n;while((n=in.read(left))!=-1){md.update(left,0,n);hashedBytes+=n;readBytes(n,item.path);if(done-before>item.size)throw new IOException();}
                        }
                        if(done-before!=item.size)throw new IOException();
                        hash=Base64.encodeToString(md.digest(),Base64.NO_WRAP);
                    }else reusedHashes++;
                    if(!item.unchanged())throw new IOException();
                    item.digest=hash;
                    hashes.computeIfAbsent(hash,k->new ArrayList<>()).add(item);
                }catch(InterruptedIOException ex){throw ex;}catch(IOException ex){skipped++;}
                checked++;done=before+item.size;progress(item.path,false);
            }
        }
        long hashMs=SystemClock.elapsedRealtime()-hashStart;candidates.clear();budget=done;count=checked=0;
        for(List<Item> g:hashes.values()){budget+=2L*g.get(0).size*(g.size()-1);count+=g.size()-1;}
        phase="Porównywanie kopii";progress(null,true);int group=0;long compareStart=SystemClock.elapsedRealtime();
        for(List<Item> g:hashes.values()){
            Item a=g.get(0);
            for(int i=1;i<g.size();i++){
                Item b=g.get(i);long before=done;
                try{if(equal(a,b)){a.group=b.group=group;verifiedCopies++;verifiedCopyBytes+=b.size;}}
                catch(InterruptedIOException ex){throw ex;}catch(IOException ex){skipped++;}
                done=before+2L*b.size;checked++;progress(b.path,false);
            }group++;
        }
        cache.save(items);for(Item item:items)item.cached=null;
        JSONObject timings=new JSONObject().put("reusedSamples",reusedSamples).put("reusedHashes",reusedHashes).put("metadataMs",metadataMs).put("sampleMs",sampleMs).put("hashMs",hashMs).put("compareMs",SystemClock.elapsedRealtime()-compareStart).put("sampledBytes",sampledBytes).put("hashedBytes",hashedBytes).put("comparedBytes",comparedBytes).put("totalMs",SystemClock.elapsedRealtime()-scanStart);
        android.util.Log.i("MyleanScan",timings.toString());
        return new JSONObject().put("root","Pamięć urządzenia").put("count",items.size()).put("skipped",skipped).put("excluded",excluded).put("protectedCount",protectedCount).put("timings",timings);
    }
    boolean equal(Item a,Item b)throws Exception{
        if(!a.unchanged()||!b.unchanged())return false;
        long read=0;try(InputStream x=new FileInputStream(a.path);InputStream y=new FileInputStream(b.path)){
            while(true){int n=Main.fill(x,left),m=Main.fill(y,right);comparedBytes+=n+m;readBytes(n+m,b.path);
                if(n!=m)return false;for(int i=0;i<n;i++)if(left[i]!=right[i])return false;if(n==0)break;read+=n;if(read>a.size)return false;}
        }
        return read==a.size&&a.unchanged()&&b.unchanged();
    }
}