package dev.kanik.myleaner;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
final class Archives {
    static Map<String,ZipEntry> index(ZipFile z)throws IOException{
        if(z.size()>10000)throw new IOException("Za dużo wpisów.");
        Map<String,ZipEntry> map=new TreeMap<>();long total=0;Enumeration<? extends ZipEntry> entries=z.entries();
        while(entries.hasMoreElements()){ZipEntry e=entries.nextElement();
            if(e.getSize()<0||e.getSize()>(1L<<30)-total||map.put(e.getName(),e)!=null)throw new IOException("Niepełna weryfikacja archiwum."); total+=e.getSize();}
        return map;
    }
    static File temp(File dir,InputStream in)throws IOException{
        File f=File.createTempFile("compare-",".zip",dir);
        try(OutputStream out=new FileOutputStream(f)){byte[] b=new byte[65536];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>(512L<<20))throw new IOException("Archiwum przekracza 512 MiB.");out.write(b,0,n);}return f;}
        catch(IOException e){f.delete();throw e;}
    }
    static String document(File cache,InputStream src)throws Exception {
        File local=temp(cache,src);
        try(ZipFile zip=new ZipFile(local)){
            ZipEntry entry=zip.getEntry("word/document.xml");
            if(entry==null||entry.getSize()<0||entry.getSize()>8*1024*1024)throw new IOException("Limit podglądu dokumentu.");
            StringBuilder out=new StringBuilder();
            try(InputStream in=zip.getInputStream(entry)){
                org.xmlpull.v1.XmlPullParser parser=android.util.Xml.newPullParser();
                parser.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
                parser.setInput(in,null);boolean body=false,inText=false;
                for(int event=parser.getEventType();event!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT;event=parser.nextToken()){
                    if(event==org.xmlpull.v1.XmlPullParser.DOCDECL)throw new IOException();
                    if(event==org.xmlpull.v1.XmlPullParser.START_TAG){if("body".equals(parser.getName()))body=true;if("t".equals(parser.getName()))inText=true;}
                    if(event==org.xmlpull.v1.XmlPullParser.TEXT && body && inText)out.append(parser.getText());
                    if(event==org.xmlpull.v1.XmlPullParser.END_TAG){if("p".equals(parser.getName())&&body)out.append('\n');if("t".equals(parser.getName()))inText=false;if("body".equals(parser.getName()))body=false;}
                    if(out.length()>8*1024*1024)throw new IOException();
                }
            }return out.toString().trim();
        }finally{local.delete();}
    }
    static JSONArray diff(File cache,InputStream a,InputStream b)throws Exception{
        File left=temp(cache,a);try{File right=temp(cache,b);
        try(ZipFile x=new ZipFile(left);ZipFile y=new ZipFile(right)){
            Map<String,ZipEntry> l=index(x),r=index(y);Set<String> names=new TreeSet<>(l.keySet());names.addAll(r.keySet());JSONArray rows=new JSONArray();
            for(String name:names){ZipEntry p=l.get(name),q=r.get(name);String status;
                if(p==null)status="Tylko w B";else if(q==null)status="Tylko w A";else if(p.getSize()!=q.getSize())status="Zmieniono";
                else try(InputStream s=x.getInputStream(p);InputStream t=y.getInputStream(q)){byte[] u=new byte[65536],v=new byte[65536];status="Bez zmian";
                    long count=0;while(true){int n=Main.fill(s,u),m=Main.fill(t,v);count+=n;if(count>p.getSize())throw new IOException();
                    if(n!=m||!Arrays.equals(u,v)){status="Zmieniono";break;}if(n==0)break;}}
                rows.put(new JSONObject().put("path",name).put("status",status));}
            return rows;
        }finally{right.delete();}}finally{left.delete();}
    }
}