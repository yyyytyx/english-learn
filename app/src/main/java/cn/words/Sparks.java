package cn.words;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.os.SystemClock;
import java.util.Random;

final class Sparks extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int sound,count;
    final float density;
    final long began=SystemClock.uptimeMillis();
    final float[][] points;
    Sparks(Context context,int sound,boolean small){
        super(context);this.sound=sound;
        Random r=new Random();density=getResources().getDisplayMetrics().density;
        count=small?7:r.nextInt(8)==0?22:15;
        paint.setColor(new int[]{0xff39ac61,0xff308fea,0xff16b9bf,0xff42accf,0xff638fde,0xff9cb542,0xffff923e,0xff83bedf,0xff38b9dc,0xffd385df}[sound]);
        points=new float[count][5];
        for(float[] a:points){a[0]=r.nextFloat()*.5f+.22f;a[1]=density*(16+r.nextFloat()*47);a[2]=density*(42+r.nextFloat()*83);a[3]=density*(4+r.nextFloat()*4);a[4]=600+r.nextInt(360);}
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    protected void onDraw(Canvas canvas){
        long elapsed=SystemClock.uptimeMillis()-began;
        for(int i=0;i<count;i++){
            float[] a=points[i];float t=elapsed/a[4];if(t>=1)continue;
            float x=density*19+a[1]*(float)Math.sin(t*2.6);
            float y=a[0]*getHeight()-a[2]*t;
            if(sound<6||sound==7)y+=density*105*t*t;
            float size=a[3]*(1-.5f*t);
            paint.setAlpha((int)(255*Math.sin(Math.PI*t)));
            canvas.save();canvas.translate(i%2==0?x:getWidth()-x,y);canvas.rotate(220*t+i*18);
            if(sound==0||sound==5||sound==9)canvas.drawOval(-size*.6f,-size,size*.6f,size,paint);
            else canvas.drawCircle(0,0,size,paint);
            canvas.restore();
        }
        if(elapsed<960)postInvalidateOnAnimation();
        else post(()->{if(getParent() instanceof ViewGroup)((ViewGroup)getParent()).removeView(this);});
    }
}
