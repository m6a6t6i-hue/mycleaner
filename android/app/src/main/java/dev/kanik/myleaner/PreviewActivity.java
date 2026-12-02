package dev.kanik.myleaner;

import android.app.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

public final class PreviewActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout root,tools;
    private FrameLayout body;
    private TextView info;
    private File file;
    private Button reviewed;
    private VideoView player;
    private PdfRenderer pdf;
    private ParcelFileDescriptor descriptor;
    private int current, pages;
    private boolean closed;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        file=new File(getIntent().getStringExtra("path"));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(16,12,16,8);setContentView(root);
        TextView title=new TextView(this);title.setText(file.getName());title.setTextSize(19);root.addView(title);
        info=new TextView(this);info.setText(LocaleText.t(this,"Otwieranie…"));root.addView(info);
        body=new FrameLayout(this);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        tools=new LinearLayout(this);root.addView(tools);button("Zamknij",()->finish());reviewed=new Button(this);reviewed.setText(LocaleText.t(this,"Obejrzano"));reviewed.setEnabled(false);tools.addView(reviewed);reviewed.setOnClickListener(v->{setResult(RESULT_OK);finish();});
        String name=file.getName().toLowerCase(Locale.ROOT);
        if(name.matches(".*\\.(mp4|webm|mkv|mov|m4v|3gp|mp3|m4a|aac|ogg|wav|flac)")){play();return;}
        worker.execute(()->{try{
            if(name.endsWith(".pdf")){
                descriptor=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);pdf=new PdfRenderer(descriptor);pages=pdf.getPageCount();
                if(pages==0)throw new IOException();int initial=state==null?0:Math.min(pages-1,state.getInt("page"));
                ui(()->{button("‹",()->page(current-1));button("›",()->page(current+1));page(initial);});return;
            }
            if(name.matches(".*\\.(jpe?g|png|gif|bmp|webp|heic|heif|avif)")){
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),opt);
                int sample=1;while(((long)opt.outWidth*opt.outHeight)/(sample*(long)sample)>6000000)sample*=2;
                opt.inJustDecodeBounds=false;opt.inSampleSize=sample;Bitmap bm=BitmapFactory.decodeFile(file.getPath(),opt);if(bm==null)throw new IOException();
                ui(()->image(bm,"Obraz"));return;
            }
            String text,label;
            if(name.endsWith(".docx")){
                try(InputStream in=new FileInputStream(file)){text=Archives.document(getCacheDir(),in);}label="Tekst główny DOCX";
            }else if(name.endsWith(".zip")||name.endsWith(".apk")){
                StringBuilder out=new StringBuilder();try(ZipFile z=new ZipFile(file)){Enumeration<? extends ZipEntry> e=z.entries();while(e.hasMoreElements()){out.append(e.nextElement().getName()).append('\n');if(out.length()>2000000)throw new IOException();}}
                text=out.toString();label="Zawartość archiwum";
            }else if(name.matches(".*\\.(txt|md|csv|json|xml|log|ini|cs|js|py|yaml|yml|html)")){
                if(file.length()>8388608)throw new IOException("Limit podglądu tekstu: 8 MiB.");
                try(InputStream in=new FileInputStream(file)){byte[] b=new byte[(int)file.length()];new DataInputStream(in).readFully(b);text=java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString();}label="Tekst";
            }else throw new IOException("Brak podglądu tego formatu.");
            ui(()->{ScrollView scroll=new ScrollView(this);TextView t=new TextView(this);t.setTextIsSelectable(true);t.setText(text);scroll.addView(t);body.addView(scroll);info.setText(LocaleText.t(this,label));reviewed.setEnabled(true);});
        }catch(Exception e){error(e);}});
    }
    void ui(Runnable action){runOnUiThread(()->{if(!isFinishing()&&!closed)action.run();});}
    void button(String name,Runnable action){Button b=new Button(this);b.setText(LocaleText.t(this,name));tools.addView(b);b.setOnClickListener(v->action.run());}
    void image(Bitmap bm,String label){body.removeAllViews();ImageView view=new ImageView(this);view.setContentDescription(LocaleText.t(this,label));view.setScaleType(ImageView.ScaleType.FIT_CENTER);view.setImageBitmap(bm);body.addView(view,new FrameLayout.LayoutParams(-1,-1));info.setText(LocaleText.t(this,label));reviewed.setEnabled(true);}
    void page(int index){
        if(index<0||index>=pages)return;current=index;
        int width=Math.max(900,Math.min(1800,getResources().getDisplayMetrics().widthPixels*2));
        worker.execute(()->{try(PdfRenderer.Page p=pdf.openPage(index)){
            double scale=Math.min(width/(double)p.getWidth(),Math.sqrt(4500000.0/(p.getWidth()*(double)p.getHeight())));
            Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(p.getWidth()*scale)),Math.max(1,(int)(p.getHeight()*scale)),Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);
            p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);ui(()->{if(index==current)image(b,"Strona "+(index+1)+" / "+pages);});
        }catch(Exception e){error(e);}});
    }
    void play(){
        player=new VideoView(this);body.addView(player,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));MediaController controller=new MediaController(this);
        controller.setAnchorView(player);player.setMediaController(controller);player.setOnErrorListener((mp,a,b)->{error(new IOException("Nieobsługiwany kodek lub uszkodzony plik."));return true;});
        Button playback=new Button(this);playback.setText(LocaleText.t(this,"Odtwórz"));playback.setEnabled(false);tools.addView(playback);
        playback.setOnClickListener(v->{controller.hide();if(player.isPlaying()){player.pause();playback.setText(LocaleText.t(this,"Odtwórz"));}else{player.start();playback.setText(LocaleText.t(this,"Pauza"));}});
        player.setOnCompletionListener(mp->{controller.hide();info.setText(LocaleText.t(this,"Koniec nagrania"));playback.setText(LocaleText.t(this,"Odtwórz"));});
        player.setOnPreparedListener(mp->{info.setText(LocaleText.t(this,"Odtwarzacz"));reviewed.setEnabled(true);playback.setEnabled(true);player.seekTo(1);});player.setVideoPath(file.getPath());player.requestFocus();
    }
    void error(Exception e){ui(()->{reviewed.setEnabled(false);info.setText(LocaleText.t(this,e.getMessage()==null?"Nie udało się otworzyć podglądu.":e.getMessage()));});}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("page",current);}
    @Override protected void onPause(){if(player!=null&&player.isPlaying())player.pause();super.onPause();}
    @Override protected void onDestroy(){closed=true;if(player!=null)player.stopPlayback();worker.execute(()->{try{if(pdf!=null)pdf.close();if(descriptor!=null)descriptor.close();}catch(Exception ignored){}});worker.shutdown();super.onDestroy();}
}