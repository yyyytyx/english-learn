package cn.words;

import android.graphics.Bitmap;
import android.os.Handler;
import android.util.LruCache;
import android.widget.ImageView;
import java.util.concurrent.*;

final class Photos {
    interface Result {void accept(Bitmap bitmap);}
    private final Store store;
    private final Handler ui;
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,20,TimeUnit.SECONDS,
        new LinkedBlockingQueue<>());
    private final LruCache<Long,Bitmap> cache=new LruCache<Long,Bitmap>(
        (int)Math.min(Runtime.getRuntime().maxMemory()/12,12*1024*1024)){
        protected int sizeOf(Long id,Bitmap bitmap){return bitmap.getAllocationByteCount();}
    };
    private volatile int version;
    Photos(Store store,Handler ui){this.store=store;this.ui=ui;}
    void clear(){version++;worker.getQueue().clear();cache.evictAll();}
    void close(){clear();worker.execute(store::close);worker.shutdown();}
    void request(Card card,boolean thumb,ImageView owner,Result result){
        long key=thumb?card.id:-card.id;
        int now=version;
        Object old=owner.getTag();if(old instanceof Runnable)worker.remove((Runnable)old);
        Bitmap hit=cache.get(key);
        if(hit!=null){owner.setTag(null);result.accept(hit);return;}
        Runnable task=new Runnable(){
            public void run(){
                if(now!=version)return;
                Bitmap decoded=cache.get(key);
                if(decoded==null)try{
                    byte[] data=store.photo(card);
                    if(data!=null)decoded=MainActivity.decode(data,thumb?112:1600);
                }catch(RuntimeException|OutOfMemoryError ignored){}
                Bitmap bitmap=decoded;
                ui.post(()->{
                    if(now!=version)return;
                    if(bitmap!=null)cache.put(key,bitmap);
                    if(owner.getTag()==this)result.accept(bitmap);
                });
            }
        };
        owner.setTag(task);worker.execute(task);
    }
}
