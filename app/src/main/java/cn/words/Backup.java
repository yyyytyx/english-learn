package cn.words;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class Backup {
    static final String FORMAT="ming-1";
    static final int TEXT_LIMIT=8*1024*1024;
    static final class Summary {
        int personal,examples,photos,stars;
        boolean draft;
        byte[] digest;
        JSONObject settings;
        String describe(){
            return "个人词条 "+personal+" 条，示例 "+examples+" 条\n配图 "+photos+" 张，收藏 "+stars+" 条"+(draft?"，含草稿":"");
        }
    }
    static void require(boolean value)throws IOException{
        if(!value)throw new IOException("无效或不完整的备份");
    }
    static void put(ZipOutputStream z,String name,byte[] b)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(b);z.closeEntry();
    }
    static void json(ZipOutputStream z,String name,JSONObject data)throws IOException{
        put(z,name,data.toString().getBytes(StandardCharsets.UTF_8));
    }
    static void write(Store store,SharedPreferences prefs,OutputStream out)throws Exception{
        SQLiteDatabase db=store.getReadableDatabase();
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(out,65536))){
            z.setLevel(1);
            JSONObject header=new JSONObject().put("format",FORMAT).put("round",store.snapshot())
                .put("settings",new JSONObject(prefs.getAll())).put("count",store.cards.size());
            try(Cursor draft=db.rawQuery("SELECT card,raw,photo FROM draft WHERE id=1",null)){
                boolean present=draft.moveToFirst();
                if(present)header.put("draft",new JSONObject().put("card",draft.getLong(0))
                    .put("raw",draft.getString(1)).put("image",!draft.isNull(2)));
                json(z,"ming.json",header);
                if(present&&!draft.isNull(2))put(z,"draft.jpg",draft.getBlob(2));
            }
            try(Cursor r=db.rawQuery("SELECT id,raw,at,star,example,known,photo FROM cards ORDER BY id",null)){
                while(r.moveToNext()){
                    long id=r.getLong(0);
                    JSONObject o=new JSONObject().put("id",id).put("raw",r.getString(1)).put("at",r.getLong(2))
                        .put("star",r.getInt(3)).put("example",r.getInt(4)).put("known",r.getInt(5)).put("image",!r.isNull(6));
                    json(z,"cards/"+id+".json",o);
                    if(!r.isNull(6))put(z,"images/"+id+".jpg",r.getBlob(6));
                }
            }
            put(z,"complete",new byte[]{1});
        }
    }
    private final MessageDigest hash;
    private final ZipInputStream zip;
    private Backup(ZipInputStream input)throws Exception{
        zip=input;hash=MessageDigest.getInstance("SHA-256");
    }
    private byte[] entry(String name,int max)throws IOException{
        ZipEntry e=zip.getNextEntry();
        require(e!=null&&name.equals(e.getName()));
        return bytes(e,max);
    }
    private byte[] bytes(ZipEntry e,int max)throws IOException{
        require(e.getSize()<=max);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];int n;
        while((n=zip.read(buf))!=-1){require(out.size()+n<=max);out.write(buf,0,n);}
        zip.closeEntry();
        byte[] b=out.toByteArray();
        hash.update((e.getName()+":"+b.length+":").getBytes(StandardCharsets.UTF_8));hash.update(b);
        return b;
    }
    private byte[] photo(String name,Summary s)throws IOException{
        byte[] b=entry(name,LimitedImage.LIMIT);
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(b,0,b.length,opts);
        require(opts.outWidth>0&&opts.outHeight>0&&Math.max(opts.outWidth,opts.outHeight)<=2400);
        s.photos++;return b;
    }
    static void checkSettings(JSONObject p)throws Exception{
        for(String key:new String[]{"sound","cn","fx"})if(p.has(key))require(p.get(key) instanceof Boolean);
        for(String key:new String[]{"theme","volume","count"})if(p.has(key)){
            require(p.get(key) instanceof Integer);
            int n=p.getInt(key);
            require(key.equals("theme")?n>=0&&n<=2:key.equals("volume")?n>=0&&n<=100:n>0);
        }
    }
    static void settings(SharedPreferences p,JSONObject data)throws Exception{
        checkSettings(data);
        SharedPreferences.Editor e=p.edit().clear();
        for(String key:new String[]{"sound","cn","fx"})if(data.has(key))e.putBoolean(key,data.getBoolean(key));
        for(String key:new String[]{"theme","volume","count"})if(data.has(key))e.putInt(key,data.getInt(key));
        if(!e.commit())throw new IOException("无法保存设置");
    }
    // Settings are staged inside the database transaction and retried after an interrupted restore.
    static void applyPending(SQLiteDatabase db,SharedPreferences prefs){
        String data=null;
        try(Cursor r=db.rawQuery("SELECT data FROM rounds WHERE id=2",null)){
            if(r.moveToFirst())data=r.getString(0);
        }
        if(data!=null)try{
            settings(prefs,new JSONObject(data));db.delete("rounds","id=2",null);
        }catch(Exception ex){android.util.Log.w("Ming","Settings pending",ex);}
    }
    static Summary read(InputStream input,SQLiteDatabase db,Summary expected)throws Exception{
        if(db!=null){require(expected!=null);db.beginTransaction();}
        try{
            Summary result;
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input,65536))){
                result=new Backup(zip).parse(db);
            }
            if(db!=null){
                require(MessageDigest.isEqual(expected.digest,result.digest));
                db.setTransactionSuccessful();
            }
            return result;
        }finally{if(db!=null)db.endTransaction();}
    }
    private Summary parse(SQLiteDatabase db)throws Exception{
        Summary s=new Summary();
        JSONObject h=new JSONObject(new String(entry("ming.json",TEXT_LIMIT),StandardCharsets.UTF_8));
        require(FORMAT.equals(h.getString("format")));
        int count=h.getInt("count");require(count>=0);
        s.settings=h.getJSONObject("settings");checkSettings(s.settings);
        if(db!=null)for(String table:new String[]{"scores","rounds","draft","cards"})db.delete(table,null,null);
        JSONObject draft=h.optJSONObject("draft");
        long editing=0;
        if(draft!=null){
            s.draft=true;editing=draft.getLong("card");
            byte[] pic=draft.getBoolean("image")?photo("draft.jpg",s):null;
            String text=draft.getString("raw");
            require(text.getBytes(StandardCharsets.UTF_8).length<=1000000);
            if(db!=null)db.execSQL("INSERT INTO draft VALUES(1,?,?,?)",new Object[]{editing,text,pic});
        }
        Set<Long> ids=new HashSet<>();
        for(int i=0;i<count;i++){
            ZipEntry e=zip.getNextEntry();require(e!=null);
            JSONObject o=new JSONObject(new String(bytes(e,TEXT_LIMIT),StandardCharsets.UTF_8));
            long id=o.getLong("id"),at=o.getLong("at");
            require(id>0&&id<Long.MAX_VALUE&&ids.add(id)&&e.getName().equals("cards/"+id+".json")&&at>=0);
            Card c=new Card(o.getString("raw"));
            int star=o.getInt("star"),sample=o.getInt("example"),known=o.getInt("known");
            require((star|sample|known)>=0&&(star|sample|known)<=1);
            if(sample==1)s.examples++;else s.personal++;
            s.stars+=star;
            byte[] pic=o.getBoolean("image")?photo("images/"+id+".jpg",s):null;
            String defs=TextUtils.join("\n",c.meanings);
            require((long)c.raw.getBytes(StandardCharsets.UTF_8).length+(pic==null?0:pic.length)<2000000);
            if(db!=null)db.execSQL("INSERT INTO cards(id,raw,at,star,example,known,photo,word,definitions,hasImage) VALUES(?,?,?,?,?,?,?,?,?,?)",
                new Object[]{id,c.raw,at,star,sample,known,pic,c.word,defs,pic==null?0:1});
        }
        require(editing==0||ids.contains(editing));
        String round=h.getString("round");
        JSONArray state=new JSONArray(round);
        JSONArray queue=state.getJSONArray(0),miss=state.getJSONArray(1),seen=state.getJSONArray(2);
        int pos=state.getInt(3);
        require(pos>=0&&pos<=queue.length()&&(!state.getBoolean(4)||pos==queue.length()));
        Set<Long> answered=new HashSet<>(),unique=new HashSet<>();
        for(int i=0;i<queue.length();i++){
            long id=queue.getLong(i);require(unique.add(id));
            if(i<pos)answered.add(id);else require(ids.contains(id));
        }
        for(int i=0;i<miss.length();i++)require(answered.remove(miss.getLong(i)));
        for(int i=0;i<seen.length();i++)require(ids.contains(seen.getLong(i)));
        require(Arrays.equals(entry("complete",1),new byte[]{1})&&zip.getNextEntry()==null);
        s.digest=hash.digest();
        if(db!=null){
            db.execSQL("INSERT INTO rounds VALUES(1,?)",new Object[]{round});
            db.execSQL("INSERT INTO rounds VALUES(2,?)",new Object[]{s.settings.toString()});
            // Never reuse the ID of a deleted card that still appears in a completed round.
            long max=0;for(long id:unique)max=Math.max(max,id);
            db.execSQL("UPDATE sqlite_sequence SET seq=max(seq,?) WHERE name='cards'",new Object[]{max});
        }
        return s;
    }
}
