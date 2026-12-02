package dev.kanik.myleaner;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;

// Read-only contiguous carving. Never claims that a valid structure was deleted.
final class RawCarver {
    static final long MAX_FILE=256L*1024*1024;
    static final int MAX_RESULTS=2000, MAX_ATTEMPTS=20000;
    static final byte[] PNG={(byte)137,80,78,71,13,10,26,10};
    static final class Hit {
        final long offset,size;final String format,hash;
        Hit(long o,long s,String f,String h){offset=o;size=s;format=f;hash=h;}
    }
    interface Progress {void update(long done,long total,int found);}
    static final class Result {
        final List<Hit> hits=new ArrayList<>();boolean limited;
    }
    static final class Reader {
        final FileChannel c;final long size;final AtomicBoolean stop;
        final byte[] cache=new byte[65536];long base=-1;int length;
        Reader(FileChannel c,AtomicBoolean stop)throws IOException{this.c=c;this.size=c.size();this.stop=stop;if(size<=0)throw new IOException("Empty or non-seekable image.");}
        void check()throws InterruptedIOException{if(stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");}
        int read(long p,byte[] out,int off,int n)throws IOException{
            check();if(p<0||p>=size)return -1;
            ByteBuffer b=ByteBuffer.wrap(out,off,(int)Math.min(n,size-p));int total=0;
            while(b.hasRemaining()){int k=c.read(b,p+total);if(k<=0)break;total+=k;}
            return total==0?-1:total;
        }
        int u(long p)throws IOException{
            if(p<0||p>=size)throw new EOFException();
            if(base<0||p<base||p>=base+length){base=p;length=read(p,cache,0,cache.length);if(length<=0)throw new EOFException();}
            return cache[(int)(p-base)]&255;
        }
        long be(long p)throws IOException{return ((long)u(p)<<24)|((long)u(p+1)<<16)|((long)u(p+2)<<8)|u(p+3);}
        long le(long p)throws IOException{return u(p)|((long)u(p+1)<<8)|((long)u(p+2)<<16)|((long)u(p+3)<<24);}
        boolean ascii(long p,String s)throws IOException{if(p<0||p>size-s.length())return false;for(int i=0;i<s.length();i++)if(u(p+i)!=s.charAt(i))return false;return true;}
        String hash(long p,long n)throws Exception{
            MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] b=new byte[131072];long left=n;
            while(left>0){int k=read(p,b,0,(int)Math.min(left,b.length));if(k<=0)throw new EOFException();md.update(b,0,k);left-=k;p+=k;}
            StringBuilder s=new StringBuilder();for(byte v:md.digest())s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();
        }
    }
    static long png(Reader r,long o)throws IOException{
        if(o>r.size-8)return 0;for(int i=0;i<8;i++)if(r.u(o+i)!=(PNG[i]&255))return 0;
        long p=o+8,end=Math.min(r.size,o+MAX_FILE);boolean header=false,data=false;int chunks=0;
        byte[] b=new byte[65536];
        while(p<=end-12&&++chunks<=100000){
            r.check();long len=r.be(p);if(len>end-p-12)return 0;
            boolean ihdr=r.ascii(p+4,"IHDR"),idat=r.ascii(p+4,"IDAT"),iend=r.ascii(p+4,"IEND");
            if(!header){if(!ihdr||len!=13||r.be(p+8)==0||r.be(p+12)==0||r.be(p+8)>100000||r.be(p+12)>100000)return 0;header=true;}else if(ihdr)return 0;
            CRC32 crc=new CRC32();long at=p+4,left=len+4;
            while(left>0){int n=r.read(at,b,0,(int)Math.min(left,b.length));if(n<=0)return 0;crc.update(b,0,n);left-=n;at+=n;}
            if(crc.getValue()!=r.be(p+8+len))return 0;
            if(idat)data=true;p+=len+12;
            if(iend)return len==0&&data?p-o:0;
        }return 0;
    }
    static long jpeg(Reader r,long o)throws IOException{
        long p=o+2,end=Math.min(r.size,o+MAX_FILE);boolean frame=false,scan=false,entropy=false;int segments=0;
        if(r.u(o)!=255||r.u(o+1)!=216)return 0;
        while(p<end&&++segments<=100000){
            r.check();
            if(entropy){while(p<end&&r.u(p)!=255){p++;if((p&65535)==0)r.check();}if(p>=end)return 0;}
            else if(r.u(p)!=255)return 0;
            while(p<end&&r.u(p)==255)p++;
            if(p>=end)return 0;int m=r.u(p++);
            if(entropy&&(m==0||(m>=208&&m<=215)))continue;
            entropy=false;
            if(m==217)return frame&&scan?p-o:0;
            if(m==216||m==0||m==1||(m>=208&&m<=215)||p>end-2)return 0;
            int len=(r.u(p)<<8)|r.u(p+1);if(len<2||len>end-p)return 0;
            if(m>=192&&m<=207&&m!=196&&m!=200&&m!=204){
                if(len<8||((r.u(p+3)<<8)|r.u(p+4))==0||((r.u(p+5)<<8)|r.u(p+6))==0)return 0;
                frame=true;
            }
            if(m==218){if(!frame||len<6)return 0;scan=true;entropy=true;}
            p+=len;
        }return 0;
    }
    static long wav(Reader r,long o)throws IOException{
        if(!r.ascii(o,"RIFF")||!r.ascii(o+8,"WAVE"))return 0;
        long n=r.le(o+4)+8;if(n<44||n>MAX_FILE||n>r.size-o)return 0;
        long p=o+12,end=o+n;boolean fmt=false,data=false;int chunks=0;
        while(p<=end-8&&++chunks<=100000){
            r.check();long len=r.le(p+4);if(len>end-p-8)return 0;
            if(r.ascii(p,"fmt ")){if(len<16||len>65536)return 0;int channels=r.u(p+10)|(r.u(p+11)<<8);long rate=r.le(p+12);if(channels<1||channels>64||rate<1||rate>768000)return 0;fmt=true;}
            if(r.ascii(p,"data")&&len>0)data=true;
            p+=8+len+(len&1);
        }return p==end&&fmt&&data?n:0;
    }
    static Result scan(FileChannel channel,AtomicBoolean stop,Progress progress)throws Exception{
        Reader r=new Reader(channel,stop);Result result=new Result();byte[] b=new byte[1024*1024+11];long pos=0;int attempts=0;
        try{
            while(pos<r.size&&!stop.get()){
                int n=r.read(pos,b,0,b.length);if(n<=0)throw new EOFException("Unexpected end of image.");
                int count=(int)Math.min(Math.min(1024*1024,r.size-pos),n);
                for(int i=0;i<count&&!stop.get();i++){
                    String type=null;
                    if(i+7<n&&b[i]==(byte)137&&b[i+1]==80&&b[i+2]==78&&b[i+3]==71&&b[i+4]==13&&b[i+5]==10&&b[i+6]==26&&b[i+7]==10)type="png";
                    else if(i+2<n&&b[i]==(byte)255&&b[i+1]==(byte)216&&b[i+2]==(byte)255)type="jpg";
                    else if(i+11<n&&b[i]==82&&b[i+1]==73&&b[i+2]==70&&b[i+3]==70&&b[i+8]==87&&b[i+9]==65&&b[i+10]==86&&b[i+11]==69)type="wav";
                    if(type==null)continue;
                    if(++attempts>MAX_ATTEMPTS){result.limited=true;return result;}
                    long at=pos+i,len=0;
                    try{len=type.equals("png")?png(r,at):type.equals("jpg")?jpeg(r,at):wav(r,at);}catch(EOFException ignored){}
                    if(len>0){
                        result.hits.add(new Hit(at,len,type,r.hash(at,len)));
                        if(result.hits.size()>=MAX_RESULTS){result.limited=true;return result;}
                        // Preserve other signatures in the image, but skip this validated contiguous record.
                        long next=at+len;if(next>=pos+count){pos=next-count;break;}i=(int)(next-pos)-1;
                    }
                }
                pos+=count;progress.update(Math.min(pos,r.size),r.size,result.hits.size());
            }
        }catch(InterruptedIOException ex){if(!stop.get())throw ex;}
        return result;
    }
}
