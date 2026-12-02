package dev.kanik.myleaner;
import java.util.Locale;
import java.util.regex.*;
final class VersionSafety {
    static final Pattern NAME=Pattern.compile("^(.+?)[ _.-]+(?:v(\\d+(?:\\.\\d+){0,3})|(\\d+\\.\\d+(?:\\.\\d+){0,2}))([ _-][A-Za-z][A-Za-z0-9_-]*)?$",Pattern.CASE_INSENSITIVE);
    static final class Release {
        final String key,number;
        Release(String key,String number){this.key=key;this.number=number;}
    }
    static Release parse(String folder,String name){
        int dot=name.lastIndexOf('.');if(dot<=0)return null;
        String ext=name.substring(dot+1).toLowerCase(Locale.ROOT);
        if(!ext.matches("doc|docx|odt|rtf|pdf|txt|md|xls|xlsx|ods|csv|ppt|pptx|odp|zip|7z|exe|msi|aab"))return null;
        Matcher m=NAME.matcher(name.substring(0,dot));if(!m.matches())return null;
        String raw=m.group(2)!=null?m.group(2):m.group(3);
        if(m.group(2)==null&&!ext.matches("zip|7z|exe|msi|aab"))return null;
        String[] parts=raw.split("\\.");if(parts[0].length()>=4)return null;
        for(int i=0;i<parts.length;i++){if(parts[i].length()>9)return null;parts[i]=parts[i].replaceFirst("^0+(?!$)","");}
        int len=parts.length;while(len>1&&parts[len-1].equals("0"))len--;
        StringBuilder n=new StringBuilder();for(int i=0;i<len;i++){if(i>0)n.append('.');n.append(parts[i]);}
        String variant=m.group(4)==null?"":m.group(4).toLowerCase(Locale.ROOT);
        return new Release(folder+"|"+m.group(1).toLowerCase(Locale.ROOT)+"|"+variant+"|"+ext,n.toString());
    }
    static boolean pair(Release a,Release b){return a!=null&&b!=null&&a.key.equals(b.key)&&!a.number.equals(b.number);}
}
