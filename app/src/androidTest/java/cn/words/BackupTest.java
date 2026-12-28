package cn.words;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import java.util.*;
import java.io.*;

public class BackupTest extends Instrumentation {
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    private void check(boolean ok){if(!ok)throw new AssertionError();}
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            runChecks();out.putString("backup","PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable e){
            out.putString("backup",android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,out);
        }
    }
    void runChecks()throws Exception{
        Context c=getTargetContext();
        check(new File(c.getFilesDir(),"ci-fixture").delete());
        SharedPreferences p=c.getSharedPreferences("ming",0);
        p.edit().putInt("theme",2).putBoolean("sound",false).commit();
        Store source=new Store(c);source.initialize();
        check(source.cards.size()==10000);
        Card first=source.cards.get(1L);
        String raw=source.full(first).raw;
        byte[] photo=source.photo(first);
        check(photo!=null);
        source.getWritableDatabase().execSQL("UPDATE cards SET star=1 WHERE id=1");
        source.getWritableDatabase().execSQL("REPLACE INTO draft VALUES(1,1,?,?)",new Object[]{"单词：draft",photo});
        source.getWritableDatabase().execSQL("UPDATE cards SET example=1 WHERE id=9999");
        long second=source.queue.get(source.pos);
        source.change(source.cards.get(second),false,false);
        long next=source.queue.get(source.pos);
        File file=new File(c.getCacheDir(),"roundtrip.zip");
        try(FileOutputStream stream=new FileOutputStream(file)){Backup.write(source,p,stream);}
        Backup.Summary preview=Backup.read(new FileInputStream(file),null,null);
        check(preview.personal==9999&&preview.examples==1&&preview.photos==101&&preview.draft&&preview.stars==1);
        source.getWritableDatabase().execSQL("UPDATE cards SET raw='sentinel' WHERE id=1");
        p.edit().putInt("theme",0).putBoolean("sound",true).commit();
        try(RandomAccessFile f=new RandomAccessFile(file,"rw")){
            long at=f.length()/3;
            f.seek(at);int original=f.read();
            f.seek(at);f.write(original^255);
            boolean failed=false;
            try{Backup.read(new FileInputStream(file),source.getWritableDatabase(),preview);}catch(Exception e){failed=true;}
            check(failed);
            f.seek(at);f.write(original);
        }
        try(Cursor row=source.getReadableDatabase().rawQuery("SELECT raw FROM cards WHERE id=1",null)){
            check(row.moveToFirst()&&row.getString(0).equals("sentinel"));
        }
        Backup.read(new FileInputStream(file),source.getWritableDatabase(),preview);
        source.close();
        Store copy=new Store(c);copy.initialize();
        Card recovered=copy.cards.get(1L);
        check(copy.cards.size()==10000&&recovered.star&&raw.equals(copy.full(recovered).raw));
        check(Arrays.equals(photo,copy.photo(recovered)));
        check(copy.pos==2&&copy.queue.get(copy.pos)==next&&copy.miss.contains(second));
        check(p.getInt("theme",-1)==2&&!p.getBoolean("sound",true));
        try(Cursor row=copy.getReadableDatabase().rawQuery("SELECT raw,photo FROM draft",null)){
            check(row.moveToFirst()&&row.getString(0).equals("单词：draft")&&Arrays.equals(photo,row.getBlob(1)));
        }
        copy.close();file.delete();
    }
}
