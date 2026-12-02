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
    // Real 16x16, 2-frame H.264 fixture, generated with FFmpeg using a solid red color.
    static byte[] movie(String brand,boolean badOffset)throws Exception{
        byte[] file=java.util.Base64.getDecoder().decode("AAAAIGZ0eXBpc29tAAACAGlzb21pc28yYXZjMW1wNDEAAAMobW9vdgAAAGxtdmhkAAAAAAAAAAAAAAAAAAAD6AAAA+gAAQAAAQAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAgAAAlN0cmFrAAAAXHRraGQAAAADAAAAAAAAAAAAAAABAAAAAAAAA+gAAAAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAABAAAAAABAAAAAQAAAAAAAkZWR0cwAAABxlbHN0AAAAAAAAAAEAAAPoAAAAAAABAAAAAAHLbWRpYQAAACBtZGhkAAAAAAAAAAAAAAAAAABAAAAAQABVxAAAAAAALWhkbHIAAAAAAAAAAHZpZGUAAAAAAAAAAAAAAABWaWRlb0hhbmRsZXIAAAABdm1pbmYAAAAUdm1oZAAAAAEAAAAAAAAAAAAAACRkaW5mAAAAHGRyZWYAAAAAAAAAAQAAAAx1cmwgAAAAAQAAATZzdGJsAAAAtnN0c2QAAAAAAAAAAQAAAKZhdmMxAAAAAAAAAAEAAAAAAAAAAAAAAAAAAAAAABAAEABIAAAASAAAAAAAAAABFUxhdmM2MS4xOS4xMDEgbGlieDI2NAAAAAAAAAAAAAAAGP//AAAALGF2Y0MBQsAK/+EAFWdCwAraewEQAAADABAAAAMAQPEiagEABGjOD8gAAAAQcGFzcAAAAAEAAAABAAAAFGJ0cnQAAAAAAAATuAAAAAAAAAAYc3R0cwAAAAAAAAABAAAAAgAAIAAAAAAUc3RzcwAAAAAAAAABAAAAAQAAABxzdHNjAAAAAAAAAAEAAAABAAAAAgAAAAEAAAAcc3RzegAAAAAAAAAAAAAAAgAAAm4AAAAJAAAAFHN0Y28AAAAAAAAAAQAAA1gAAABhdWR0YQAAAFltZXRhAAAAAAAAACFoZGxyAAAAAAAAAABtZGlyYXBwbAAAAAAAAAAAAAAAACxpbHN0AAAAJKl0b28AAAAcZGF0YQAAAAEAAAAATGF2ZjYxLjcuMTAzAAAACGZyZWUAAAJ/bWRhdAAAAlMGBf//T9xF6b3m2Ui3lizYINkj7u94MjY0IC0gY29yZSAxNjQgcjMxMDggMzFlMTlmOSAtIEguMjY0L01QRUctNCBBVkMgY29kZWMgLSBDb3B5bGVmdCAyMDAzLTIwMjMgLSBodHRwOi8vd3d3LnZpZGVvbGFuLm9yZy94MjY0Lmh0bWwgLSBvcHRpb25zOiBjYWJhYz0wIHJlZj0xIGRlYmxvY2s9MDowOjAgYW5hbHlzZT0wOjAgbWU9ZGlhIHN1Ym1lPTAgcHN5PTEgcHN5X3JkPTEuMDA6MC4wMCBtaXhlZF9yZWY9MCBtZV9yYW5nZT0xNiBjaHJvbWFfbWU9MSB0cmVsbGlzPTAgOHg4ZGN0PTAgY3FtPTAgZGVhZHpvbmU9MjEsMTEgZmFzdF9wc2tpcD0xIGNocm9tYV9xcF9vZmZzZXQ9MCB0aHJlYWRzPTEgbG9va2FoZWFkX3RocmVhZHM9MSBzbGljZWRfdGhyZWFkcz0wIG5yPTAgZGVjaW1hdGU9MSBpbnRlcmxhY2VkPTAgYmx1cmF5X2NvbXBhdD0wIGNvbnN0cmFpbmVkX2ludHJhPTAgYmZyYW1lcz0wIHdlaWdodHA9MCBrZXlpbnQ9MjUwIGtleWludF9taW49MiBzY2VuZWN1dD0wIGludHJhX3JlZnJlc2g9MCByYz1jcmYgbWJ0cmVlPTAgY3JmPTIzLjAgcWNvbXA9MC42MCBxcG1pbj0wIHFwbWF4PTY5IHFwc3RlcD00IGlwX3JhdGlvPTEuNDAgYXE9MACAAAAAE2WIhDoRigACGPHAAED2OAAIeWAAAAAFQZogEqU=");
        System.arraycopy(brand.getBytes("US-ASCII"),0,file,8,4);
        if(badOffset){for(int i=4;i<file.length-16;i++)if(file[i]=='s'&&file[i+1]=='t'&&file[i+2]=='c'&&file[i+3]=='o'){ByteBuffer.wrap(file).putInt(i+12,1);return file;}throw new AssertionError("Missing chunk offsets");}
        return file;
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
