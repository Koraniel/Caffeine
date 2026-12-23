package ru.signalwatch;

import android.content.res.Resources;
import android.graphics.*;

// The cup is drawn on a 200 × 160 grid. The milk surface occupies a 106-unit disc.
final class CoffeeArt {
    private static final int DARK=0xff151210, TRIM=0xffb89258;
    private static final int[] LATTE={R.drawable.latte_moon,R.drawable.latte_sun,R.drawable.latte_kitten};
    private BitmapShader surface;
    private int surfaceId,surfaceSize;
    private final Shader lightRoast=new LinearGradient(-7,-2,8,3,0xffa86031,0xff70351a,Shader.TileMode.CLAMP);
    private final Shader darkRoast=new LinearGradient(-5,-8,6,9,0xff8f4c29,0xff592a18,Shader.TileMode.CLAMP);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Path path=new Path();
    private final Shader saucer=glaze(77), rim=glaze(71), cup=glaze(61);
    private final Path handle=new Path();
    private final Shader handleGlaze=new LinearGradient(0,-10,0,11,
        new int[]{0xff281b15,0xff45362d,0xff9a8976,0xff604e43,0xff45362d,0xff281b15,0xff110c09},
        new float[]{0,.09f,.24f,.39f,.65f,.92f,1},Shader.TileMode.CLAMP);
    private final Shader handleShade=new LinearGradient(-2,0,36,0,
        new int[]{0xca110c09,0x30110c09,0x00110c09,0x08110c09,0xa0110c09},
        new float[]{0,.22f,.52f,.79f,1},Shader.TileMode.CLAMP);
    private final Shader handleEdge=new LinearGradient(0,0,37,0,
        new int[]{0xff110c09,0xff281b15,0xff45362d,0xff110c09},
        new float[]{0,.34f,.78f,1},Shader.TileMode.CLAMP);
    CoffeeArt(){
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        handle.moveTo(-6,-17);
        handle.cubicTo(5,-7,10,-8,21,-10);
        handle.cubicTo(30,-11.6f,36,-7,36,-.5f);
        handle.cubicTo(36,6,30,10.5f,21,9);
        handle.cubicTo(11,7.3f,5,7,-6,17);
        handle.close();
    }
    private static Shader glaze(float radius){
        return new RadialGradient(100-.2f*radius,80-.3f*radius,1.3f*radius,
            new int[]{0xff665344,DARK,0xff665344,DARK,TRIM},
            new float[]{0,.69f,.88f,.98f,1},Shader.TileMode.CLAMP);
    }
    private Paint fill(int color){
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(color);return paint;
    }
    private Shader latte(Resources resources,int design,float pixels){
        int id=LATTE[design];
        if(surface!=null&&surfaceId==id&&surfaceSize>=Math.min(960,pixels))return surface;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=pixels<=480?2:1;
        Bitmap coffee=BitmapFactory.decodeResource(resources,id,options);
        surfaceId=id;
        surfaceSize=coffee.getWidth();
        surface=new BitmapShader(coffee,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        Matrix placement=new Matrix();
        placement.setScale(106f/surfaceSize,106f/surfaceSize);
        placement.postTranslate(47,27);
        surface.setLocalMatrix(placement);
        return surface;
    }
    private void disc(Canvas c,float radius,Shader shader){
        fill(Color.WHITE).setShader(shader);
        c.drawCircle(100,80,radius,paint);
    }
    void draw(Canvas c,Resources resources,int design,float cx,float cy,float width,float height){
        float scale=Math.min(width/200f,height/160f);
        if(scale<=0)return;
        c.save();
        c.translate(cx,cy);c.scale(scale,scale);c.translate(-100,-80);
        disc(c,77,saucer);
        c.drawCircle(100,80,74,fill(TRIM));
        c.drawCircle(100,80,73,fill(DARK));
        disc(c,71,rim);
        c.drawCircle(100,80,67,fill(DARK));
        c.drawCircle(102,84,64,fill(0x70180900));
        drawHandle(c);
        disc(c,61,cup);
        c.drawCircle(100,80,57,fill(TRIM));
        c.drawCircle(100,80,56,fill(0xfffff4db));
        paint.setFilterBitmap(true);
        disc(c,53,latte(resources,design,106*scale));
        bean(c,23,43,38,.86f,lightRoast);
        bean(c,16,64,-12,.76f,darkRoast);
        c.restore();
    }
    private void drawHandle(Canvas c){
        // Top view of the bridge. Its flared foot sits behind the cup rim.
        c.save();c.translate(100,80);c.rotate(35);c.translate(61,0);c.scale(61f/82,61f/82);
        c.save();c.translate(3.8f,5);c.drawPath(handle,fill(0x33090201));
        c.translate(-.8f,-1);c.drawPath(handle,fill(0x66090201));
        c.translate(-1.8f,-2.4f);fill(Color.WHITE).setShader(handleEdge);c.drawPath(handle,paint);
        c.restore();
        paint.setShader(handleGlaze);c.drawPath(handle,paint);
        paint.setShader(handleShade);c.drawPath(handle,paint);

        // Reflections follow both edges of the curved glaze.
        path.rewind();path.moveTo(0,-11);path.cubicTo(11,-5,17,-9.3f,25,-9);
        path.quadTo(31,-8.7f,33,-5);path.quadTo(28,-7.7f,21,-6.6f);
        path.cubicTo(9,-4.8f,5,-6,0,-11);c.drawPath(path,fill(0x4affe9cb));
        path.rewind();path.moveTo(13,-6.6f);path.quadTo(24,-9.1f,28,-7.5f);
        path.cubicTo(22,-8,18,-6.2f,13,-6.6f);c.drawPath(path,fill(0xb8ffe9cb));
        path.rewind();path.moveTo(33,-6);path.cubicTo(37,0,32,9,23,8);
        path.cubicTo(29,8,38,7,33,-6);c.drawPath(path,fill(0x57110c09));
        path.rewind();path.moveTo(31,-6);path.quadTo(35,-3,34,0);
        path.quadTo(33,-4,31,-6);c.drawPath(path,fill(0x75ffe9cb));
        path.rewind();path.moveTo(1,9.5f);path.quadTo(7,5,21,7.8f);
        path.quadTo(29,9,33,5);path.cubicTo(28,10.8f,22,8.7f,16,8);
        path.quadTo(7,6.8f,1,9.5f);c.drawPath(path,fill(0x7a9a8976));
        c.restore();
    }
    private void bean(Canvas c,int x,int y,int angle,float size,Shader roast){
        c.save();c.translate(x,y);c.rotate(angle);c.scale(size,size);
        path.rewind();path.moveTo(.6f,-12.7f);
        path.cubicTo(-10,-13,-11.6f,11.8f,-.6f,12.7f);
        path.cubicTo(9.8f,13.3f,12,-12,.6f,-12.7f);
        c.save();c.translate(1,1.3f);c.drawPath(path,fill(0x53180600));c.restore();
        fill(Color.WHITE).setShader(roast);c.drawPath(path,paint);
        path.rewind();path.moveTo(.6f,-12.6f);
        path.cubicTo(-7,-3.4f,5.7f,3.6f,-.6f,12.6f);
        path.cubicTo(8.1f,3,-4.1f,-3,.6f,-12.6f);
        c.drawPath(path,fill(roast==lightRoast?0xffebb675:0xffd9965d));
        path.rewind();path.moveTo(-6.5f,-1);
        path.quadTo(-6.2f,-8,-2.7f,-9.4f);path.quadTo(-5,-6.5f,-6.5f,-1);
        c.drawPath(path,fill(0x6affcd8c));
        c.restore();
    }
}
