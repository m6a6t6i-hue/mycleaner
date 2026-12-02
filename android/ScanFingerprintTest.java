package dev.kanik.myleaner;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public final class ScanFingerprintTest {
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("mylean-sample");
        File a=dir.resolve("a").toFile(),b=dir.resolve("b").toFile();
        try{
            byte[] data=new byte[1024*1024];Arrays.fill(data,(byte)7);
            Files.write(a.toPath(),data);Files.write(b.toPath(),data);
            byte[] buf=new byte[ScanFingerprint.BLOCK];
            String original=ScanFingerprint.read(a,data.length,buf);
            if(!original.equals(ScanFingerprint.read(b,data.length,buf)))throw new AssertionError("equal files");
            for(long pos:new long[]{0,data.length/2,data.length-1}){
                Files.write(b.toPath(),data);
                try(RandomAccessFile f=new RandomAccessFile(b,"rw")){f.seek(pos);f.write(9);}
                if(original.equals(ScanFingerprint.read(b,data.length,buf)))throw new AssertionError("sample mismatch "+pos);
            }
            Files.write(b.toPath(),data);
            try(RandomAccessFile f=new RandomAccessFile(b,"rw")){f.seek(100000);f.write(9);}
            if(!original.equals(ScanFingerprint.read(b,data.length,buf)))throw new AssertionError("unsampled data must proceed to full comparison");
            if(ScanFingerprint.useSample(1000)||!ScanFingerprint.useSample(data.length))throw new AssertionError("threshold");
            try{ScanFingerprint.read(b,data.length+1,buf);throw new AssertionError("changed length");}catch(IOException expected){}
        }finally{Files.deleteIfExists(a.toPath());Files.deleteIfExists(b.toPath());Files.deleteIfExists(dir);}
    }
}
