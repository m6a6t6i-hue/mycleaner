package dev.kanik.myleaner;

import android.os.Environment;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import org.json.*;
import java.io.*;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

// Incomplete downloads are candidates for manual review, never automatic garbage.
final class TemporaryEngine {
    static final long AGE=30L*24*60*60*1000;
    static boolean partialName(File f){
        String n=f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".crdownload")||n.endsWith(".part")||n.endsWith(".download");
    }
    static boolean eligible(File f,long now)throws Exception{
        if(!partialName(f)||f.getName().startsWith("."))return false;
        VersionVault.validateLocation(f);
        File root=Environment.getExternalStorageDirectory().getCanonicalFile();
        if(!new File(root,"Download").equals(f.getParentFile()))return false;
        StructStat s=Os.lstat(f.getPath());
        long time=f.lastModified();
        return OsConstants.S_ISREG(s.st_mode)&&s.st_nlink==1&&s.st_size>0&&time>0&&time<=now-AGE&&f.canRead()&&f.getParentFile().canWrite();
    }
    static final class Snapshot {
        final long dev,ino,size,time,ctime;
        final String hash;
        Snapshot(StructStat s,long time,String hash){dev=s.st_dev;ino=s.st_ino;size=s.st_size;ctime=s.st_ctime;this.time=time;this.hash=hash;}
        boolean matches(File f,StructStat s){return OsConstants.S_ISREG(s.st_mode)&&s.st_nlink==1&&dev==s.st_dev&&ino==s.st_ino&&size==s.st_size&&ctime==s.st_ctime&&time==f.lastModified();}
    }
    static Snapshot inspect(File f)throws Exception{
        if(!eligible(f,System.currentTimeMillis()))return null;
        StructStat s=Os.lstat(f.getPath());long time=f.lastModified();
        // Keep scan overhead bounded and don't hash huge unfinished downloads.
        if(s.st_size>256L*1024*1024)return null;
        Snapshot snap=new Snapshot(s,time,VersionVault.digest(f));
        return snap.matches(f,Os.lstat(f.getPath()))?snap:null;
    }
    static long remove(DeviceScan.Item item,AtomicBoolean stop)throws Exception{
        File f=item.path;Snapshot s=item.temporary;
        if(s==null||!eligible(f,System.currentTimeMillis())||!item.unchanged()||!s.matches(f,Os.lstat(f.getPath())))throw new IOException("Nieaktualny plik tymczasowy.");
        if(!s.hash.equals(VersionVault.digest(f)))throw new IOException("Zawartość zmieniła się od skanowania.");
        if(stop.get())throw new InterruptedIOException("Zatrzymano.");
        if(!eligible(f,System.currentTimeMillis())||!s.matches(f,Os.lstat(f.getPath())))throw new IOException("Plik zmienił się przed usunięciem.");
        Files.delete(f.toPath());return s.size;
    }
}
