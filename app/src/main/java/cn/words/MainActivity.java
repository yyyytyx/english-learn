package cn.words;

import android.app.*;
import android.content.*;
import android.content.ClipboardManager;
import android.database.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.text.*;
import android.text.style.StyleSpan;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    Store store;
    Photos photos;
    boolean initialized;
    Intent pendingImage;
    final int[] ids={R.raw.n0,R.raw.n1,R.raw.n2,R.raw.n3,R.raw.n4,R.raw.n5,R.raw.n6,R.raw.n7,R.raw.n8,R.raw.n9};
    final boolean[] loaded=new boolean[10];
    MediaPlayer fallback;
    int pending=-1;
    boolean pendingSmall;
    Runnable searchTask;
    SharedPreferences prefs;
    TextToSpeech voice;
    boolean ready,busy,loading;
    SoundPool sounds;
    int[] tones=new int[10];
    int stream,last=-1;
    Random random=new Random();
    int bg,paper,ink,gray,accent,primary,soft,theme,tab,scrollY;
    String query="";
    FrameLayout stage;
    LinearLayout root,body;
    Runnable back;
    String page;
    EditText editor;
    long editing;
    byte[] image;
    Handler handler=new Handler(Looper.getMainLooper());
    Runnable autosave=()->draft(false);
    final String[] tabs={"全部","最近练过","未练过"};
    final String[] styles={"浅色","黑夜","羊皮纸"};
    final String[] names={"叶子轻擦","水滴落下","浅滩海浪","山涧溪流","雨打荷叶","草间微风","篝火轻响","踏过新雪","水下气泡","蝶翼轻振"};
    @Override public void onCreate(Bundle s){
        super.onCreate(s);
        prefs=getSharedPreferences("ming",0);
        store=new Store(getApplicationContext());
        photos=new Photos(store,handler);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        voice=new TextToSpeech(this,status->runOnUiThread(()->{if(status==0&&voice!=null)ready=voice.setLanguage(Locale.US)>=0;}));
        sounds=new SoundPool.Builder().setMaxStreams(1).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        sounds.setOnLoadCompleteListener((pool,sample,status)->{
            for(int i=0;i<tones.length;i++)if(tones[i]==sample){
                loaded[i]=status==0;
                if(pending==i&&loaded[i])tone(i,pendingSmall);
            }
        });
        for(int i=0;i<10;i++)tones[i]=sounds.load(this,ids[i],1);
        setContentView(new ProgressBar(this),new ViewGroup.LayoutParams(dp(48),dp(48)));
        new Thread(()->{
            try{store.initialize();}
            catch(RuntimeException ex){
                android.util.Log.e("Ming","Could not open library",ex);
                runOnUiThread(()->{if(!isDestroyed()){toast("词库暂时无法打开，请检查剩余空间后重试");finish();}});return;
            }
            runOnUiThread(()->{
                if(isDestroyed())return;
                initialized=true;openPage(s);
                if(waitingUri!=null){transfer(waitingRequest,waitingUri,null);waitingUri=null;}
                if(pendingImage!=null){importPhoto(pendingImage);pendingImage=null;}
            });
        },"load-library").start();
    }
    void openPage(Bundle s){
        if(s!=null){
            tab=s.getInt("tab");query=s.getString("query","");
            String old=s.getString("page");
            if(("edit".equals(old)||"preview".equals(old))&&restoreDraft())return;
            if("study".equals(old)&&store.active()){study(false);return;}
        }
        if(store.completed)summary();else home();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        if(editor!=null)draft(true);
        b.putString("page",page);b.putInt("tab",tab);b.putString("query",query);super.onSaveInstanceState(b);
    }
    @Override protected void onPause(){
        super.onPause();if(editor!=null)draft(true);stopSound();if(voice!=null)voice.stop();
    }
    @Override protected void onDestroy(){
        handler.removeCallbacksAndMessages(null);
        sounds.release();if(voice!=null){voice.shutdown();voice=null;}photos.close();super.onDestroy();
    }
    @Override public void onBackPressed(){if(busy)return;if(back==null)super.onBackPressed();else back.run();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    boolean flag(String k){return prefs.getBoolean(k,!k.equals("cn"));}
    void toggle(String k){prefs.edit().putBoolean(k,!flag(k)).apply();}
    boolean motion(){return android.provider.Settings.Global.getFloat(getContentResolver(),"animator_duration_scale",1f)>0;}
    void paint(View v,int color,int radius){
        GradientDrawable g=new GradientDrawable();g.setCornerRadius(dp(radius));g.setColor(color);v.setBackground(g);
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    boolean horizontal(LinearLayout p){return p.getOrientation()==LinearLayout.HORIZONTAL;}
    void weight(View v,boolean horizontal){
        v.setLayoutParams(new LinearLayout.LayoutParams(horizontal?0:-1,horizontal?-2:0,1));
    }
    LinearLayout box(LinearLayout p,boolean row){
        LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);if(row)l.setGravity(Gravity.CENTER_VERTICAL);
        if(p!=null){p.addView(l,-1,-2);if(horizontal(p))weight(l,true);}return l;
    }
    TextView label(LinearLayout p,String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);pad(t,0,4);
        if(theme==2)t.setTypeface(Typeface.SERIF);
        if(size>=22)t.setTypeface(t.getTypeface(),Typeface.BOLD);
        p.addView(t,horizontal(p)?-2:-1,-2);return t;
    }
    TextView button(LinearLayout p,String s,int type,Runnable run){
        TextView t=label(p,s,16,type==2?Color.WHITE:accent);
        t.setGravity(Gravity.CENTER);t.setMinHeight(dp(type==2?52:48));t.setMinWidth(dp(48));pad(t,7,5);
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setFocusable(true);
        if(type>0)paint(t,type==2?primary:paper,15);
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)t.getLayoutParams();
        if(horizontal(p)&&type>0){lp.width=0;lp.weight=1;}
        lp.setMargins(dp(2),dp(4),dp(2),dp(4));
        t.setOnClickListener(v->{if(!busy)run.run();});
        t.setOnTouchListener((v,e)->{boolean down=e.getActionMasked()==0;
            if(down||e.getActionMasked()==1||e.getActionMasked()==3)v.animate().alpha(down?.65f:1f).scaleX(down?.97f:1f).scaleY(down?.97f:1f).setDuration(95);
            return false;});
        return t;
    }
    void title(String text){weight(label(box(root,true),text,30,ink),true);}
    void header(String text,Runnable go){
        LinearLayout bar=box(root,true);
        button(bar,"‹ 返回",0,go);TextView t=label(bar,text,18,ink);weight(t,true);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(new Space(this),dp(68),1);
    }
    void screen(String name,Runnable go){
        if(searchTask!=null)handler.removeCallbacks(searchTask);
        if(editor!=null&&!"preview".equals(name)&&!"edit".equals(name)){handler.removeCallbacks(autosave);editor=null;image=null;}
        View f=getCurrentFocus();if(f!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(),0);
        page=name;back=go;busy=false;
        theme=prefs.getInt("theme",0);
        int[] palette=new int[][]{
            {0xfff2f2f7,0xffffffff,0xff191a20,0xff636470,0xff0063cd,0xff0064d8,0xffe3e5eb},
            {0xff0d1017,0xff1e2430,0xffeef3ff,0xffb6bdca,0xff94c3ff,0xff235dba,0xff292f3b},
            {0xffebd7ac,0xfffff4d9,0xff452f1e,0xff776044,0xff76431d,0xff754720,0xffdcc59c}}[theme];
        bg=palette[0];paper=palette[1];ink=palette[2];gray=palette[3];accent=palette[4];primary=palette[5];soft=palette[6];
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(theme==1?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|(Build.VERSION.SDK_INT>=26?16:0));
        stage=new FrameLayout(this);stage.setBackgroundColor(bg);
        root=box(null,false);stage.addView(root,-1,-1);pad(root,16,8);
        if(Build.VERSION.SDK_INT>=35)stage.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
        setContentView(stage);stage.requestApplyInsets();
    }
    ScrollView scroll(){
        ScrollView sv=new ScrollView(this);root.addView(sv);weight(sv,false);
        body=box(null,false);sv.addView(body,-1,-2);return sv;
    }
    EditText input(LinearLayout p,String hint,String value){
        EditText e=new EditText(this);e.setHint(hint);e.setText(value);e.setTextColor(ink);e.setHintTextColor(gray);e.setTextSize(16);paint(e,paper,14);pad(e,14,10);e.setMinHeight(dp(48));p.addView(e,-1,-2);return e;
    }
    void watch(EditText e,Runnable r){e.addTextChangedListener(new TextWatcher(){
        public void beforeTextChanged(CharSequence s,int a,int b,int c){}
        public void onTextChanged(CharSequence s,int a,int b,int c){}
        public void afterTextChanged(Editable s){r.run();}
    });}
    void confirm(String msg,String positive,Runnable action){
        new AlertDialog.Builder(this).setMessage(msg).setNegativeButton("取消",null).setPositiveButton(positive,(d,i)->action.run()).show();
    }
    ArrayList<Card> group(int n){
        ArrayList<Card> a=new ArrayList<>();
        for(Card c:store.cards.values()){
            if(n==3?c.star:n==4?c.example:!c.example&&(n==0||(n==1)==(c.at>0)))a.add(c);
        }
        if(n==0||n==2)Collections.sort(a,(x,y)->Long.compare(y.id,x.id));
        if(n==1)Collections.sort(a,(x,y)->Long.compare(y.at,x.at));
        return a;
    }
    void home(){
        screen("home",tab>=3?()->{tab=0;query="";home();}:null);
        LinearLayout bar=box(root,true);
        if(tab>=3)button(bar,"‹",0,back);
        if(tab>=3)weight(label(bar,tab==3?"生词本":"示例词库",24,ink),true);
        else{
            int total=0;for(Card item:store.cards.values())if(!item.example)total++;
            LinearLayout count=box(bar,false);
            TextView number=label(count,String.format(Locale.getDefault(),"%,d",total),26,ink);
            number.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            number.setPadding(0,0,0,0);number.setSingleLine();
            TextView unit=label(count,"个人词条",11,gray);unit.setLetterSpacing(.12f);unit.setPadding(0,0,0,0);
        }
        TextView turtle=button(bar,"🐢",0,()->{toggle("cn");home();});
        turtle.setTextSize(21);turtle.setContentDescription(flag("cn")?"隐藏中文":"显示中文");if(flag("cn"))paint(turtle,0x4535ba66,24);
        button(bar,"＋ 添加",0,this::add);
        TextView settings=button(bar,"•••",0,this::settings);settings.setContentDescription("外观、声音与词库");
        EditText search=input(root,"搜索单词或中文释义",query);search.setSingleLine();
        if(tab<3){
            LinearLayout seg=box(root,true);paint(seg,soft,14);
            for(int i=0;i<3;i++){int n=i;TextView b=button(seg,tabs[i],1,()->{tab=n;home();});if(i!=tab)b.setBackground(null);b.setTextColor(ink);b.setTextSize(14);}
        }
        ArrayList<Card> all=group(tab),matches=new ArrayList<>();
        ListView list=new ListView(this);list.setDivider(null);list.setDividerHeight(dp(7));root.addView(list);weight(list,false);
        TextView empty=label(root,all.isEmpty()?tab==0?"点右上角添加卡片，或从「•••」打开示例词库。":"这个分组暂无卡片":"没有找到相关卡片",16,gray);
        empty.setGravity(Gravity.CENTER);weight(empty,false);list.setEmptyView(empty);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return matches.size();}
            public Object getItem(int i){return matches.get(i);}
            public long getItemId(int i){return matches.get(i).id;}
            public View getView(int i,View recycled,ViewGroup parent){
                Card c=matches.get(i);
                LinearLayout line=(LinearLayout)recycled;
                if(line==null){
                    line=box(null,true);line.setMinimumHeight(dp(80));paint(line,paper,17);pad(line,13,8);
                    ImageView thumb=new ImageView(MainActivity.this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    line.addView(thumb,dp(56),dp(52));line.addView(new Space(MainActivity.this),dp(10),1);
                    LinearLayout text=box(line,false);
                    label(text,"",20,accent).setTypeface(theme==2?Typeface.SERIF:Typeface.DEFAULT,Typeface.BOLD);
                    label(text,"",14,gray);
                    TextView time=label(line,"",12,gray);((LinearLayout.LayoutParams)time.getLayoutParams()).gravity=Gravity.BOTTOM;
                }
                ImageView thumb=(ImageView)line.getChildAt(0);thumb.setImageDrawable(null);
                thumb.setVisibility(c.picture?View.VISIBLE:View.GONE);
                line.getChildAt(1).setVisibility(thumb.getVisibility());
                if(c.picture)photos.request(c,true,thumb,thumb::setImageBitmap);else thumb.setTag(null);
                LinearLayout text=(LinearLayout)line.getChildAt(2);
                ((TextView)text.getChildAt(0)).setText(c.word);
                TextView meaning=(TextView)text.getChildAt(1);
                meaning.setText(c.meanings.get(0));meaning.setVisibility(flag("cn")?View.VISIBLE:View.GONE);
                ((TextView)line.getChildAt(3)).setText(c.age());
                return line;
            }
        };
        list.setAdapter(adapter);
        Runnable filter=()->{query=search.getText().toString();String k=query.trim().toLowerCase(Locale.ROOT);matches.clear();
            for(Card c:all)if(c.searchKey.contains(k))matches.add(c);
            adapter.notifyDataSetChanged();};
        searchTask=filter;
        watch(search,()->{handler.removeCallbacks(filter);handler.postDelayed(filter,120);});filter.run();
        list.setOnItemClickListener((p,v,i,id)->detail(matches.get(i),this::home));
        list.setOnItemLongClickListener((p,v,i,id)->{menu(matches.get(i));return true;});
        list.setOnTouchListener(new View.OnTouchListener(){
            float x,y;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==0){x=e.getX();y=e.getY();}
                if(e.getAction()==1&&x-e.getX()>dp(64)&&Math.abs(e.getY()-y)<dp(25)){
                    int i=list.pointToPosition((int)x,(int)y);
                    if(i>=0&&i<matches.size()){menu(matches.get(i));return true;}
                }return false;
            }});
        button(root,tab==0?"选择张数":"随机练习 · "+all.size()+" 张",2,()->{
            if(store.active())pauseRound();else if(all.isEmpty()){if(tab==0)add();else toast("暂无可练习的卡片");}
            else plan(tab,false);
        });
        root.setFocusableInTouchMode(true);root.requestFocus();
    }
    void menu(Card c){
        new AlertDialog.Builder(this).setTitle(c.word).setItems(new String[]{c.example?"复制到个人卡片":"编辑","删除"},(d,i)->{
            if(i==0)beginEdit(c);else remove(c);
        }).show();
    }
    void remove(Card c){confirm("删除 "+c.word+" 和对应的练习记录？","删除",()->{
        try{store.change(c,true,false);photos.clear();home();}catch(RuntimeException e){toast("无法删除，请重试");}
    });}
    void settings(){
        screen("settings",this::home);header("偏好设置",this::home);scroll();
        label(body,"词库",18,gray);
        button(body,"生词本  ·  "+group(3).size(),1,()->{tab=3;query="";home();});
        button(body,"示例词库  ·  "+group(4).size(),1,()->{tab=4;query="";home();});
        label(body,"数据备份",18,gray);
        LinearLayout backups=box(body,true);
        button(backups,"导出全部",1,()->selectBackup(EXPORT));
        button(backups,"导入备份",1,()->selectBackup(IMPORT));
        label(body,"包含原文、配图和进度。ZIP 未加密，请妥善保管。恢复会替换本机数据。",13,gray);
        label(body,"阅读外观",18,gray);LinearLayout row=box(body,true);
        for(int i=0;i<3;i++){int n=i;button(row,styles[i],theme==i?2:1,()->{prefs.edit().putInt("theme",n).apply();settings();});}
        label(body,"翻卡反馈",18,gray);
        for(String key:new String[]{"sound","fx"}){
            Switch sw=new Switch(this);sw.setText(key.equals("sound")?"自然音效":"动态粒子");sw.setTextColor(ink);sw.setChecked(flag(key));sw.setMinHeight(dp(52));
            sw.setOnCheckedChangeListener((v,checked)->{prefs.edit().putBoolean(key,checked).apply();if(!checked&&key.equals("sound"))stopSound();});body.addView(sw,-1,-2);
        }
        label(body,"跟随媒体音量，可用手机音量键调节",14,gray);
        SeekBar volume=new SeekBar(this);volume.setMax(100);volume.setProgress(prefs.getInt("volume",85));volume.setContentDescription("音效音量");
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int value,boolean user){if(user)prefs.edit().putInt("volume",value).apply();}
            public void onStopTrackingTouch(SeekBar b){tone(2,false);}
        });
        body.addView(volume,-1,dp(48));
        label(body,"声音试听",16,gray);
        for(int i=0;i<10;i+=2){int n=i;LinearLayout pair=box(body,true);
            button(pair,"▷  "+names[n],1,()->tone(n,false));button(pair,"▷  "+names[n+1],1,()->tone(n+1,false));}
        label(body,"明先生   /   2.2     ·     数据仅保存在本机",13,gray);
    }
    void add(){
        if(android.database.DatabaseUtils.queryNumEntries(store.getReadableDatabase(),"draft")>0)
            new AlertDialog.Builder(this).setTitle("有一份未保存的草稿").setItems(new String[]{"继续编辑","放弃草稿并新建","取消"},(d,i)->{
                if(i==0)restoreDraft();if(i==1){discard();edit(0,"",null);}
            }).show();
        else edit(0,"",null);
    }
    void beginEdit(Card c){
        Runnable open=()->edit(c.example?0:c.id,store.full(c).raw,store.photo(c));
        if(android.database.DatabaseUtils.queryNumEntries(store.getReadableDatabase(),"draft")>0)
            confirm("编辑此卡将替换未保存的草稿。","继续",open);else open.run();
    }
    boolean restoreDraft(){
        try(Cursor r=store.getReadableDatabase().rawQuery("SELECT card,raw,photo FROM draft",null)){
            if(!r.moveToFirst())return false;
            edit(r.getLong(0),r.getString(1),r.getBlob(2));return true;
        }
    }
    boolean draft(boolean full){
        if(editor==null)return true;
        try{
            ContentValues v=new ContentValues();v.put("raw",editor.getText().toString());v.put("card",editing);
            if(full)v.put("photo",image);
            if(store.getWritableDatabase().update("draft",v,"id=1",null)==0){
                v.put("id",1);v.put("photo",image);store.getWritableDatabase().insertOrThrow("draft",null,v);
            }
            return true;
        }catch(RuntimeException e){toast("草稿未保存，请检查存储空间");return false;}
    }
    void discard(){handler.removeCallbacks(autosave);store.getWritableDatabase().delete("draft",null,null);editor=null;image=null;}
    void cancelEdit(){
        if(loading)return;
        if(editor.length()==0&&image==null){discard();home();return;}
        new AlertDialog.Builder(this).setTitle("离开编辑？").setItems(new String[]{"保留草稿","放弃修改","继续编辑"},(d,i)->{
            if(i==0&&draft(true))home();else if(i==1){discard();home();}
        }).show();
    }
    void edit(long id,String value,byte[] bytes){
        screen("edit",this::cancelEdit);editing=id;image=bytes;
        LinearLayout bar=box(root,true);button(bar,"取消",0,back);
        TextView title=label(bar,id==0?"添加卡片":"编辑卡片",18,ink);weight(title,true);title.setGravity(Gravity.CENTER);
        button(bar,"预览",0,()->{
            if(loading){toast("图片处理中");return;}
            try{Card a=new Card(editor.getText().toString());draft(true);preview(a,false);}
            catch(IllegalArgumentException e){editor.setError(e.getMessage());editor.requestFocus();toast(e.getMessage());}
        });
        scroll();LinearLayout tools=box(body,true);
        button(tools,"模板",1,()->{
            String t=editor.getText().toString();
            for(String l:Card.TEMPLATE.split("\n"))if(!Pattern.compile("(?m)^\\s*"+l.substring(0,2)+"\\s*[:：]").matcher(t).find())editor.append((editor.length()>0?"\n":"")+l);
            editor.setSelection(Math.min(3,editor.length()));
        });
        button(tools,"粘贴",1,()->{
            ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            ClipData data=cm.getPrimaryClip();
            if(data==null||data.getItemCount()==0||data.getItemAt(0).getText()==null){toast("剪贴板没有文字");return;}
            int a=Math.max(0,editor.getSelectionStart()),b=Math.max(0,editor.getSelectionEnd());
            editor.getText().replace(Math.min(a,b),Math.max(a,b),data.getItemAt(0).getText().toString());
        });
        button(tools,"示例",1,()->{if(editor.length()==0)editor.setText(Card.EXAMPLE);else confirm("用示例替换现有文字？","替换",()->editor.setText(Card.EXAMPLE));});
        editor=input(body,Card.EXAMPLE,value);editor.setMinLines(9);editor.setGravity(Gravity.TOP);
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        watch(editor,()->{handler.removeCallbacks(autosave);handler.postDelayed(autosave,500);});
        label(body,"单词、释义必填。词组和例句可重复，译文用 | 分隔。",14,gray);
        LinearLayout tools2=box(body,true);
        button(tools2,loading?"图片处理中…":image==null?"＋ 添加图片（≤ 1 MB）":"更换图片",1,()->{
            if(loading)return;draft(true);
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),71);}
            catch(ActivityNotFoundException ex){toast("系统文件选择器不可用");}
        });
        if(image!=null){button(tools2,"移除",1,()->{if(!loading){image=null;draft(true);edit(editing,editor.getText().toString(),null);}});picture(body,image);}
        if(motion()){root.setTranslationY(dp(54));root.animate().translationY(0).setDuration(300);}
    }
    static Bitmap decode(byte[] data,int target){
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,o);
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>target*2)o.inSampleSize*=2;
        return BitmapFactory.decodeByteArray(data,0,data.length,o);
    }
    byte[] load(Uri uri)throws IOException{
        byte[] original;
        try(InputStream in=getContentResolver().openInputStream(uri)){original=LimitedImage.read(in);}
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=new ByteArrayInputStream(original)){BitmapFactory.decodeStream(in,null,o);}
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2400)o.inSampleSize*=2;
        Bitmap b;
        try(InputStream in=new ByteArrayInputStream(original)){b=BitmapFactory.decodeStream(in,null,o);}
        if(b==null)throw new IOException();
        Matrix m=new Matrix();
        if(Build.VERSION.SDK_INT>=24)try(InputStream in=new ByteArrayInputStream(original)){
            int orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
            if(orientation==3||orientation==4)m.postRotate(180);
            if(orientation==6||orientation==5)m.postRotate(90);
            if(orientation==8||orientation==7)m.postRotate(270);
            if(orientation==2||orientation==4||orientation==5||orientation==7)m.postScale(-1,1);
        }catch(IOException ignored){}
        float ratio=Math.min(1f,1600f/Math.max(b.getWidth(),b.getHeight()));m.postScale(ratio,ratio);
        b=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int quality=89;quality>=35;quality-=9){
            out.reset();if(b.compress(Bitmap.CompressFormat.JPEG,quality,out)&&out.size()<850000)return out.toByteArray();
        }
        throw new IOException();
    }
    static final int EXPORT=81,IMPORT=82;
    Uri waitingUri;
    int waitingRequest;
    void selectBackup(int request){
        Intent pick=new Intent(request==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType(request==EXPORT?"application/zip":"*/*");
        if(request==EXPORT){
            String date=new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date());
            pick.putExtra(Intent.EXTRA_TITLE,"明先生-"+date+".zip");
        }
        try{startActivityForResult(pick,request);}catch(ActivityNotFoundException e){toast("找不到系统文件选择器");}
    }
    void transfer(int request,Uri uri,Backup.Summary expected){
        if(uri==null||busy)return;
        boolean export=request==EXPORT,restore=expected!=null;
        busy=true;
        int orientation=getRequestedOrientation();
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED);
        AlertDialog progress=new AlertDialog.Builder(this)
            .setMessage(export?"正在导出全部数据…":restore?"正在恢复词库和图片…":"正在检查备份…")
            .setCancelable(false).create();
        progress.show();
        Store source=store;
        new Thread(()->{
            Backup.Summary summary=null;
            String error=null;
            try{
                if(export){
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        Backup.write(source,prefs,out);
                    }
                }else{
                    try(InputStream in=getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException();
                        summary=Backup.read(in,restore?source.getWritableDatabase():null,expected);
                    }
                }
            }catch(Exception|OutOfMemoryError e){
                android.util.Log.e("Ming","Backup transfer failed",e);
                error=export?"导出未完成，请检查文件权限和剩余空间。不要使用未完成的文件。":
                    "未能导入。请确认是明先生导出的完整 ZIP 文件，并检查可用空间。";
            }
            final Backup.Summary checked=summary;
            final String message=error;
            runOnUiThread(()->{
                if(isDestroyed())return;
                progress.dismiss();busy=false;setRequestedOrientation(orientation);
                if(message!=null){new AlertDialog.Builder(this).setMessage(message).setPositiveButton("知道了",null).show();return;}
                if(export){toast("已导出全部数据");return;}
                if(restore){
                    photos.clear();tab=0;query="";page="home";
                    toast("已恢复 "+checked.personal+" 条个人词条");recreate();return;
                }
                new AlertDialog.Builder(this).setTitle("确认恢复全部数据？")
                    .setMessage(checked.describe()+"\n\n将替换本机全部词库、配图、草稿、偏好和练习进度。此操作无法撤销，建议先导出当前数据。")
                    .setNegativeButton("取消",null)
                    .setPositiveButton("替换并恢复",(d,i)->transfer(IMPORT,uri,checked)).show();
            });
        },"backup").start();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==EXPORT||request==IMPORT){
            if(result==RESULT_OK&&data!=null){
                if(!initialized){waitingUri=data.getData();waitingRequest=request;}
                else transfer(request,data.getData(),null);
            }
            return;
        }
        if(request!=71||result!=RESULT_OK||data==null)return;
        if(!initialized){pendingImage=data;return;}
        importPhoto(data);
    }
    void importPhoto(Intent data){
        if(editor==null)return;
        loading=true;toast("正在处理图片…");
        new Thread(()->{
            byte[] bytes=null;boolean oversized=false;
            try{bytes=load(data.getData());}catch(LimitedImage.TooLarge ex){oversized=true;}catch(Exception|OutOfMemoryError ignored){}
            final boolean tooBig=oversized;
            final byte[] resultBytes=bytes;
            runOnUiThread(()->{loading=false;if(isDestroyed()||editor==null)return;
                if(resultBytes==null){toast(tooBig?"原图超过 1 MB，请压缩后再选":"无法读取图片，请重选");return;}
                image=resultBytes;draft(true);edit(editing,editor.getText().toString(),image);
            });
        }).start();
    }
    void picture(LinearLayout p,byte[] bytes){
        Bitmap bitmap=decode(bytes,1600);if(bitmap==null){label(p,"图片不可用，请重新选择",15,gray);return;}
        ImageView iv=new ImageView(this);p.addView(iv,-1,-2);bindPhoto(iv,bitmap);
    }
    void bindPhoto(ImageView iv,Bitmap bitmap){
        iv.setImageBitmap(bitmap);iv.setAdjustViewBounds(true);iv.setMaxHeight(dp(280));iv.setContentDescription("放大配图");
        iv.setOnClickListener(v->{
            Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
            FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
            ImageView big=new ImageView(this);big.setImageBitmap(bitmap);frame.addView(big,-1,-1);
            GestureDetector g=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
                public boolean onDown(MotionEvent e){return true;}
                public boolean onDoubleTap(MotionEvent e){float n=big.getScaleX()>1?1:2;big.setScaleX(n);big.setScaleY(n);big.setTranslationX(0);big.setTranslationY(0);return true;}
                public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                    float z=big.getScaleX()-1,x=big.getWidth()*z/2,y=big.getHeight()*z/2;
                    big.setTranslationX(Math.max(-x,Math.min(x,big.getTranslationX()-dx)));big.setTranslationY(Math.max(-y,Math.min(y,big.getTranslationY()-dy)));return true;}
            });
            ScaleGestureDetector scale=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                public boolean onScale(ScaleGestureDetector s){float z=Math.min(4,Math.max(1,big.getScaleX()*s.getScaleFactor()));big.setScaleX(z);big.setScaleY(z);if(z==1){big.setTranslationX(0);big.setTranslationY(0);}return true;}
            });
            frame.setOnTouchListener((a,e)->{scale.onTouchEvent(e);if(!scale.isInProgress())g.onTouchEvent(e);return true;});
            TextView close=new TextView(this);close.setText("  ×  关闭  ");close.setTextSize(20);close.setTextColor(Color.WHITE);pad(close,16,16);
            close.setOnClickListener(w->d.dismiss());frame.addView(close,-2,-2);d.setContentView(frame);d.show();
        });
    }
    void preview(Card c,boolean reverse){
        screen("preview",()->edit(editing,c.raw,image));
        LinearLayout bar=box(root,true);button(bar,"‹ 编辑",0,back);
        TextView t=label(bar,"预览",18,ink);weight(t,true);t.setGravity(Gravity.CENTER);
        button(bar,"保存",0,()->{
            for(Card other:store.cards.values())if(!other.example&&other.id!=editing&&other.word.equalsIgnoreCase(c.word)){
                new AlertDialog.Builder(this).setTitle("已有同名卡片").setItems(new String[]{"查看已有","另存新卡","取消"},(d,i)->{
                    if(i==1)save(c,0);else if(i==0)new AlertDialog.Builder(this).setMessage(store.full(other).raw).setPositiveButton("返回",null).show();
                }).show();return;
            }
            save(c,editing);
        });
        card(c,image,reverse,()->preview(c,!reverse));
    }
    void save(Card c,long id){
        try{
            store.save(id,c.raw,image);handler.removeCallbacks(autosave);editor=null;image=null;
            photos.clear();tab=0;query="";root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);home();toast("已保存");
        }catch(RuntimeException e){toast("保存失败，请检查存储空间");}
    }
    void speak(String s){if(!ready||voice.speak(s,TextToSpeech.QUEUE_FLUSH,null,"word")==TextToSpeech.ERROR)toast("请检查系统英文语音包");}
    void detail(Card c,Runnable go){
        screen("detail",go);header("卡片详情",go);scroll();
        paint(body,paper,24);pad(body,18,16);answer(body,store.full(c),null);
        LinearLayout actions=box(root,true);
        button(actions,c.star?"★ 已收藏":"☆ 收藏",1,()->{
            store.getWritableDatabase().execSQL("UPDATE cards SET star=? WHERE id=?",new Object[]{c.star?0:1,c.id});c.star=!c.star;detail(c,go);});
        button(actions,c.example?"复制":"编辑",1,()->beginEdit(c));button(actions,"删除",1,()->remove(c)).setTextColor(theme==1?0xffff9999:0xffb83628);
    }
    void answer(LinearLayout p,Card c,byte[] bytes){
        LinearLayout head=box(p,true);
        weight(label(head,c.word,31,ink),true);
        button(head,"▷",0,()->speak(c.word)).setContentDescription("朗读单词");
        if(!c.ipa.isEmpty())label(p,c.ipa,17,gray);
        for(String m:c.meanings)label(p,m,19,ink);
        if(bytes!=null)picture(p,bytes);
        else if(c.picture){
            ImageView iv=new ImageView(this);
            iv.setMinimumHeight(dp(90));p.addView(iv,-1,-2);
            photos.request(c,false,iv,bitmap->{if(bitmap!=null)bindPhoto(iv,bitmap);else iv.setVisibility(View.GONE);});
        }
        List<String> terms=new ArrayList<>();terms.add(c.word);
        for(String l:c.phrases)terms.add(l.split("[|]",2)[0].trim());
        Collections.sort(terms,(a,b)->b.length()-a.length());
        for(int i=0;i<2;i++){
            List<String> lines=i==0?c.phrases:c.sentences;
            if(!lines.isEmpty())label(p,i==0?"常用词组":"例句",15,accent).setTypeface(Typeface.DEFAULT_BOLD);
            for(String l:lines){
                String[] parts=l.split("[|]",2);String en=parts[0].trim();
                SpannableString rich=new SpannableString(en);
                for(String term:terms){
                    Matcher match=Pattern.compile("(?i)(?<![a-z])"+Pattern.quote(term)+"(?![a-z])").matcher(en);
                    while(match.find())if(rich.getSpans(match.start(),match.end(),StyleSpan.class).length==0)rich.setSpan(new StyleSpan(Typeface.BOLD),match.start(),match.end(),33);
                }
                TextView sentence=label(p,en,18,ink);sentence.setText(rich);
                sentence.setOnLongClickListener(v->{speak(en);return true;});
                if(parts.length>1)label(p,parts[1].trim(),15,gray);
            }
        }
        if(!c.note.isEmpty()){label(p,"助记",15,accent);label(p,c.note,17,ink);}
        if(c.known&&page.equals("detail"))label(p,"✓ 已掌握",15,accent);
        if(c.at!=0)label(p,c.age(),12,gray).setGravity(Gravity.END);
    }
    ArrayList<Long> pool(int which,boolean reset){
        ArrayList<Long> ids=new ArrayList<>();
        for(Card c:group(which))if(which!=0||reset||!store.seen.contains(c.id))ids.add(c.id);
        return ids;
    }
    void plan(int which,boolean reset){
        ArrayList<Long> ids=pool(which,reset);
        if(ids.isEmpty()){
            if(which==0&&!reset&&!group(0).isEmpty())plan(0,true);else home();return;
        }
        screen("plan",this::home);header("复习",back);scroll();
        label(body,"这轮学几张？",28,ink);
        int total=ids.size();
        label(body,(reset?"新周期":which==0?"本周期未复习":which==3?"生词本":which==4?"示例词库":tabs[which])+"  ·  "+total+" 张",16,gray);
        EditText amount=input(body,"输入张数",String.valueOf(Math.min(total,prefs.getInt("count",10))));
        amount.setInputType(InputType.TYPE_CLASS_NUMBER);amount.setTextSize(32);amount.setSelectAllOnFocus(true);
        LinearLayout choices=box(body,true);
        for(int x:new int[]{1,5,10,20})if(x<total)button(choices,""+x,1,()->amount.setText(""+x));
        button(choices,"全部",1,()->amount.setText(""+total));
        TextView desc=label(body,"",15,gray);
        TextView go=button(root,"开始复习",2,()->{
            int n=Integer.parseInt(amount.getText().toString());prefs.edit().putInt("count",n).apply();
            begin(ids,n,reset);
        });
        Runnable validate=()->{
            int n=0;try{n=Integer.parseInt(amount.getText().toString());}catch(NumberFormatException ignored){}
            boolean ok=n>0&&n<=total;go.setEnabled(ok);go.setAlpha(ok?1f:.4f);
            desc.setText(ok?"本轮随机抽取 "+n+" 张，剩余 "+(total-n)+" 张":"请输入 1 至 "+total+" 的整数");
        };watch(amount,validate);validate.run();
        root.setFocusableInTouchMode(true);root.requestFocus();
    }
    void begin(List<Long> ids,int n,boolean reset){
        String prior=store.snapshot();
        try{store.start(ids,n,reset);}catch(RuntimeException e){store.restore(prior);toast("无法保存进度");return;}
        study(false);
    }
    void pauseRound(){
        screen("pause",this::home);header("复习进度",back);scroll();
        label(body,"已完成 "+store.pos+" / "+store.queue.size(),26,ink);
        button(body,"继续本轮",2,()->study(false));
        button(body,"结束本轮，重新选择张数",1,()->confirm("已评分的卡片会保留记录。结束本轮？","结束本轮",()->{
            store.queue.clear();store.miss.clear();store.pos=0;store.completed=false;store.persist();plan(tab,false);
        }));
        button(body,"返回首页",0,this::home);
    }
    void summary(){
        screen("summary",this::finishRound);scroll();
        label(body,"✓",44,accent);label(body,"本轮完成",32,ink);
        label(body,"已复习 "+store.pos+" 张",18,gray);
        int wrong=store.miss.size();
        label(body,"记住了 "+(store.pos-wrong)+"     再练 "+wrong,21,ink);
        int n=pool(0,false).size();
        if(!group(0).isEmpty()){
            label(body,n>0?"个人词库还剩 "+n+" 张未复习":"个人词库已全部复习",16,gray);
            button(body,n>0?"继续未复习 · "+n+" 张":"重新打乱全部",2,()->{tab=0;plan(0,n==0);});
        }
        ArrayList<Long> ids=new ArrayList<>();
        for(long id:store.miss)if(store.cards.containsKey(id))ids.add(id);
        if(!ids.isEmpty())button(body,"只练未记住的 · "+ids.size()+" 张",1,()->begin(ids,ids.size(),false));
        if(tab!=0&&!group(tab).isEmpty())button(body,"再练当前分组",1,()->plan(tab,false));
        button(root,"返回首页",1,this::finishRound);
    }
    void finishRound(){store.completed=false;store.persist();home();}
    void study(boolean reverse){
        screen("study",this::pauseRound);
        Card c=store.cards.get(store.queue.get(store.pos));
        LinearLayout bar=box(root,true);
        button(bar,"×",0,this::pauseRound).setContentDescription("暂停复习");
        TextView count=label(bar,(store.pos+1)+" / "+store.queue.size(),17,ink);weight(count,true);count.setGravity(Gravity.CENTER);
        bar.addView(new Space(this),dp(48),1);
        card(reverse?store.full(c):c,null,reverse,()->study(!reverse));
        LinearLayout actions=box(root,true);
        if(reverse){
            button(actions,"再练",1,()->score(c,false));button(actions,"记住了",2,()->score(c,true));
            if(motion()){actions.setAlpha(0);actions.animate().alpha(1).setDuration(170);}
        }else actions.setMinimumHeight(dp(60));
    }
    void score(Card c,boolean good){
        if(busy||!store.active()||store.queue.get(store.pos)!=c.id)return;
        try{store.change(c,false,good);}catch(RuntimeException ex){toast("进度未保存，请重试");return;}
        root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if(!store.active()){summary();return;}
        study(false);
        if(motion()){face.setTranslationX(dp(24));face.setAlpha(.3f);face.animate().translationX(0).alpha(1).setDuration(220);}
    }
    ScrollView face;
    void card(Card c,byte[] bytes,boolean reverse,Runnable turn){
        face=scroll();face.setFillViewport(true);paint(face,paper,24);face.setElevation(dp(3));
        face.setCameraDistance(dp(850));pad(body,20,18);
        if(reverse)answer(body,c,bytes);
        else{
            body.setGravity(Gravity.CENTER);
            TextView word=label(body,c.word,40,ink);word.setGravity(Gravity.CENTER);word.setTypeface(Typeface.SERIF,Typeface.BOLD);
            word.post(()->{int size=40;while(size>26&&word.getPaint().measureText(c.word)>word.getWidth())word.setTextSize(--size);});
        }
        body.setFocusable(true);body.setOnClickListener(v->flip(reverse,turn));
    }
    void flip(boolean reverse,Runnable turn){
        if(busy)return;
        busy=true;int i=last<0?random.nextInt(10):(last+1+random.nextInt(9))%10;
        last=i;tone(i,reverse);
        if(!motion()){turn.run();return;}
        ScrollView outgoing=face;outgoing.setElevation(dp(13));
        outgoing.animate().rotationY(reverse?-90:90).scaleX(.94f).scaleY(.94f).alpha(.76f).setDuration(150).withEndAction(()->{
            if(isDestroyed()||face!=outgoing)return;
            turn.run();busy=true;
            if(flag("fx"))stage.addView(new Sparks(this,i,reverse),-1,-1);
            face.setRotationY(reverse?90:-90);face.setScaleX(.94f);face.setScaleY(.94f);
            face.animate().rotationY(0).scaleX(1).scaleY(1).setDuration(170).setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).withEndAction(()->busy=false);
        });
    }
    void stopSound(){
        pending=-1;sounds.stop(stream);stream=0;
        if(fallback!=null){fallback.release();fallback=null;}
    }
    void tone(int i,boolean small){
        stopSound();
        boolean preview="settings".equals(page);
        AudioManager manager=(AudioManager)getSystemService(AUDIO_SERVICE);
        int volume=prefs.getInt("volume",85);
        if(!flag("sound")||volume==0||manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
            if(preview)toast(!flag("sound")?"请先打开自然音效":volume==0?"请调高音效音量":"请按音量键调高媒体音量");
            return;
        }
        float gain=volume*.01f*(small?.58f:1f);
        if(!loaded[i]){
            pending=i;pendingSmall=small;
            handler.postDelayed(()->{if(pending==i){pending=-1;backupTone(i,gain);}},200);
            return;
        }
        stream=sounds.play(tones[i],gain,gain,1,0,1f);
        if(stream==0)backupTone(i,gain);
    }
    void backupTone(int i,float gain){
        try{
            fallback=MediaPlayer.create(this,ids[i]);
            if(fallback==null)throw new IllegalStateException();
            fallback.setVolume(gain,gain);fallback.setOnCompletionListener(p->stopSound());fallback.start();
        }catch(RuntimeException ex){stopSound();if("settings".equals(page))toast("播放失败，请检查媒体输出设备");}
    }
}
