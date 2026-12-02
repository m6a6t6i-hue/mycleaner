package dev.kanik.myleaner;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

// Only a negative filter: matching samples always proceed to full SHA-256 and exact comparison.
final class ScanFingerprint {
    static final int BLOCK=16384,BYTES=3*BLOCK;
    static boolean useSample(long size){return size>=512L*1024;}
    static String read(File file,long size,byte[] buffer)throws IOException{
        if(!useSample(size)||buffer.length!=BLOCK)throw new IOException("Invalid fingerprint input");
        final MessageDigest md;
        try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException ex){throw new IOException(ex);}
        try(RandomAccessFile in=new RandomAccessFile(file,"r")){
            if(in.length()!=size)throw new IOException("File changed");
            for(long offset:new long[]{0,(size-BLOCK)/2,size-BLOCK}){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                in.seek(offset);in.readFully(buffer);md.update(buffer);
            }
            if(in.length()!=size)throw new IOException("File changed");
        }
        return java.util.Base64.getEncoder().encodeToString(md.digest());
    }
}
