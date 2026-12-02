package dev.kanik.myleaner;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
public final class RawCarverTest {
    static void chunk(DataOutputStream d,String type,byte[] data)throws Exception{d.writeInt(data.length);byte[] t=type.getBytes("US-ASCII");d.write(t);d.write(data);CRC32 crc=new CRC32();crc.update(t);crc.update(data);d.writeInt((int)crc.getValue());}
    static byte[] png()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(b);d.write(RawCarver.PNG);
        chunk(d,"IHDR",ByteBuffer.allocate(13).putInt(1).putInt(1).put((byte)8).put((byte)2).array());chunk(d,"IDAT",new byte[]{1,2,3});chunk(d,"IEND",new byte[0]);return b.toByteArray();
    }
    static byte[] concat(byte[]... parts)throws Exception{ByteArrayOutputStream o=new ByteArrayOutputStream();for(byte[] p:parts)o.write(p);return o.toByteArray();}
    static byte[] box(String name,byte[]... parts)throws Exception{byte[] data=concat(parts);return concat(ByteBuffer.allocate(4).putInt(data.length+8).array(),name.getBytes("US-ASCII"),data);}
    static byte[] movie(String brand,boolean badOffset)throws Exception{
        byte[] ftyp=box("ftyp",brand.getBytes("US-ASCII"),new byte[4],"isom".getBytes("US-ASCII"));
        byte[] mdat=box("mdat",new byte[]{1,2,3,4,5,6,7,8});
        byte[] stco=box("stco",ByteBuffer.allocate(12).putInt(0).putInt(1).putInt(badOffset?1:ftyp.length+8).array());
        byte[] stbl=box("stbl",box("stsd",new byte[8]),box("stsc",new byte[8]),box("stts",new byte[8]),box("stsz",new byte[12]),stco);
        byte[] moov=box("moov",box("mvhd",new byte[100]),box("trak",box("tkhd",new byte[84]),box("mdia",box("mdhd",new byte[24]),box("hdlr",new byte[24]),box("minf",stbl))));
        return concat(ftyp,mdat,moov);
    }
    static void moreFormats(Path p,java.awt.image.BufferedImage image)throws Exception{
        ByteArrayOutputStream gifOut=new ByteArrayOutputStream();if(!javax.imageio.ImageIO.write(image,"gif",gifOut))throw new AssertionError("GIF encoder");
        byte[] gif=gifOut.toByteArray(),webp=java.util.Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAkAAAAdQikLVt/+BiOh/AAA="),mp4=movie("isom",false),mov=movie("qt  ",false);
        byte[] malformedWebp=webp.clone();malformedWebp[20]=0;
        byte[] badGif=gif.clone();badGif[badGif.length-1]=0;
        byte[] badMp4=movie("isom",true),separator=new byte[]{0,0,0,0,0,0,0,0};
        Files.write(p,concat(new byte[1024*1024-2],gif,separator,badGif,separator,webp,separator,malformedWebp,separator,mp4,separator,badMp4,separator,mov,separator));
        try(FileChannel c=FileChannel.open(p,StandardOpenOption.READ)){
            RawCarver.Result result=RawCarver.scan(c,new AtomicBoolean(),(d,t,n)->{});
            String[] formats={"gif","webp","mp4","mov"};byte[][] original={gif,webp,mp4,mov};
            if(result.hits.size()!=formats.length)throw new AssertionError("Additional formats: "+result.hits.size());
            for(int j=0;j<formats.length;j++){RawCarver.Hit hit=result.hits.get(j);String hash=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(original[j]));if(!formats[j].equals(hit.format)||hit.size!=original[j].length||!hash.equals(hit.hash))throw new AssertionError("Incorrect "+formats[j]);}
        }
    }
    public static void main(String[] args)throws Exception{
        Path p=Files.createTempFile("mylean-carver",".img");try{
            java.awt.image.BufferedImage image=new java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<16;y++)for(int x=0;x<16;x++)image.setRGB(x,y,((x*13)<<16)|((y*13)<<8)|((x*y)&255));
            ByteArrayOutputStream pngOut=new ByteArrayOutputStream(),jpgOut=new ByteArrayOutputStream();
            if(!javax.imageio.ImageIO.write(image,"png",pngOut)||!javax.imageio.ImageIO.write(image,"jpg",jpgOut))throw new AssertionError("Fixture encoder");
            byte[] png=pngOut.toByteArray(),jpg=jpgOut.toByteArray(),bad=png.clone();bad[bad.length-1]^=1;
            byte[] wav=ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".getBytes()).putInt(38).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(8000).putInt(8000).putShort((short)1).putShort((short)8).put("data".getBytes()).putInt(2).putShort((short)0).array();
            try(OutputStream o=Files.newOutputStream(p)){o.write(new byte[1024*1024-3]);o.write(png);o.write(bad);o.write(wav);o.write(jpg);o.write(new byte[]{(byte)255,(byte)216,(byte)255,(byte)217});}
            try(FileChannel c=FileChannel.open(p,StandardOpenOption.READ)){
                RawCarver.Result r=RawCarver.scan(c,new AtomicBoolean(),(d,t,n)->{});
                if(r.hits.size()!=3||r.hits.get(0).offset!=1024*1024-3||r.hits.get(0).size!=png.length||!r.hits.get(1).format.equals("wav")||r.hits.get(1).size!=wav.length||!r.hits.get(2).format.equals("jpg")||r.hits.get(2).size!=jpg.length)throw new AssertionError("Unexpected carving results: "+r.hits.size());
                if(!r.hits.get(2).hash.equals(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(jpg))))throw new AssertionError("Hash mismatch");
                AtomicBoolean stop=new AtomicBoolean(true);if(!RawCarver.scan(c,stop,(d,t,n)->{}).hits.isEmpty())throw new AssertionError("Cancelled scan");
            }
            moreFormats(p,image);
        }finally{Files.delete(p);}
    }
}
