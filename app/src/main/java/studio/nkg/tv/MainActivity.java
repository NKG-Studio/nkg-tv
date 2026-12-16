package studio.nkg.tv;

import android.app.*;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int ACCENT=R.color.accent, PAPER=R.color.paper, MUTED=R.color.muted;
    private static final int[][] CONTROL_STATES={
        {-android.R.attr.state_enabled}, {android.R.attr.state_focused}, {android.R.attr.state_hovered}, {}
    };
    private ColorStateList controlRim, controlFill, controlText, primaryFill, primaryText;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService network=Executors.newSingleThreadExecutor(), inference=Executors.newSingleThreadExecutor();
    private Store store; private LinearLayout root, body; private TextView status;
    private List<Catalog.Video> catalog=new ArrayList<>();
    private final Catalog.Video demo=new Catalog.Video("nkg-demo-v1","像素实验室 · 离线测试片","12 秒原创程序生成画面和测试音。可离线验证解码、进度、收藏与实验超分。","asset:demo.mp4","NKG 原创测试素材");
    private String screen="home", query="", feedError="订阅尚未刷新";
    private Catalog.Video current; private MediaPlayer player; private Surface surface; private TextureView texture; private ImageView enhanced;
    private Switch aiToggle; private TextView playbackStatus; private SeekBar seek; private Button playButton; private boolean prepared, aiEnabled, aiBusy, completed;
    private java.util.concurrent.atomic.AtomicBoolean enhancementCancel;
    private boolean foreground;
    private int generation, slowFrames, requestId; private boolean modelReady; private long lastFrame;
    private int frameWidth=160,frameHeight=90;
    private final Runnable ticker=new Runnable() { public void run() {
        if(player!=null && prepared && !completed) try { int pos=player.getCurrentPosition(); if(!seek.isPressed())seek.setProgress(pos); store.progress(current,pos); } catch(IllegalStateException ignored) {}
        ui.postDelayed(this,1000);
    }};
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); store=new Store(getSharedPreferences("nkg",MODE_PRIVATE));
        int accent=getColor(ACCENT), paper=getColor(PAPER), muted=getColor(MUTED), rim=getColor(R.color.rim);
        controlRim=new ColorStateList(CONTROL_STATES,new int[]{rim,accent,accent,rim});
        controlFill=new ColorStateList(CONTROL_STATES,new int[]{0x0affffff,paper,0x20ffffff,0x0dffffff});
        controlText=new ColorStateList(CONTROL_STATES,new int[]{muted,getColor(R.color.ink),paper,paper});
        primaryFill=new ColorStateList(CONTROL_STATES,new int[]{0x0affffff,paper,0xffffaf83,accent});
        primaryText=new ColorStateList(CONTROL_STATES,new int[]{muted,getColor(R.color.ink),getColor(R.color.ink),getColor(R.color.ink)});
        try { if(!store.cached().isEmpty()) catalog=Catalog.parse(store.cached()); } catch(Exception ignored) { }
        home(); ui.post(ticker);
        if(Core.AVAILABLE) inference.execute(()-> { boolean ok=false;try {
            java.io.File dir=new java.io.File(getFilesDir(),"models"); if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("model directory");
            for(String name:new String[]{"realesr-animevideov3-x2.param","realesr-animevideov3-x2.bin"}) {
                try(java.io.InputStream in=getAssets().open("models/"+name);java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(dir,name))) {byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
            }
            ok=Core.initModel(dir.getAbsolutePath());
        }catch(Exception|UnsatisfiedLinkError ignored){} final boolean ready=ok; ui.post(()->{modelReady=ready;if(aiToggle!=null)aiToggle.setEnabled(ready);}); });
    }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView text(String value,int sp,int color) {
        TextView v=new TextView(this);
        v.setText(value); v.setTextSize(sp); v.setTextColor(getColor(color));
        v.setPadding(dp(4),dp(4),dp(4),dp(4));
        return v;
    }
    private GradientDrawable shape() {
        GradientDrawable shape=new GradientDrawable();
        shape.setCornerRadius(dp(5));
        shape.setStroke(dp(1),controlRim);
        return shape;
    }
    private LinearLayout.LayoutParams row(int width,float weight) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width,-2,weight);
        lp.setMargins(dp(2),dp(2),dp(2),dp(2));
        return lp;
    }
    private LinearLayout panel(int orientation) {
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(orientation);
        GradientDrawable background=shape();
        background.setColor(getColor(R.color.glass));
        box.setBackground(background); box.setElevation(dp(2));
        box.setPadding(dp(5),dp(5),dp(5),dp(5));
        box.setLayoutParams(row(-1,0));
        return box;
    }
    private Button button(String label,Runnable run) { return button(label,run,false); }
    private Button button(String label,Runnable run,boolean primary) {
        Button b=new Button(this);
        b.setText(label); b.setTextSize(14); b.setAllCaps(false);
        b.setTextColor(primary?primaryText:controlText);
        GradientDrawable background=shape();
        background.setColor(primary?primaryFill:controlFill);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),background,null));
        b.setPadding(dp(6),dp(4),dp(6),dp(4));
        b.setMinWidth(dp(48)); b.setMinHeight(dp(48));
        b.setLayoutParams(row(-1,0));
        b.setOnClickListener(v->run.run());
        return b;
    }
    private EditText field(String hint) {
        EditText input=new EditText(this);
        input.setHint(hint); input.setHintTextColor(getColor(MUTED));
        input.setTextColor(getColor(PAPER)); input.setTextSize(15);
        GradientDrawable background=shape();
        background.setColor(0x770c0e15);
        input.setBackground(background);
        input.setPadding(dp(7),dp(4),dp(7),dp(4));
        input.setMinimumHeight(dp(48));
        input.setLayoutParams(row(-1,0));
        return input;
    }
    private void page(String title) {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(6);
        root.setOnApplyWindowInsetsListener((v,insets)-> {
            v.setPadding(pad+insets.getSystemWindowInsetLeft(),pad+insets.getSystemWindowInsetTop(),
                    pad+insets.getSystemWindowInsetRight(),pad+insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout header=panel(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL); header.setMinimumHeight(dp(48));
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.icon);
        header.addView(logo,dp(28),dp(28));
        header.addView(text("NKG / TV",14,ACCENT));
        TextView heading=text(title,17,PAPER);
        heading.setMaxLines(1); heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        header.addView(heading,row(0,1));
        root.addView(header);
        ScrollView scroll=new ScrollView(this);
        body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    private void nav() {
        LinearLayout bar=panel(LinearLayout.HORIZONTAL);
        tab(bar,"发现","home",this::home);
        tab(bar,"收藏","favorites",()->saved(true));
        tab(bar,"历史","history",()->saved(false));
        tab(bar,"来源","sources",this::sources);
        root.addView(bar);
    }
    private void tab(LinearLayout bar,String label,String page,Runnable action) {
        boolean selected=screen.equals(page);
        Button b=button(label,action,selected);
        b.setSelected(selected);
        bar.addView(b,row(0,1));
    }
    private void home() {
        screen="home"; page("你的私人放映室"); body.addView(text("搜索自己的内容，随时继续观看。",14,MUTED));
        EditText input=field("搜索影片、描述或来源"); input.setSingleLine(true); input.setText(query); body.addView(input);
        body.addView(button("搜索",()->{query=input.getText().toString(); home();},true));
        status=text(catalog.isEmpty()?feedError:"已缓存 "+catalog.size()+" 部影片",13,MUTED); body.addView(status);
        List<Catalog.Video> all=new ArrayList<>(); all.add(demo); all.addAll(catalog); List<Catalog.Video> hits=Catalog.search(all,query);
        if(hits.isEmpty()) body.addView(text("没有找到结果。试试其他关键词或刷新订阅。",16,MUTED));
        for(Catalog.Video video:hits) card(video); nav();
    }
    private void card(Catalog.Video v) {
        LinearLayout box=panel(LinearLayout.VERTICAL);
        body.addView(box);
        box.addView(text(v.source,12,ACCENT)); box.addView(text(v.title,17,PAPER));
        box.addView(text(v.description,13,MUTED)); box.addView(button("查看详情",()->detail(v)));
    }
    private void detail(Catalog.Video v) {
        current=v; screen="detail"; page("影片详情");
        LinearLayout info=panel(LinearLayout.VERTICAL);
        info.addView(text(v.source,13,ACCENT)); info.addView(text(v.title,18,PAPER)); info.addView(text(v.description,14,MUTED));
        body.addView(info);
        body.addView(button(store.position(v)>0?"继续播放 · "+store.position(v)/1000+" 秒":"开始播放",()->play(v),true));
        body.addView(button("逐帧生成 AI 2× 副本",()->enhance(v)));
        body.addView(text("完整处理每一帧后再播放，保留单音轨与时间戳；多音轨会拒绝转换。当前限最高 320×180 BT.601/BT.709 SDR 渐进式 MP4；缺失色彩信息按低分辨率 BT.601 限幅处理，不支持广色域；不会先降采样。处理可能明显慢于片长，可取消。",12,MUTED));
        body.addView(button(store.favorite(v)?"取消收藏":"收藏影片",()->{store.toggle(v); detail(v);}));
        body.addView(text("播放地址："+v.url,12,MUTED)); body.addView(text("仅播放你有权访问的内容。支持系统解码器可播放的 MP4/HLS；不绕过 DRM。",13,MUTED)); body.addView(button("返回发现",this::home)); nav();
    }
    private void saved(boolean favorites) {
        screen=favorites?"favorites":"history"; page(favorites?"我的收藏":"继续观看"); List<Catalog.Video> items=store.saved(favorites);
        if(items.isEmpty()) body.addView(text(favorites?"还没有收藏。打开影片详情即可收藏。":"还没有观看记录。",16,MUTED));
        for(Catalog.Video v:items) card(v);
        if(!favorites) body.addView(button("清空历史",()->new AlertDialog.Builder(this).setMessage("清除本机观看历史和续播位置？").setNegativeButton("取消",null).setPositiveButton("清空",(d,w)->{store.clearHistory();saved(false);}).show())); nav();
    }
    private void sources() {
        screen="sources"; page("内容来源"); body.addView(text("默认订阅由你指定。只会在点击刷新后联网，失败会保留上次有效内容。",14,MUTED));
        LinearLayout subscription=panel(LinearLayout.VERTICAL); body.addView(subscription);
        EditText url=field("HTTPS 订阅地址"); url.setText(store.feed()); url.setSingleLine(true); url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI); subscription.addView(url);
        status=text(feedError,14,MUTED); subscription.addView(status);
        subscription.addView(button("保存并刷新",()-> { try { String value=Net.checked(url.getText().toString()).toString(); store.feed(value); refresh(value); } catch(Exception e) {status.setText(e.getMessage());} },true));
        body.addView(text("尚未核实默认订阅的实际 JSON 格式：云端 CONNECT 403。当前可导入 nkg-catalog-v1 JSON，格式说明见源码 README。不会执行订阅中的脚本或插件。",13,MUTED));
        body.addView(button("粘贴目录 JSON",()-> { EditText json=field("nkg-catalog-v1 JSON"); json.setMinLines(5); new AlertDialog.Builder(this).setTitle("导入自有内容目录").setView(json).setNegativeButton("取消",null).setPositiveButton("导入",(d,w)->{try {String s=json.getText().toString(); if(s.length()>Net.MAX_BYTES) throw new IllegalArgumentException("内容过大"); List<Catalog.Video> parsed=Catalog.parse(s); requestId++; catalog=parsed;store.cache(s);feedError="导入成功："+catalog.size()+" 部影片";sources();} catch(Exception e){message("导入失败",e.getMessage());}}).show(); }));
        body.addView(text("动画超分：Real-ESRGAN animevideov3 ×2 / ncnn CPU。"+(modelReady?"模型已加载。":"模型尚未就绪或 ABI 不支持，功能不可用。")+"默认关闭；低分辨率 SDR 动画预览，不保证真人影视画质提升。Rust TinySR2 另用于计算核心测试。",13,MUTED));
        body.addView(button("隐私与许可",()->message("隐私与许可","无账号、无分析 SDK。订阅、收藏、历史仅存本机；访问内容时服务器会看到网络地址。\n\n流程参考 LibreSpark/LibreTV（AGPL-3.0），未复制其代码或源列表。\nReal-ESRGAN 动画模型和 ncnn 采用 BSD-3-Clause，官方模型随 APK 提供；Rust TinySR2 为原创合成数据实验。完整许可位于 APK assets/licenses 和源码 THIRD_PARTY.md。"))); nav();
    }
    private void refresh(String url) {
        final int token=++requestId; status.setText("正在刷新…（连接 8 秒 / 读取 10 秒超时）");
        network.execute(()-> { try {String json=Net.get(url); List<Catalog.Video> parsed=Catalog.parse(json); ui.post(()->{if(token!=requestId||isFinishing())return;catalog=parsed;store.cache(json);feedError=parsed.isEmpty()?"订阅为空，没有影片":"刷新成功："+parsed.size()+" 部影片";if(screen.equals("sources"))sources();else if(screen.equals("home"))home();});}
            catch(Exception e){ ui.post(()->{if(token!=requestId||isFinishing())return;feedError="刷新失败："+safeError(e)+"。已保留缓存，可修改地址后重试。";if(screen.equals("sources"))sources();else if(screen.equals("home"))home();});} });
    }
    private String safeError(Exception e) { if(e instanceof java.net.SocketTimeoutException)return "连接或读取超时"; String m=e.getMessage(); return m==null?e.getClass().getSimpleName():m; }
    private void message(String title,String value) { new AlertDialog.Builder(this).setTitle(title).setMessage(value).setPositiveButton("知道了",null).show(); }
    private void play(Catalog.Video v) {
        releasePlayer(); completed=false; current=v; screen="player"; page(v.title); final int token=++generation;
        FrameLayout stage=new FrameLayout(this); texture=new TextureView(this); enhanced=new ImageView(this); enhanced.setScaleType(ImageView.ScaleType.FIT_CENTER); enhanced.setVisibility(View.INVISIBLE); stage.addView(texture,new FrameLayout.LayoutParams(-1,-1));stage.addView(enhanced,new FrameLayout.LayoutParams(-1,-1));body.addView(stage,new LinearLayout.LayoutParams(-1,dp(220)));
        stage.setBackgroundColor(Color.BLACK);
        LinearLayout controls=panel(LinearLayout.VERTICAL); body.addView(controls);
        playbackStatus=text("正在准备播放…",13,MUTED);controls.addView(playbackStatus);
        seek=new SeekBar(this); seek.setContentDescription("播放进度");
        seek.setBackground(shape());
        seek.setProgressDrawable(getDrawable(R.drawable.playback_track));
        seek.setThumb(getDrawable(R.drawable.playback_thumb));
        seek.setSplitTrack(false);
        controls.addView(seek,new LinearLayout.LayoutParams(-1,dp(48)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private boolean dragging;
            public void onStartTrackingTouch(SeekBar s){dragging=true;}
            public void onProgressChanged(SeekBar s,int p,boolean user){if(user&&!dragging)seekTo(p);}
            public void onStopTrackingTouch(SeekBar s){dragging=false;seekTo(s.getProgress());}
            private void seekTo(int position){
                if(!prepared||player==null)return;
                if(completed){playButton.setText("继续");playbackStatus.setText("已暂停");}
                generation++; completed=false; enhanced.setVisibility(View.INVISIBLE);
                player.seekTo(position,MediaPlayer.SEEK_CLOSEST);
            }
        });
        playButton=button("正在准备",()-> { if(prepared&&player!=null) {if(player.isPlaying()){setPlaying(false);}else {completed=false;setPlaying(true);}} },true);playButton.setEnabled(false);controls.addView(playButton);
        Switch ai=new Switch(this);aiToggle=ai;ai.setText("动画 AI 2× · 默认关闭");ai.setTextColor(getColor(PAPER));ai.setEnabled(modelReady);
        ai.setMinHeight(dp(48)); ai.setBackground(shape()); ai.setPadding(dp(4),0,dp(4),0); controls.addView(ai);
        body.addView(text("Real-ESRGAN animevideov3：真实神经网络逐帧推理，偏向动画。当前是 160 像素宽采样预览，最高约 8 帧/秒；不是全分辨率实时增强。真人片可能失真，连续慢帧自动恢复原片。",12,MUTED));
        ai.setOnCheckedChangeListener((b,checked)-> {aiEnabled=checked;slowFrames=0;generation++;enhanced.setVisibility(View.INVISIBLE);playbackStatus.setText(checked?"实验 AI 已启用，等待视频帧":"原片播放 · AI 关闭");});
        body.addView(button("返回详情",()->{releasePlayer();detail(v);}));
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture st,int w,int h){ if(screen.equals("player")) openPlayer(v,st,token); }
            public void onSurfaceTextureSizeChanged(SurfaceTexture st,int w,int h){fitVideo();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st){releasePlayer();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture st){ processFrame(ai); }
        });
    }
    private void openPlayer(Catalog.Video v,SurfaceTexture st,int token) {
        try {
            player=new MediaPlayer(); surface=new Surface(st);player.setSurface(surface);
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
            if(v.url.equals("asset:demo.mp4")){try(AssetFileDescriptor fd=getAssets().openFd("demo.mp4")){player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());}}
            else if(v.url.startsWith("file:")) {java.io.File file=new java.io.File(android.net.Uri.parse(v.url).getPath());java.io.File parent=new java.io.File(getFilesDir(),"enhanced");if(!file.getCanonicalPath().startsWith(parent.getCanonicalPath()+java.io.File.separator))throw new java.io.IOException("不允许的本机文件");player.setDataSource(file.getAbsolutePath());}
            else {Net.checked(v.url);player.setDataSource(v.url);}
            player.setOnPreparedListener(p->{if(p!=player)return;prepared=true;playButton.setEnabled(true);seek.setMax(p.getDuration());if(store.position(v)<p.getDuration()-1000)p.seekTo(store.position(v));fitVideo();if(foreground){setPlaying(true);playbackStatus.setText("原片播放 · AI 关闭");}else{playButton.setText("继续");playbackStatus.setText("已准备 · 后台暂停");}});
            player.setOnVideoSizeChangedListener((p,w,h)->fitVideo());
            player.setOnCompletionListener(p->{if(p!=player)return;completed=true;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);generation++;store.progress(v,0);playButton.setText("重播");enhanced.setVisibility(View.INVISIBLE);playbackStatus.setText("播放结束");});
            player.setOnErrorListener((p,what,extra)->{if(p!=player)return true;releasePlayer();enhanced.setVisibility(View.INVISIBLE);playbackStatus.setText("播放失败（"+what+"/"+extra+"）：地址不可用、格式不支持或需要授权。返回详情可重试。");return true;});
            final MediaPlayer pending=player; player.prepareAsync(); ui.postDelayed(()->{if(player==pending&&!prepared&&screen.equals("player")){releasePlayer();playbackStatus.setText("准备超时。请返回详情后重试，或更换来源。");}},20000);
        }catch(Exception e){releasePlayer();playbackStatus.setText("播放失败："+safeError(e));}
    }
    private void fitVideo() {
        if(player==null||texture==null)return;int w=player.getVideoWidth(),h=player.getVideoHeight();if(w<=0||h<=0)return;
        View container=(View)texture.getParent();float viewW=container.getWidth(),viewH=container.getHeight();if(viewW<=0||viewH<=0)return;
        float scale=Math.min(viewW/w,viewH/h);int fitW=Math.round(w*scale),fitH=Math.round(h*scale);if(texture.getWidth()!=fitW||texture.getHeight()!=fitH){FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(fitW,fitH,Gravity.CENTER);texture.setLayoutParams(lp);}
        frameWidth=160;frameHeight=Math.max(1,Math.min(180,Math.round(160f*h/w)));
    }
    private void processFrame(Switch toggle) {
        long now=SystemClock.elapsedRealtime(); if(!aiEnabled||aiBusy||!prepared||player==null||!player.isPlaying()||now-lastFrame<125)return;
        lastFrame=now;final int token=generation;final int width=frameWidth,height=frameHeight;
        // TextureView readback is experimental and SDR-only, independent of audio clock.
        Bitmap frame=texture.getBitmap(width,height);if(frame==null)return; int[] input=new int[width*height];frame.getPixels(input,0,width,0,0,width,height);frame.recycle();aiBusy=true;
        inference.execute(()->{int[] out=null;try{out=Core.upscaleAnime(input,width,height);}catch(RuntimeException|UnsatisfiedLinkError ignored){}final int[] result=out;long elapsed=SystemClock.elapsedRealtime()-now;
            ui.post(()->{aiBusy=false;if(token!=generation||!aiEnabled||!screen.equals("player"))return;
                if(result==null||elapsed>350){slowFrames++;if(result==null||slowFrames>=3){toggle.setChecked(false);playbackStatus.setText("AI 已自动关闭：推理失败或连续超时，已恢复原片。");}return;}
                slowFrames=0;Bitmap bitmap=Bitmap.createBitmap(result,width*2,height*2,Bitmap.Config.ARGB_8888);enhanced.setImageBitmap(bitmap);enhanced.setVisibility(View.VISIBLE);playbackStatus.setText("实验 AI 2× · "+elapsed+" ms/帧 · 非实时原速画质");});});
    }
    private void enhance(Catalog.Video v) {
        if(!modelReady){message("模型未就绪","请等待模型加载后重试。");return;}
        releasePlayer();screen="enhancing";current=v;page("逐帧 AI 增强");
        LinearLayout summary=panel(LinearLayout.VERTICAL); body.addView(summary);
        TextView progress=text("解码原片 → 完整帧神经推理 → 2× 编码 → 原音轨封装。正在读取媒体…",15,ACCENT);summary.addView(progress);
        body.addView(text("非实时处理；不降采样、不跳帧。只支持最高 320×180、SDR、最长一小时的单音轨渐进式 MP4；仅 BT.601/BT.709，广色域拒绝。取消会删除未完成副本，再试会从头处理；原片保持不变。",13,MUTED));
        java.util.concurrent.atomic.AtomicBoolean cancel=new java.util.concurrent.atomic.AtomicBoolean();enhancementCancel=cancel;
        body.addView(button("取消处理",()->{cancel.set(true);detail(v);}));
        inference.execute(()->{try{
            java.io.File file=new VideoEnhancer(this,cancel).run(v.url,(frames,pts,duration,elapsed)->ui.post(()->{if(!cancel.get()&&screen.equals("enhancing"))progress.setText("已增强 "+frames+" 帧 · "+Math.min(100,pts*100/Math.max(1,duration))+"% · 用时 "+elapsed/1000+" 秒");}));
            ui.post(()->{if(cancel.get()||isFinishing()){file.delete();return;}Catalog.Video enhancedVideo=new Catalog.Video(v.id+"-enhanced-"+file.getName(),"AI 2× · "+v.title,"原分辨率逐帧 Real-ESRGAN 动画增强副本；画质收益因内容而异。",android.net.Uri.fromFile(file).toString(),"本机 AI 副本");store.progress(enhancedVideo,0);detail(enhancedVideo);});
        }catch(Exception e){ui.post(()->{if(!cancel.get()&&!isFinishing()){progress.setText("增强失败："+safeError(e));body.addView(button("返回影片",()->detail(v)));}});}});
    }
    private void setPlaying(boolean active) {
        if(player==null||!prepared)return;
        if(active){player.start();playButton.setText("暂停");playbackStatus.setText(aiEnabled?"实验 AI 已启用，等待视频帧":"原片播放 · AI 关闭");getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        else{player.pause();playButton.setText(completed?"重播":"继续");playbackStatus.setText(completed?"播放结束":"已暂停");getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
    }
    private void releasePlayer() {
        generation++;aiEnabled=false;prepared=false;if(playButton!=null){playButton.setEnabled(false);playButton.setText("不可播放");}if(aiToggle!=null){aiToggle.setChecked(false);aiToggle.setEnabled(false);}
        if(player!=null){try{if(!completed)store.progress(current,player.getCurrentPosition());}catch(IllegalStateException ignored){}player.release();player=null;}
        if(surface!=null){surface.release();surface=null;}getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override public void onBackPressed(){if(screen.equals("enhancing")){if(enhancementCancel!=null)enhancementCancel.set(true);detail(current);}else if(screen.equals("player")){Catalog.Video v=current;releasePlayer();detail(v);}else if(!screen.equals("home"))home();else super.onBackPressed();}
    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;super.onPause();if(player!=null&&prepared){if(!completed)store.progress(current,player.getCurrentPosition());generation++;enhanced.setVisibility(View.INVISIBLE);setPlaying(false);}}
    @Override protected void onDestroy(){if(enhancementCancel!=null)enhancementCancel.set(true);releasePlayer();ui.removeCallbacksAndMessages(null);requestId++;network.shutdownNow();inference.shutdownNow();super.onDestroy();}
}
