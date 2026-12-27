package cn.words;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class Store extends SQLiteOpenHelper {
    final Context context;
    final LinkedHashMap<Long,Card> cards=new LinkedHashMap<>();
    final ArrayList<Long> queue=new ArrayList<>(),miss=new ArrayList<>();
    final HashSet<Long> seen=new HashSet<>();
    int pos;
    boolean completed;
    Store(Context c){
        super(c,"ming.db",null,1);
        context=c;
        try(Cursor r=getReadableDatabase().rawQuery("SELECT id,raw,at,star,example,photo IS NOT NULL,known FROM cards ORDER BY id DESC",null)){
            while(r.moveToNext()){
                Card a=new Card(r.getString(1));
                a.id=r.getLong(0);a.at=r.getLong(2);a.star=r.getInt(3)!=0;a.example=r.getInt(4)!=0;a.picture=r.getInt(5)!=0;a.known=r.getInt(6)!=0;
                cards.put(a.id,a);
            }
        }
        try(Cursor r=getReadableDatabase().rawQuery("SELECT data FROM rounds WHERE id=1",null)){
            if(r.moveToFirst())restore(r.getString(0));
        }
    }
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT,raw TEXT,at INTEGER DEFAULT 0,star INTEGER DEFAULT 0,example INTEGER DEFAULT 0,photo BLOB,known INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE rounds(id INTEGER PRIMARY KEY,data TEXT)");
        db.execSQL("CREATE TABLE draft(id INTEGER PRIMARY KEY,card INTEGER,raw TEXT,photo BLOB)");
        SharedPreferences old=context.getSharedPreferences("study",0);
        try(BufferedReader r=new BufferedReader(new InputStreamReader(context.getAssets().open("words.txt"),"UTF-8"))){
            String l;
            while((l=r.readLine())!=null)importOne(db,l,old,true);
        }catch(IOException e){throw new IllegalStateException(e);}
        for(String l:old.getString("custom","").split("\n"))importOne(db,l,old,false);
    }
    void importOne(SQLiteDatabase db,String l,SharedPreferences p,boolean sample){
        String[] a=l.split("[|]",-1);
        if(a.length!=5)return;
        String t="单词："+a[0]+"\n音标："+a[1]+"\n释义："+a[2]+"\n例句："+a[3]+(a[4].isEmpty()?"":" | "+a[4]);
        db.execSQL("INSERT INTO cards(raw,star,example,known) VALUES(?,?,?,?)",new Object[]{t,p.getBoolean("star"+a[0],false)?1:0,sample?1:0,p.getBoolean("done"+a[0],false)?1:0});
    }
    public void onUpgrade(SQLiteDatabase db,int from,int to){}
    byte[] photo(Card c){
        if(c==null||!c.picture)return null;
        try(Cursor r=getReadableDatabase().rawQuery("SELECT photo FROM cards WHERE id="+c.id,null)){return r.moveToFirst()?r.getBlob(0):null;}
    }
    void save(long id,String text,byte[] image){
        Card c=new Card(text);
        ContentValues v=new ContentValues();v.put("raw",text);v.put("photo",image);
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            if(id==0)db.insertOrThrow("cards",null,v);else db.update("cards",v,"id="+id,null);
            db.delete("draft",null,null);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    String snapshot(){
        return new JSONArray().put(new JSONArray(queue)).put(new JSONArray(miss)).put(new JSONArray(seen)).put(pos).put(completed).toString();
    }
    void read(JSONArray a,Collection<Long> list)throws JSONException{
        list.clear();for(int i=0;i<a.length();i++)list.add(a.getLong(i));
    }
    void restore(String data){
        try{JSONArray j=new JSONArray(data);read(j.getJSONArray(0),queue);read(j.getJSONArray(1),miss);read(j.getJSONArray(2),seen);pos=j.getInt(3);completed=j.getBoolean(4);}
        catch(JSONException e){throw new IllegalStateException(e);}
    }
    void persist(){getWritableDatabase().execSQL("REPLACE INTO rounds VALUES(1,?)",new Object[]{snapshot()});}
    void start(List<Long> ids,int n,boolean reset){
        ArrayList<Long> order=Card.draw(ids,n,queue);
        if(reset)seen.clear();
        queue.clear();queue.addAll(order);pos=0;completed=false;miss.clear();persist();
    }
    boolean active(){return pos<queue.size();}
    void change(Card c,boolean remove,boolean good){
        SQLiteDatabase db=getWritableDatabase();String prior=snapshot();long now=System.currentTimeMillis();
        try{
            db.beginTransaction();
            try{
                if(remove){
                    db.delete("cards","id="+c.id,null);
                    db.delete("draft","card="+c.id,null);
                    int i=queue.indexOf(c.id);
                    if(i>=pos)queue.remove(i);
                    seen.remove(c.id);
                }else{
                    db.execSQL("UPDATE cards SET at=?,known=? WHERE id=?",new Object[]{now,good?1:0,c.id});
                    seen.add(c.id);if(!good)miss.add(c.id);pos++;
                }
                if(!active())completed=pos>0;
                persist();db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }catch(RuntimeException e){restore(prior);throw e;}
        if(remove)cards.remove(c.id);else{c.at=now;c.known=good;}
    }
}
