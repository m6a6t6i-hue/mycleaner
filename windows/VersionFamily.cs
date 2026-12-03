using System.Globalization;
using System.Text;
using System.Text.RegularExpressions;
namespace Myleaner;

// Name family shared with Android (VersionFamily.java) and the UI (familyKey field).
// Two files are revisions of one document when they have the same extension and the same
// words after dropping numbers, version/stage/copy markers and punctuation.
static class VersionFamily
{
    internal static readonly HashSet<string> Formats=new(StringComparer.Ordinal){"doc","docx","odt","rtf","pdf","txt","md","xls","xlsx","ods","csv","ppt","pptx","odp","zip","7z","tar","gz","apk","aab","exe","msi","cs","js","ts","py","java","kt","cpp","h","json","xml","yaml","yml"};
    static readonly HashSet<string> Markers=new(StringComparer.Ordinal);
    static VersionFamily(){
        const string words="v ver vers version wersja wer wersji wers rev revision revision version versao versie versione verze verzia версия версія редакция редакція نسخة إصدار 版本 版 バージョン 버전 "+
            "rc release candidate kandydat do wydania candidato a lanzamiento lancamento релиз кандидат на випуск 候选版 候選版 リリース候補 출시 후보 "+
            "final finalna finalny finalowa koncowa ostateczna ostateczny finale finalizada definitiva definitivo definitive endfassung endgultig definitief konecna финальная финал окончательная фінальна остаточна نهائي نهائية 正式版 最终版 最終版 確定版 최종본 최종 "+
            "draft robocza roboczy szkic brouillon entwurf bozza borrador rascunho conceptversie navrh черновик чернетка مسودة 草稿 初稿 下書き 초안 "+
            "beta бета ベータ 베타 测试版 測試版 alpha alfa альфа アルファ 알파 "+
            "copy kopia kopie kopiuj copie copia of van von dokumentu di de pliku копия копія من 副本 コピー 복사본 "+
            "old stara stary stare starsza starszy poprzednia poprzedni previous prev "+
            "new nowa nowy nowe nowsza nowszy latest najnowsza najnowszy poprawiona poprawiony poprawione popr poprawka korekta fix fixed edit edited updated aktualizacja zmiany";
        foreach(var w in words.Split(' ',StringSplitOptions.RemoveEmptyEntries))Markers.Add(Fold(w));
    }
    internal static string Fold(string s){
        var d=s.Normalize(NormalizationForm.FormKC).ToLowerInvariant().Normalize(NormalizationForm.FormD);
        var b=new StringBuilder(d.Length);
        foreach(char c in d){if(CharUnicodeInfo.GetUnicodeCategory(c)==UnicodeCategory.NonSpacingMark)continue;b.Append(c=='ł'?'l':c);}
        return b.ToString().Normalize(NormalizationForm.FormC);
    }
    static readonly Regex Split=new(@"[^\p{L}\p{N}]+|(?<=\p{L})(?=\p{N})|(?<=\p{N})(?=\p{L})",RegexOptions.CultureInvariant);
    internal static string? Ext(string name){
        var m=Regex.Match(name,@"\.(tar\.(?:gz|xz|bz2)|[^.]+)$",RegexOptions.IgnoreCase|RegexOptions.CultureInvariant);
        return m.Success&&m.Index>0?m.Groups[1].Value.ToLowerInvariant():null;
    }
    public static string? Key(string path){
        string name=Path.GetFileName(path).Normalize(NormalizationForm.FormKC);
        var ext=Ext(name);if(ext==null)return null;
        string format=ext.StartsWith("tar.",StringComparison.Ordinal)?"tar":ext;
        if(!Formats.Contains(format))return null;
        string stem=Fold(name[..^(ext.Length+1)]);
        var words=Split.Split(stem).Where(t=>t.Length>1&&!t.All(char.IsDigit)&&!Markers.Contains(t)).ToArray();
        string key=string.Join(' ',words);
        return key.Length<2?null:ext+"|"+key;
    }
}
