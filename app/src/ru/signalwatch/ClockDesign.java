package ru.signalwatch;
import android.content.*;
import android.graphics.*;
import android.view.View;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** One seed per visit. The sample stays stable through tab switches and redraws. */
final class ClockDesign {
    static SharedPreferences store(Context c){return c.getSharedPreferences("clock",0);}
    static boolean random(Context c){return store(c).getBoolean("random",true);}
    static void setRandom(Context c,boolean enabled){store(c).edit().putBoolean("random",enabled).apply();}
    static void enter(Context c,boolean resume){
        SharedPreferences p=store(c);
        if(!p.contains("design")||random(c)&&!resume)
            p.edit().putLong("design",new Random().nextLong()).apply();
    }
    final int cup,coffee,foam,face,art;
    final boolean pale;
    // The visible page owns the composed image. Hands and progress belong to the View.
    private Bitmap background;
    ClockDesign(long seed,int slot){
        ArrayList<Integer> pool=new ArrayList<>();
        for(int i=0;i<10;i++)pool.add(i);
        Collections.shuffle(pool,new Random(seed));
        cup=pool.get(slot%10);
        Random r=new Random(seed+(slot+1)*0x9e3779b97f4a7c15L);
        coffee=r.nextInt(8);foam=r.nextInt(5);face=r.nextInt(10);art=r.nextInt(12);
        pale=coffee==5||coffee==7;
    }
    static final int[] radii={58,64,61,70,71,65,76,56,70,66};
    static final int[] cx={0,0,0,-6,9,0,-14,0,-13,0},cy={0,0,0,4,4,0,0,0,5,0};
    static final float[][] colors={{1,.995f,.96f},{1,.875f,.85f},{1,1.02f,1.066f},{.92f,1,.84f},{1,.94f,.77f}};
    private void layer(Context c,Canvas canvas,Paint paint,String file,int pixels,RectF box) throws IOException {
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inSampleSize=Integer.highestOneBit(Math.max(1,pixels/(int)Math.max(1,box.width())));
        try(InputStream stream=c.getAssets().open("clock/"+file)){
            Bitmap b=BitmapFactory.decodeStream(stream,null,o);
            if(b==null)throw new IOException(file);
            canvas.drawBitmap(b,null,box,paint);b.recycle();
        }
    }
    float span(boolean small){
        if(small)return 284;
        // Reserve room on both sides of the liquid centre, including the handle.
        return new int[]{222,248,224,236,260,254,266,228,252,232}[cup];
    }
    Bitmap compose(Context c,int size,boolean small) throws IOException {
        float scale=size/span(small),r=radii[cup]*scale,mid=size*.5f;
        Bitmap out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(out);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        canvas.translate(mid,mid);
        layer(c,canvas,paint,"cup"+cup+".webp",1184,new RectF((-148-cx[cup])*scale,(-122-cy[cup])*scale,(148-cx[cup])*scale,(122-cy[cup])*scale));
        RectF disk=new RectF(-r,-r,r,r);
        int save=canvas.saveLayer(disk,null);
        canvas.drawCircle(0,0,r,paint);
        paint.setBlendMode(BlendMode.SRC_IN);
        layer(c,canvas,paint,"brew-"+coffee+".jpg",960,disk);
        paint.setBlendMode(null);canvas.restoreToCount(save);
        layer(c,canvas,paint,(pale?"dark":"light")+face+".webp",640,disk);
        float[] m=colors[foam];
        paint.setColorFilter(new ColorMatrixColorFilter(new float[]{m[0],0,0,0,0,0,m[1],0,0,0,0,0,m[2],0,0,0,0,0,1,0}));
        layer(c,canvas,paint,"art-"+art+".webp",640,new RectF(-.31f*r,.022f*r,.31f*r,.642f*r));
        return out;
    }

    static final class Dial extends View {
        static final ExecutorService loader=Executors.newSingleThreadExecutor();
        final ClockDesign design;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final boolean small;
        final int pixels;
        final Rect bounds=new Rect();
        Future<?> job;
        int generation;
        float hour,minute,progress=-1;
        Dial(Context c,ClockDesign design,boolean small,int pixels){
            super(c);this.small=small;this.design=design;this.pixels=pixels;
            pen.setStrokeCap(Paint.Cap.ROUND);
        }
        void time(int h,int m){hour=h%12*30+m*.5f;minute=m*6;invalidate();}
        void progress(float value){progress=Math.min(1,Math.max(0,value));invalidate();}
        protected void onSizeChanged(int w,int h,int oldW,int oldH){bounds.set(0,0,w,h);}
        protected void onAttachedToWindow(){super.onAttachedToWindow();load();}
        protected void onDetachedFromWindow(){
            generation++;if(job!=null)job.cancel(false);super.onDetachedFromWindow();
        }
        void load(){
            if(design.background!=null)return;
            if(job!=null)job.cancel(false);
            int ticket=++generation;
            Context app=getContext().getApplicationContext();
            job=loader.submit(()->{
                try{
                    Bitmap bitmap=design.compose(app,pixels,small);
                    app.getMainExecutor().execute(()->{if(generation==ticket){design.background=bitmap;invalidate();}else bitmap.recycle();});
                }catch(IOException e){android.util.Log.e("Clock","Missing layer",e);}
            });
        }
        void hand(Canvas c,float angle,float length,float width,int fill,int edge){
            c.save();c.rotate(angle);
            if(small){
                pen.setColor(edge);pen.setStrokeWidth(width+9);c.drawLine(0,2,0,-length,pen);
            }
            pen.setColor(fill);pen.setStrokeWidth(width);c.drawLine(0,2,0,-length,pen);
            c.restore();
        }
        protected void onDraw(Canvas c){
            Bitmap background=design.background;
            if(background==null)return;
            c.drawBitmap(background,null,bounds,pen);
            float radius=getWidth()*radii[design.cup]/design.span(small);
            c.translate(getWidth()/2f,getHeight()/2f);c.scale(radius/50,radius/50);
            int fill=design.pale?0xff271006:0xfffffbde,edge=design.pale?0xfffff3d8:0xff240c02;
            if(progress<0){
                hand(c,hour,small?24:21,small?8:4.1f,fill,edge);
                hand(c,minute,small?36:32,small?5:2.6f,fill,edge);
            }else{
                pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(3);pen.setColor(fill);
                c.drawArc(-47,-47,47,47,-90,360*progress,false,pen);
                pen.setStyle(Paint.Style.FILL);hand(c,360*progress,34,3,fill,edge);
            }
            pen.setColor(small?edge:fill);c.drawCircle(0,0,small?6:3.6f,pen);
            pen.setColor(0xffffbd68);c.drawCircle(0,0,small?3:2,pen);
        }
    }
}
