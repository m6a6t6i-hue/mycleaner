package dev.kanik.myleaner;
import java.io.File;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

// Name family shared with Windows (VersionFamily.cs) and the UI (familyKey field).
// Two files are revisions of one document when they have the same extension and the same
// words after dropping numbers, version/stage/copy markers and punctuation.
final class VersionFamily {
    static final Set<String> FORMATS=new HashSet<>(Arrays.asList("doc","docx","odt","rtf","pdf","txt","md","xls","xlsx","ods","csv","ppt","pptx","odp","zip","7z","tar","gz","apk","aab","exe","msi","cs","js","ts","py","java","kt","cpp","h","json","xml","yaml","yml"));
    private static final Set<String> MARKERS=new HashSet<>();
    static {
        String words="v ver vers version wersja wer wersji wers rev revision revision version versao versie versione verze verzia версия версія редакция редакція نسخة إصدار 版本 版 バージョン 버전 "+
            "rc release candidate kandydat do wydania candidato a lanzamiento lancamento релиз кандидат на випуск 候选版 候選版 リリース候補 출시 후보 "+
            "final finalna finalny finalowa koncowa ostateczna ostateczny finale finalizada definitiva definitivo definitive endfassung endgultig definitief konecna финальная финал окончательная фінальна остаточна نهائي نهائية 正式版 最终版 最終版 確定版 최종본 최종 "+
            "draft robocza roboczy szkic brouillon entwurf bozza borrador rascunho conceptversie navrh черновик чернетка مسودة 草稿 初稿 下書き 초안 "+
            "beta бета ベータ 베타 测试版 測試版 alpha alfa альфа アルファ 알파 "+
            "copy kopia kopie kopiuj copie copia of van von dokumentu di de pliku копия копія من 副本 コピー 복사본 "+
            "old stara stary stare starsza starszy poprzednia poprzedni previous prev "+
            "new nowa nowy nowe nowsza nowszy latest najnowsza najnowszy poprawiona poprawiony poprawione popr poprawka korekta fix fixed edit edited updated aktualizacja zmiany";
        for(String w:words.split(" "))if(!w.isEmpty())MARKERS.add(fold(w));
    }
    static String fold(String s){
        String d=Normalizer.normalize(Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
        StringBuilder b=new StringBuilder(d.length());
        for(int i=0;i<d.length();i++){char c=d.charAt(i);if(Character.getType(c)==Character.NON_SPACING_MARK)continue;b.append(c=='\u0142'?'l':c);}
        return Normalizer.normalize(b.toString(),Normalizer.Form.NFC);
    }
    private static final Pattern SPLIT=Pattern.compile("[^\\p{L}\\p{N}]+|(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})");
    private static final Pattern EXT=Pattern.compile("\\.(tar\\.(?:gz|xz|bz2)|[^.]+)$",Pattern.CASE_INSENSITIVE);
    static String ext(String name){Matcher m=EXT.matcher(name);return m.find()&&m.start()>0?m.group(1).toLowerCase(Locale.ROOT):null;}
    static String key(File path){return key(path.getName());}
    static String key(String fileName){
        String name=Normalizer.normalize(fileName,Normalizer.Form.NFKC);
        String ext=ext(name);if(ext==null)return null;
        String format=ext.startsWith("tar.")?"tar":ext;
        if(!FORMATS.contains(format))return null;
        String stem=fold(name.substring(0,name.length()-ext.length()-1));
        List<String> words=new ArrayList<>();
        for(String t:SPLIT.split(stem)){
            if(t.length()<2||MARKERS.contains(t))continue;
            boolean digits=true;for(int i=0;i<t.length();i++)if(!Character.isDigit(t.charAt(i))){digits=false;break;}
            if(!digits)words.add(t);
        }
        String key=String.join(" ",words);
        return key.length()<2?null:ext+"|"+key;
    }
}
