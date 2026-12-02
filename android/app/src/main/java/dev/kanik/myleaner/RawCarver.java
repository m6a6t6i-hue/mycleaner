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
    static String mime(String type){
        switch(type){case "jpg":return "image/jpeg";case "png":return "image/png";case "gif":return "image/gif";case "webp":return "image/webp";case "mp4":return "video/mp4";case "mov":return "video/quicktime";case "wav":return "audio/wav";default:return "application/octet-stream";}
    }
    static int le16(Reader r,long p)throws IOException{return r.u(p)|(r.u(p+1)<<8);}
    // GIF data is composed of length-prefixed sub-blocks; the trailer alone is not enough.
    static long gifBlocks(Reader r,long p,long end,boolean required)throws IOException{
        int blocks=0;boolean data=false;
        while(p<end&&++blocks<=1000000){r.check();int len=r.u(p++);if(len==0)return !required||data?p:-1;if(len>end-p)return -1;data=true;p+=len;}
        return -1;
    }
    static long gif(Reader r,long o)throws IOException{
        long end=Math.min(r.size,o+MAX_FILE);if(end-o<14||(!r.ascii(o,"GIF87a")&&!r.ascii(o,"GIF89a")))return 0;
        int width=le16(r,o+6),height=le16(r,o+8),packed=r.u(o+10);if(width==0||height==0)return 0;
        boolean global=(packed&128)!=0;long p=o+13;if(global)p+=3L*(1<<((packed&7)+1));int frames=0,blocks=0;
        while(p<end&&++blocks<=100000){r.check();int type=r.u(p++);
            if(type==0x3b)return frames>0?p-o:0;
            if(type==0x21){if(p>=end)return 0;int label=r.u(p++);if(label==0xf9){if(p>end-6||r.u(p)!=4||r.u(p+5)!=0)return 0;p+=6;}
                else{if(label==0xff||label==0x01){if(p>=end||r.u(p)!=(label==0xff?11:12))return 0;}p=gifBlocks(r,p,end,false);if(p<0)return 0;}continue;}
            if(type!=0x2c||p>end-9)return 0;
            int x=le16(r,p),y=le16(r,p+2),w=le16(r,p+4),h=le16(r,p+6),flags=r.u(p+8);
            if(w==0||h==0||x+w>width||y+h>height)return 0;p+=9;
            if((flags&128)!=0)p+=3L*(1<<((flags&7)+1));else if(!global)return 0;
            if(p>=end)return 0;int lzw=r.u(p++);if(lzw<2||lzw>8)return 0;
            p=gifBlocks(r,p,end,true);if(p<0)return 0;frames++;
        }return 0;
    }
    static boolean webpPayload(Reader r,long p,long n,boolean lossless)throws IOException{
        if(lossless)return n>=6&&r.u(p)==0x2f&&(r.u(p+4)&0xe0)==0;
        return n>=11&&(r.u(p)&1)==0&&r.u(p+3)==0x9d&&r.u(p+4)==1&&r.u(p+5)==0x2a&&(le16(r,p+6)&0x3fff)>0&&(le16(r,p+8)&0x3fff)>0;
    }
    static long webp(Reader r,long o)throws IOException{
        if(!r.ascii(o,"RIFF")||!r.ascii(o+8,"WEBP"))return 0;
        long n=r.le(o+4)+8;if(n<26||n>MAX_FILE||n>r.size-o||(n&1)!=0)return 0;
        long end=o+n,p=o+12;boolean extended=false,image=false,alpha=false;int chunks=0;
        while(p<=end-8&&++chunks<=100000){
            r.check();long len=r.le(p+4),data=p+8;if(len>end-data||len+(len&1)>end-data)return 0;
            if((len&1)!=0&&r.u(data+len)!=0)return 0;
            if(r.ascii(p,"VP8X")){if(p!=o+12||len!=10||(r.u(data)&0xc3)!=0||r.u(data+1)!=0||r.u(data+2)!=0||r.u(data+3)!=0)return 0;extended=true;} // static WebP only; animation flag rejected
            else if(r.ascii(p,"ALPH")){if(!extended||alpha||image||len==0)return 0;alpha=true;}
            else if(r.ascii(p,"VP8 ")||r.ascii(p,"VP8L")){boolean lossless=r.ascii(p,"VP8L");if(image||(alpha&&lossless)||!webpPayload(r,data,len,lossless))return 0;image=true;}
            else if(r.ascii(p,"ANIM")||r.ascii(p,"ANMF"))return 0;
            else if(!extended)return 0;
            p=data+len+(len&1);
        }return p==end&&image?n:0;
    }
    static final class Box {
        final long data,end;final String type;
        Box(long d,long e,String t){data=d;end=e;type=t;}
    }
    static Box box(Reader r,long p,long end)throws IOException{
        if(p>end-8)return null;long n=r.be(p);int header=8;
        if(n==1){if(p>end-16||r.be(p+8)!=0)return null;n=r.be(p+12);header=16;}
        if(n<header||n>end-p)return null; // No size-to-EOF boxes in embedded data.
        StringBuilder type=new StringBuilder();for(int k=4;k<8;k++)type.append((char)r.u(p+k));
        return new Box(p+header,p+n,type.toString());
    }
    static final Set<String> MOVIE_BRANDS=new HashSet<>(Arrays.asList("isom","iso2","iso3","iso4","iso5","iso6","mp41","mp42","avc1","M4V ","qt  ","3gp4","3gp5","3gp6","MSNV"));
    static final Set<String> TOP_BOXES=new HashSet<>(Arrays.asList("ftyp","moov","mdat","free","skip","wide","moof","sidx","mfra","styp"));
    static List<Box> children(Reader r,Box parent)throws IOException{
        List<Box> out=new ArrayList<>();long p=parent.data;
        while(p<parent.end){r.check();if(out.size()>=10000)return null;Box b=box(r,p,parent.end);if(b==null)return null;out.add(b);p=b.end;}
        return out;
    }
    static Box unique(List<Box> boxes,String type){if(boxes==null)return null;Box result=null;for(Box b:boxes)if(type.equals(b.type)){if(result!=null)return null;result=b;}return result;}
    static boolean track(Reader r,Box track,long origin,List<Box> media)throws IOException{
        List<Box> tr=children(r,track);Box mdia=unique(tr,"mdia");if(unique(tr,"tkhd")==null||mdia==null)return false;
        List<Box> md=children(r,mdia);Box minf=unique(md,"minf");if(unique(md,"mdhd")==null||unique(md,"hdlr")==null||minf==null)return false;
        Box table=unique(children(r,minf),"stbl");if(table==null)return false;
        List<Box> st=children(r,table);Box offsets=unique(st,"stco"),wide=unique(st,"co64");if((offsets==null)==(wide==null))return false;
        Box descriptions=unique(st,"stsd"),mapping=unique(st,"stsc"),timing=unique(st,"stts"),sizes=unique(st,"stsz");
        // Compact-size tables (stz2) are deliberately not supported yet.
        if(descriptions==null||mapping==null||timing==null||sizes==null)return false;
        if(descriptions.end-descriptions.data<8||r.be(descriptions.data)!=0)return false;
        long descCount=r.be(descriptions.data+4),descAt=descriptions.data+8;
        if(descCount<1||descCount>1024)return false;
        for(long j=0;j<descCount;j++){Box entry=box(r,descAt,descriptions.end);if(entry==null||entry.end-entry.data<8)return false;descAt=entry.end;}
        if(descAt!=descriptions.end)return false;
        if(sizes.end-sizes.data<12||r.be(sizes.data)!=0)return false;
        long fixed=r.be(sizes.data+4),samples=r.be(sizes.data+8);
        if(samples<1||samples>1000000||sizes.end-sizes.data!=12+(fixed==0?samples*4:0))return false;
        if(timing.end-timing.data<8||r.be(timing.data)!=0)return false;
        long times=r.be(timing.data+4),timed=0;
        if(times<1||times>samples||timing.end-timing.data!=8+times*8)return false;
        for(long j=0;j<times;j++){if((j&1023)==0)r.check();long n=r.be(timing.data+8+j*8);if(n==0||n>samples-timed)return false;timed+=n;}
        if(timed!=samples)return false;
        Box b=offsets!=null?offsets:wide;int stride=offsets!=null?4:8;
        if(b.end-b.data<8||r.be(b.data)!=0)return false;long count=r.be(b.data+4);
        if(count<1||count>samples||b.end-b.data!=8+count*stride)return false;
        if(mapping.end-mapping.data<8||r.be(mapping.data)!=0)return false;
        long maps=r.be(mapping.data+4);
        if(maps<1||maps>count||mapping.end-mapping.data!=8+maps*12)return false;
        long previous=0;
        for(long j=0;j<maps;j++){if((j&1023)==0)r.check();long at=mapping.data+8+j*12,first=r.be(at),n=r.be(at+4),d=r.be(at+8);
            if((j==0&&first!=1)||first<=previous||first>count||n<1||n>samples||d<1||d>descCount)return false;previous=first;}
        long mapIndex=0,used=0;
        for(long j=0;j<count;j++){
            if((j&1023)==0)r.check();
            if(mapIndex+1<maps&&r.be(mapping.data+8+(mapIndex+1)*12)==j+1)mapIndex++;
            long perChunk=r.be(mapping.data+12+mapIndex*12);if(perChunk>samples-used)return false;
            long length=0;
            if(fixed!=0){if(fixed>MAX_FILE/perChunk)return false;length=fixed*perChunk;used+=perChunk;}
            else for(long k=0;k<perChunk;k++){if((used&1023)==0)r.check();long n=r.be(sizes.data+12+used*4);if(n==0||n>MAX_FILE-length)return false;length+=n;used++;}
            long at=b.data+8+j*stride;if(stride==8&&r.be(at)!=0)return false;long offset=r.be(at+stride-4);if(offset>MAX_FILE)return false;
            long absolute=origin+offset;boolean valid=false;for(Box m:media)if(absolute>=m.data&&absolute<m.end&&length<=m.end-absolute){valid=true;break;}if(!valid)return false;
        }
        if(used!=samples)return false;
        return true;
    }
    // Only conservative, non-fragmented, self-contained files with explicit box sizes.
    // Box/chunk offsets are checked; a valid candidate is not a full codec integrity guarantee.
    static Hit movie(Reader r,long o)throws Exception{
        long end=Math.min(r.size,o+MAX_FILE);Box f=box(r,o,end);if(f==null||!f.type.equals("ftyp")||f.end-f.data<8||(f.end-f.data)%4!=0||f.end-f.data>4096)return null;
        StringBuilder brand=new StringBuilder();for(int j=0;j<4;j++)brand.append((char)r.u(f.data+j));String major=brand.toString();if(!MOVIE_BRANDS.contains(major))return null;
        List<Box> media=new ArrayList<>();Box moov=null;long p=f.end,last=p;int boxes=0;
        while(p<=end-8&&++boxes<=4096){r.check();StringBuilder name=new StringBuilder();for(int j=4;j<8;j++)name.append((char)r.u(p+j));String type=name.toString();
            if(type.equals("ftyp")||!TOP_BOXES.contains(type))break;
            if(type.equals("moof")||type.equals("sidx")||type.equals("mfra")||type.equals("styp"))return null;
            Box b=box(r,p,end);if(b==null)return null;
            if(type.equals("mdat")){if(b.end<=b.data||media.size()>=64)return null;media.add(b);}
            if(type.equals("moov")){if(moov!=null)return null;moov=b;}
            last=b.end;p=b.end;
        }
        if(boxes>4096||moov==null||media.isEmpty())return null;
        List<Box> mv=children(r,moov);if(unique(mv,"mvhd")==null)return null;for(Box b:mv)if(b.type.equals("mvex"))return null;
        int tracks=0;for(Box b:mv)if(b.type.equals("trak")){if(++tracks>64||!track(r,b,o,media))return null;}if(tracks==0)return null;
        return new Hit(o,last-o,major.equals("qt  ")?"mov":"mp4",r.hash(o,last-o));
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
                    else if(i+11<n&&b[i]==82&&b[i+1]==73&&b[i+2]==70&&b[i+3]==70&&b[i+8]==87&&b[i+9]==69&&b[i+10]==66&&b[i+11]==80)type="webp";
                    else if(i+5<n&&b[i]==71&&b[i+1]==73&&b[i+2]==70&&b[i+3]==56&&(b[i+4]==55||b[i+4]==57)&&b[i+5]==97)type="gif";
                    else if(i+7<n&&b[i+4]==102&&b[i+5]==116&&b[i+6]==121&&b[i+7]==112)type="movie";
                    if(type==null)continue;
                    if(++attempts>MAX_ATTEMPTS){result.limited=true;return result;}
                    long at=pos+i,len=0;
                    Hit hit=null;
                    try{
                        if(type.equals("movie"))hit=movie(r,at);
                        else{switch(type){case "png":len=png(r,at);break;case "jpg":len=jpeg(r,at);break;case "wav":len=wav(r,at);break;case "gif":len=gif(r,at);break;case "webp":len=webp(r,at);break;default:break;}
                            if(len>0)hit=new Hit(at,len,type,r.hash(at,len));}
                    }catch(EOFException ignored){}
                    if(hit!=null){
                        len=hit.size;result.hits.add(hit);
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
