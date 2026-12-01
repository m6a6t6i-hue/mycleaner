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
    public static void main(String[] args)throws Exception{
        Path p=Files.createTempFile("mylean-carver",".img");try{
            byte[] png=png(),bad=png.clone();bad[bad.length-1]^=1;
            byte[] wav=ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN).put("RIFF".getBytes()).putInt(38).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(8000).putInt(8000).putShort((short)1).putShort((short)8).put("data".getBytes()).putInt(2).putShort((short)0).array();
            try(OutputStream o=Files.newOutputStream(p)){o.write(new byte[1024*1024-3]);o.write(png);o.write(bad);o.write(wav);}
            try(FileChannel c=FileChannel.open(p,StandardOpenOption.READ)){
                RawCarver.Result r=RawCarver.scan(c,new AtomicBoolean(),(d,t,n)->{});
                if(r.hits.size()!=2||r.hits.get(0).offset!=1024*1024-3||r.hits.get(0).size!=png.length||!r.hits.get(1).format.equals("wav")||r.hits.get(1).size!=wav.length)throw new AssertionError("Unexpected carving results: "+r.hits.size());
                AtomicBoolean stop=new AtomicBoolean(true);if(!RawCarver.scan(c,stop,(d,t,n)->{}).hits.isEmpty())throw new AssertionError("Cancelled scan");
            }
        }finally{Files.delete(p);}
    }
}
