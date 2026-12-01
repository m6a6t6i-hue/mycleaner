using System.IO.Compression;
using System.Text;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using Windows.Data.Pdf;
using Windows.Storage;
using Windows.Storage.Streams;

namespace Myleaner;

sealed class PreviewWindow : Form
{
    const string Origin="https://preview.invalid/";
    readonly Panel body=new(){Dock=DockStyle.Fill};
    readonly FlowLayoutPanel bar=new(){Dock=DockStyle.Bottom,Height=48};
    readonly Button accept=new(){Text=LocaleText.T("Obejrzano"),Enabled=false,AutoSize=true};
    readonly Label status=new(){AutoSize=true,Padding=new Padding(4,8,0,0)};
    readonly List<Stream> active=new();
    protected override void OnFormClosed(FormClosedEventArgs args){base.OnFormClosed(args);foreach(var s in active)s.Dispose();active.Clear();}
    readonly string path;
    PdfDocument? pdf;
    int page,sequence;
    public PreviewWindow(string path)
    {
        this.path=path;Text=Path.GetFileName(path);Width=960;Height=740;StartPosition=FormStartPosition.CenterParent;
        Controls.Add(body);Controls.Add(bar);bar.Controls.Add(accept);
        accept.Click+=(_,_)=>{DialogResult=DialogResult.OK;Close();};
        var close=new Button{Text=LocaleText.T("Zamknij"),AutoSize=true};bar.Controls.Add(close);close.Click+=(_,_)=>Close();bar.Controls.Add(status);
        Shown+=async (_,_)=>{try{await LoadFile();}catch(Exception ex){Failed(ex.Message);}};
    }
    public static bool CheckImage(Form owner){
        string file=Path.Combine(Path.GetTempPath(),Guid.NewGuid()+".png");
        try{
            using(var bmp=new Bitmap(12,12))bmp.Save(file,System.Drawing.Imaging.ImageFormat.Png);
            using var viewer=new PreviewWindow(file);using var timer=new System.Windows.Forms.Timer{Interval=100};
            int ticks=0;timer.Tick+=(_,_)=>{if(viewer.accept.Enabled)viewer.accept.PerformClick();else if(++ticks>220)viewer.Close();};
            timer.Start();return viewer.ShowDialog(owner)==DialogResult.OK;
        }finally{File.Delete(file);}
    }
    void Failed(string message){if(IsDisposed)return;accept.Enabled=false;status.Text=LocaleText.T(message);}
    async Task LoadFile()
    {
        var ext=Path.GetExtension(path).ToLowerInvariant();
        if(ext==".pdf"){
            pdf=await PdfDocument.LoadFromFileAsync(await StorageFile.GetFileFromPathAsync(path));
            foreach(var item in new[]{("‹",-1),("›",1)}){var b=new Button{Text=item.Item1,Width=40};bar.Controls.Add(b);b.Click+=async (_,_)=>{try{await ShowPage(page+item.Item2);}catch(Exception ex){Failed(ex.Message);}};}
            await ShowPage(0);return;
        }
        string mime=ext switch{".jpg" or ".jpeg"=>"image/jpeg",".png"=>"image/png",".gif"=>"image/gif",".webp"=>"image/webp",".bmp"=>"image/bmp",".avif"=>"image/avif",".mp4" or ".m4v"=>"video/mp4",".mov"=>"video/quicktime",".webm"=>"video/webm",".mkv"=>"video/x-matroska",".mp3"=>"audio/mpeg",".wav"=>"audio/wav",".m4a"=>"audio/mp4",".ogg"=>"audio/ogg",".flac"=>"audio/flac",_=>""};
        if(ext is ".jpg" or ".jpeg" or ".bmp" or ".png" or ".gif"){
            using var input=File.OpenRead(path);using var decoded=Image.FromStream(input,true,true);
            var pic=new PictureBox{Dock=DockStyle.Fill,SizeMode=PictureBoxSizeMode.Zoom,Image=new Bitmap(decoded)};
            body.Controls.Add(pic);pic.Disposed+=(_,_)=>pic.Image?.Dispose();accept.Enabled=true;return;
        }
        if(mime!=""){await ShowMedia(mime);return;}
        string content=await Task.Run(()=>{
            if(ext==".docx")return Archives.DocumentText(path);
            if(ext==".zip"||ext==".apk"){using var z=ZipFile.OpenRead(path);if(z.Entries.Count>10000)throw new IOException("Za dużo wpisów w archiwum.");return string.Join(Environment.NewLine,z.Entries.Select(e=>e.FullName));}
            if(!new[]{".txt",".csv",".json",".xml",".md",".cs",".js",".html",".ini",".yaml",".yml",".py",".log"}.Contains(ext))throw new IOException("Brak podglądu tego formatu.");
            if(new FileInfo(path).Length>8*1024*1024)throw new IOException("Limit podglądu tekstu: 8 MiB.");
            return File.ReadAllText(path,new UTF8Encoding(false,true));
        });
        if(IsDisposed)return;body.Controls.Add(new RichTextBox{ReadOnly=true,DetectUrls=false,Dock=DockStyle.Fill,Text=content});status.Text=LocaleText.T(ext==".docx"?"Tekst główny DOCX":ext is ".zip" or ".apk"?"Lista wpisów":"Tekst");accept.Enabled=true;
    }
    async Task ShowPage(int index){
        if(pdf==null||index<0||index>=pdf.PageCount)return;
        int ticket=++sequence;page=index;accept.Enabled=false;
        using var p=pdf.GetPage((uint)index);using var s=new InMemoryRandomAccessStream();
        await p.RenderToStreamAsync(s,new PdfPageRenderOptions{DestinationWidth=(uint)Math.Clamp(1400d*Math.Min(1d,2*p.Size.Width/Math.Max(1,p.Size.Height)),1,1400)});
        if(IsDisposed||ticket!=sequence)return;
        s.Seek(0);using var stream=s.AsStreamForRead();using var source=Image.FromStream(stream);
        var pic=body.Controls.OfType<PictureBox>().FirstOrDefault();
        if(pic==null){pic=new PictureBox{Dock=DockStyle.Fill,SizeMode=PictureBoxSizeMode.Zoom};body.Controls.Add(pic);}
        pic.Image?.Dispose();pic.Image=new Bitmap(source);status.Text=(LocaleText.Language()=="en"?"Page ":"Strona ")+$"{index+1} / {pdf.PageCount}";accept.Enabled=true;
    }
    async Task ShowMedia(string mime){
        var web=new WebView2{Dock=DockStyle.Fill,CreationProperties=new(){UserDataFolder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Myleaner","WebView")}};
        body.Controls.Add(web);await web.EnsureCoreWebView2Async();if(IsDisposed)return;
        var core=web.CoreWebView2;core.Settings.AreDevToolsEnabled=false;core.Settings.AreDefaultContextMenusEnabled=false;
        core.NavigationStarting+=(_,e)=>{if(e.Uri!=Origin)e.Cancel=true;};core.NewWindowRequested+=(_,e)=>e.Handled=true;
        core.WebMessageReceived+=(_,e)=>{if(e.Source!=Origin)return;if(e.TryGetWebMessageAsString()=="ready"){status.Text="";accept.Enabled=true;}else Failed("Nie można odtworzyć tego pliku.");};
        string tag=mime.StartsWith("image")?"img":mime.StartsWith("video")?"video":"audio";
        string html=$"<meta charset=utf-8><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src 'self'; media-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'\"><style>body{{margin:0;background:#162225;display:grid;place-items:center;height:100vh}}img,video{{max-width:100%;max-height:100vh}}audio{{width:90%}}</style><{tag} controls src='/file' onerror=\"chrome.webview.postMessage('error')\" {(tag=="img"?"onload":"onloadeddata")}=\"chrome.webview.postMessage('ready')\"></{tag}>";
        core.AddWebResourceRequestedFilter("*",CoreWebView2WebResourceContext.All);
        core.WebResourceRequested+=(_,e)=>{
            var env=core.Environment;try{
                if(e.Request.Uri==Origin){e.Response=env.CreateWebResourceResponse(new MemoryStream(Encoding.UTF8.GetBytes(html)),200,"OK","Content-Type: text/html; charset=utf-8");return;}
                if(e.Request.Uri!=Origin+"file"){e.Response=env.CreateWebResourceResponse(null,404,"Not found","");return;}
                var file=File.OpenRead(path);long len=file.Length;long start=0,end=len-1;bool partial=false;
                if(e.Request.Headers.Contains("Range")){
                    var match=System.Text.RegularExpressions.Regex.Match(e.Request.Headers.GetHeader("Range"),@"^bytes=(\d+)-(\d*)$");
                    if(!match.Success||!long.TryParse(match.Groups[1].Value,out start)||start>=len||(match.Groups[2].Length>0&&!long.TryParse(match.Groups[2].Value,out end))||end<start){file.Dispose();e.Response=env.CreateWebResourceResponse(null,416,"Range not satisfiable",$"Content-Range: bytes */{len}");return;}
                    end=Math.Min(end,len-1);partial=true;file.Position=start;
                }
                var headers=$"Content-Type: {mime}\r\nX-Content-Type-Options: nosniff\r\nAccept-Ranges: bytes\r\nContent-Length: {end-start+1}"+(partial?$"\r\nContent-Range: bytes {start}-{end}/{len}":"");
                Stream payload=file;
                if(end<len-1){payload=new Slice(file,end-start+1);}
                active.Add(payload);e.Response=env.CreateWebResourceResponse(payload,partial?206:200,partial?"Partial Content":"OK",headers);
            }catch(Exception ex){Failed(ex.Message);e.Response=env.CreateWebResourceResponse(null,500,"Preview unavailable","");}
        };
        core.Navigate(Origin);
    }
    sealed class Slice(Stream source,long remaining):Stream {
        long left=remaining;
        public override int Read(byte[] b,int o,int c){int n=source.Read(b,o,(int)Math.Min(left,c));left-=n;return n;}
        public override bool CanRead=>true;public override bool CanWrite=>false;public override bool CanSeek=>false;
        public override long Length=>remaining;public override long Position{get=>remaining-left;set=>throw new NotSupportedException();}
        public override void Flush(){}public override void SetLength(long n)=>throw new NotSupportedException();
        public override long Seek(long n,SeekOrigin o)=>throw new NotSupportedException();public override void Write(byte[] b,int o,int c)=>throw new NotSupportedException();
        protected override void Dispose(bool disposing){if(disposing)source.Dispose();base.Dispose(disposing);}
    }
}