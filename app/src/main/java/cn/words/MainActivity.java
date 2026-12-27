package cn.words;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int GREEN=0xff116453, INK=0xff163c34, SOFT=0xffe1f2e9,
            PAPER=0xfff5f8f3, WHITE=Color.WHITE, GRAY=0xff526e66;
    final ArrayList<String[]> words=new ArrayList<>();
    final String[] tabs={"学习","生词本","自定义"};
    SharedPreferences prefs;
    TextToSpeech voice;
    boolean ready, revealed;
    int tab, current, builtIn;
    LinearLayout body;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("study",MODE_PRIVATE);
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(getAssets().open("words.txt"),"UTF-8"))){
            String line;
            while((line=reader.readLine())!=null) words.add(line.split("[|]",-1));
        }catch(IOException e){throw new IllegalStateException(e);}
        builtIn=words.size();
        for(String line:prefs.getString("custom","").split("\n"))
            if(!line.isEmpty()) words.add(line.split("[|]",-1));
        current=Math.min(prefs.getInt("index",0),words.size()-1);
        voice=new TextToSpeech(this,status->runOnUiThread(()->{
            if(status==TextToSpeech.SUCCESS && voice!=null)
                ready=voice.setLanguage(Locale.US)>=0;
        }));
        show(0);
    }
    @Override public void onDestroy(){
        if(voice!=null){voice.shutdown();voice=null;}
        super.onDestroy();
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void paint(View v,int color,int radius){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        v.setBackground(bg);
    }
    LinearLayout box(LinearLayout parent,boolean row){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(parent!=null) parent.addView(v,-1,-2);
        return v;
    }
    TextView label(LinearLayout p,String title,int size,int color){
        TextView v=new TextView(this);
        v.setText(title);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setPadding(0,dp(5),0,dp(5));
        p.addView(v,-1,-2);
        return v;
    }
    void button(LinearLayout p,String title,boolean main,Runnable action){
        TextView v=label(p,title,15,main?WHITE:GREEN);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(50));
        paint(v,main?GREEN:SOFT,16);
        boolean row=p.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(row?0:-1,-2,row?1:0);
        params.setMargins(dp(3),dp(6),dp(3),dp(6));
        v.setLayoutParams(params);
        v.setOnClickListener(view->action.run());
    }
    boolean has(String key,String[] w){return prefs.getBoolean(key+w[0],false);}
    void show(int page){
        tab=page;
        LinearLayout root=box(null,false);
        root.setBackgroundColor(PAPER);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(16),i.getSystemWindowInsetTop()+dp(10),dp(16),i.getSystemWindowInsetBottom()+dp(8));
            return i;
        });
        label(root,"叶读   /   LEAF WORDS",14,GREEN).setTypeface(Typeface.DEFAULT_BOLD);
        ScrollView scroll=new ScrollView(this);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=box(null,false);
        scroll.addView(body,-1,-2);
        if(tab==0) study(); else list();
        LinearLayout nav=box(root,true);
        for(int i=0;i<3;i++){
            int n=i;
            button(nav,tabs[i],tab==i,()->show(n));
        }
        setContentView(root);
        root.requestApplyInsets();
    }
    void open(int index){
        current=index;
        revealed=false;
        prefs.edit().putInt("index",current).apply();
        show(0);
    }
    void answer(boolean known){
        prefs.edit().putBoolean("done"+words.get(current)[0],known).apply();
        int total=words.size();
        for(int i=1;i<total;i++){
            int next=(current+i)%total;
            if(!has("done",words.get(next))){open(next);return;}
        }
        if(known) toast("全部掌握！可以继续复习");
        open((current+1)%total);
    }
    void speak(String text){
        if(!ready || voice.speak(text,TextToSpeech.QUEUE_FLUSH,null,"read")==TextToSpeech.ERROR)
            toast("语音暂不可用，请检查系统文字转语音服务和英语语音包");
    }
    void study(){
        int count=0;
        for(String[] entry:words) if(has("done",entry)) count++;
        String[] w=words.get(current);
        label(body,"已掌握  "+count+" / "+words.size(),22,INK).setTypeface(Typeface.DEFAULT_BOLD);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(words.size());
        progress.setProgress(count);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        body.addView(progress,-1,dp(16));
        label(body,(current<builtIn?"日常英语":"自定义")+"   ·   第 "+(current+1)+" 词"+(has("done",w)?"   ✓ 已掌握":""),14,GRAY);
        LinearLayout card=box(body,false);
        paint(card,WHITE,24);
        int pad=dp(18);
        card.setPadding(pad,pad,pad,pad);
        label(card,w[0],36,INK).setTypeface(Typeface.SERIF,Typeface.BOLD);
        label(card,w[1],18,GRAY);
        LinearLayout tools=box(card,true);
        button(tools,"▶  美音",false,()->speak(w[0]));
        boolean star=has("star",w);
        button(tools,star?"★ 已收藏":"☆ 加生词",star,()->{
            prefs.edit().putBoolean("star"+w[0],!star).apply();
            show(0);
        });
        if(revealed){
            label(card,w[2],21,GREEN);
            if(!w[3].isEmpty()){
                label(card,w[3],18,INK).setOnClickListener(v->speak(w[3]));
                label(card,w[4],15,GRAY);
                button(card,"▶  朗读例句",false,()->speak(w[3]));
            }
            LinearLayout actions=box(body,true);
            button(actions,"再练习",false,()->answer(false));
            button(actions,"已掌握",true,()->answer(true));
        }else button(card,"查看释义与例句",true,()->{revealed=true;show(0);});
        LinearLayout move=box(body,true);
        button(move,"‹  上一个",false,()->open((current+words.size()-1)%words.size()));
        button(move,"下一个  ›",false,()->open((current+1)%words.size()));
    }
    void list(){
        label(body,tabs[tab],26,INK);
        if(tab==2) button(body,"＋  添加单词",true,()->edit(-1));
        int count=0;
        for(int i=0;i<words.size();i++){
            String[] w=words.get(i);
            if(tab==1?!has("star",w):i<builtIn) continue;
            count++;
            int index=i;
            label(body,w[0]+"   "+w[2],18,INK);
            LinearLayout row=box(body,true);
            button(row,"学习",true,()->open(index));
            if(tab==1) button(row,"移出",false,()->{
                prefs.edit().remove("star"+w[0]).apply();
                show(1);
            });
            else {
                button(row,"编辑",false,()->edit(index));
                button(row,"删除",false,()->new AlertDialog.Builder(this)
                    .setMessage("删除 "+w[0]+" 及其学习记录？")
                    .setNegativeButton("取消",null)
                    .setPositiveButton("删除",(d,id)->save(index,null)).show());
            }
        }
        if(count==0) label(body,tab==1?"在学习卡片上点 ☆ 收藏想复习的词。":"添加的单词会自动加入学习队列。",16,GRAY);
    }
    void edit(int index){
        ScrollView scroll=new ScrollView(this);
        LinearLayout form=box(null,false);
        scroll.addView(form);
        form.setPadding(dp(20),0,dp(20),0);
        String[] hints={"英文单词 *","音标","中文释义 *","英文例句","例句翻译"};
        EditText[] fields=new EditText[5];
        for(int i=0;i<5;i++){
            EditText field=fields[i]=new EditText(this);
            field.setSingleLine();
            field.setHint(hints[i]);
            if(index>=0) field.setText(words.get(index)[i]);
            form.addView(field,-1,-2);
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("自定义词条").setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton("保存",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String[] entry=new String[5];
            for(int i=0;i<5;i++){
                entry[i]=fields[i].getText().toString().trim();
                if(entry[i].matches("(?s).*[|\r\n].*")){toast("请去掉竖线和换行");return;}
            }
            if(entry[0].isEmpty()||entry[2].isEmpty()){toast("请填写单词和释义");return;}
            if(entry[3].isEmpty()&&!entry[4].isEmpty()){toast("请填写英文例句");return;}
            for(int i=0;i<words.size();i++)
                if(index!=i&&entry[0].equalsIgnoreCase(words.get(i)[0])){toast("单词已存在");return;}
            dialog.dismiss();
            save(index,entry);
        });
    }
    void save(int index,String[] entry){
        SharedPreferences.Editor editor=prefs.edit();
        if(index<0){
            current=words.size();
            words.add(entry);
        }else{
            String old=words.get(index)[0];
            if(entry==null||!old.equals(entry[0])) editor.remove("star"+old).remove("done"+old);
            if(entry==null){
                words.remove(index);
                if(current>index||current==words.size()) current--;
            }else words.set(index,entry);
        }
        StringBuilder data=new StringBuilder();
        for(int i=builtIn;i<words.size();i++)
            data.append(android.text.TextUtils.join("|",words.get(i))).append('\n');
        editor.putString("custom",data.toString()).putInt("index",current).apply();
        revealed=false;
        show(2);
    }
}
