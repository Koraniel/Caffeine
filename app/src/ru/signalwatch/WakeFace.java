package ru.signalwatch;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

final class WakeFace extends View {
    final Runnable accept;
    static final int[] ART={R.drawable.foam0,R.drawable.foam1,R.drawable.foam2};
    int current=-1;
    Bitmap cup;
    final RectF rect=new RectF();
    final String name,caption,tip;
    final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    final float density;
    final int cream=0xfffff2d9, orange=0xffedc184;
    float trackStart,trackEnd,cy,r,drag,x0;
    boolean sliding,done;
    WakeFace(Context c,String name,String caption,String tip,Runnable accept){
        super(c);this.name=name;this.caption=caption;this.tip=tip;this.accept=accept;
        density=getResources().getDisplayMetrics().density;
        setContentDescription(name+". "+caption+". "+tip+Texts.pick(getContext(),". Проведите вправо",". Swipe right"));
        setClickable(true);setFocusable(true);
    }
    void paint(int color){pen.setStyle(Paint.Style.FILL);pen.setColor(color);}
    void label(Canvas c,String text,float x,float y,float size,int color,boolean bold){
        paint(color);pen.setTextAlign(Paint.Align.CENTER);
        pen.setTypeface(Typeface.create(bold?"serif":"sans-serif",Typeface.NORMAL));
        pen.setTextSize(size);
        float max=getWidth()*.87f;
        if(pen.measureText(text)>max){
            int end=pen.breakText(text,true,max-pen.measureText("…"),null);
            text=text.substring(0,end)+"…";
        }
        c.drawText(text,x,y,pen);
    }
    protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        float u=Math.min(w/390f,h/700f),x=w/2f;
        if(u<=0)return;
        c.drawColor(0xff1a120f);
        int selected=Foam.now();
        if(current!=selected){
            cup=BitmapFactory.decodeResource(getResources(),ART[selected]);
            current=selected;
        }
        paint(0xff735338);pen.setStrokeWidth(u);
        c.drawLine(x-162*u,h*.064f,x-75*u,h*.064f,pen);
        c.drawLine(x+75*u,h*.064f,x+162*u,h*.064f,pen);
        label(c,"Caffeine",x,h*.078f,31*u,orange,true);
        label(c,caption,x,h*.15f,15*u,orange,false);
        boolean is24=Texts.is24(getContext());
        String clock=java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern(is24?"HH:mm":"h:mm a",Locale.US));
        label(c,clock,x,h*.286f,(is24?96:69)*u,cream,true);
        rect.set(x-145*u,h*.485f-116*u,x+145*u,h*.485f+116*u);
        pen.setFilterBitmap(true);
        c.drawBitmap(cup,null,rect,pen);
        label(c,name,x,h*.731f,28*u,cream,true);
        r=32*u;trackStart=x-124*u;trackEnd=x+124*u;cy=h*.85f;
        paint(0xff38281e);c.drawRoundRect(trackStart-r-5*u,cy-r-5*u,trackEnd+r+5*u,cy+r+5*u,40*u,40*u,pen);
        label(c,Texts.pick(getContext(),"Смахни вправо","Swipe right"),x+22*u,cy+6*u,16*u,cream,false);
        float knob=trackStart+drag*(trackEnd-trackStart);
        paint(orange);c.drawCircle(knob,cy,r,pen);
        pen.setColor(0xff241612);pen.setStrokeWidth(3*u);
        c.drawLine(knob-10*u,cy,knob+10*u,cy,pen);
        c.drawLine(knob+2*u,cy-8*u,knob+10*u,cy,pen);c.drawLine(knob+2*u,cy+8*u,knob+10*u,cy,pen);
        label(c,tip,x,h*.952f,14*u,0xffcbb2a1,false);
        postInvalidateDelayed(1000);
    }
    public boolean performClick(){
        super.performClick();
        if(!done){done=true;accept.run();}
        return true;
    }
    public boolean onTouchEvent(MotionEvent e){
        if(done)return true;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                sliding=Math.abs(e.getY()-cy)<r*1.8&&e.getX()<trackStart+2*r;
                x0=e.getX();return true;
            case MotionEvent.ACTION_MOVE:
                if(sliding){drag=Math.max(0,Math.min(1,(e.getX()-x0)/(trackEnd-trackStart)));invalidate();}break;
            case MotionEvent.ACTION_UP:
                if(sliding&&e.getX()-x0>=(trackEnd-trackStart)*.72f){performClick();return true;}
            case MotionEvent.ACTION_CANCEL:sliding=false;drag=0;invalidate();break;
        }
        return true;
    }
}
