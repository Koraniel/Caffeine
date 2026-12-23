package ru.signalwatch;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.ScrollView;

/** Only keep a second page alive for the duration of a horizontal transition. */
final class SwipeTabs extends FrameLayout {
    // Chats, alarms, timer, stopwatch, world, settings. Only the bottom
    // navigation groups the four clock routes into a single tab.
    static final int CHATS=0, ALARMS=1, SETTINGS=5;
    static int route(int tab,int mode){return tab==0?CHATS:tab==2?SETTINGS:ALARMS+mode;}
    static int tab(int route){return route==CHATS?0:route==SETTINGS?2:1;}

    private final Main host;
    private final ScrollView[] pages=new ScrollView[SETTINGS+1];
    private final View[] cups=new View[SETTINGS+1];
    private int other=-1;
    private final Rect large=new Rect(),small=new Rect(),headerBounds=new Rect();
    private final int slop,fling;
    private int current;
    private float downX,downY,position;
    private boolean vertical,dragging;
    private VelocityTracker velocity;
    private ValueAnimator animation;

    SwipeTabs(Main host,int selected,ScrollView initial){
        super(host);
        this.host=host;
        current=selected;
        position=selected;
        slop=ViewConfiguration.get(host).getScaledTouchSlop();
        fling=host.dp(550);
        attach(current,initial);
    }
    private void attach(int index,ScrollView page){
        pages[index]=page;
        cups[index]=page.findViewWithTag("coffee");

        addView(page,-1,-1);
    }
    boolean moving(){return getChildCount()==2;}
    private void prepare(int target){
        if(moving()&&other==target)return;
        if(moving()){
            detach(other);position=current;
            pages[current].setTranslationY(0);
        }
        other=target;
        attach(other,host.contentPage(other));
        cups[current].setVisibility(INVISIBLE);
        cups[other].setVisibility(INVISIBLE);
        host.heartbeat();
    }
    private void detach(int i){
        removeView(pages[i]);pages[i]=null;cups[i]=null;
    }
    private ClockPage.ClockBar clockBar(int route){
        return ((ClockPage.ClockBody)pages[route].getTag()).bar;
    }
    private int hiddenHeader(){
        View bar=clockBar(current);
        headerBounds.set(0,0,bar.getWidth(),bar.getHeight());
        pages[current].offsetDescendantRectToMyCoords(bar,headerBounds);
        return Math.min(pages[current].getScrollY(),headerBounds.bottom+host.border());
    }
    private void move(float fraction){
        float t=Math.max(0,Math.min(1,(fraction-current)/(other-current)));
        position=current+t*(other-current);
        int sign=Integer.signum(other-current);
        pages[current].setTranslationX(-sign*t*getWidth());
        pages[other].setTranslationX(sign*(1-t)*getWidth());
        if(current==0||other==0){
            int i=current==0?other:current;
            float remaining=current==0?1-t:t;
            pages[i].setTranslationY(cups[0].getLayoutParams().height*remaining*remaining);
        }
        if(tab(current)==1&&tab(other)==1){
            // The visible header changes halfway through the gesture.
            // Both copies use the same fractional position, including on rollback.
            clockBar(current).position(position-ALARMS);
            clockBar(other).position(position-ALARMS);
            int hidden=hiddenHeader();
            pages[current].setTranslationY(Math.round(hidden*t));
            pages[other].setTranslationY(-Math.round(hidden*(1-t)));
        }
        host.tintTabs(tab(current)+t*(tab(other)-tab(current)));
        invalidate();
    }
    private void bounds(int index,Rect out){
        View cup=cups[index];
        out.set(0,0,cup.getWidth(),cup.getHeight());
        pages[index].offsetDescendantRectToMyCoords(cup,out);
        out.offset(0,-pages[index].getScrollY());
        // A page may have been scrolled several screens away from the header.
        if(out.bottom<0)out.offsetTo(out.left,-out.height());
    }
    @Override protected void dispatchDraw(Canvas c){
        if(!moving()){super.dispatchDraw(c);return;}
        // Keep the header shared, even when leaving a partially scrolled list.
        if(tab(current)==1&&tab(other)==1){
            float progress=(position-current)/(other-current);
            int route=progress<.5f?current:other;
            ScrollView header=pages[route];
            View bar=clockBar(route);
            int offset=Math.round(hiddenHeader()*(1-progress));
            headerBounds.set(0,0,bar.getWidth(),bar.getHeight());
            header.offsetDescendantRectToMyCoords(bar,headerBounds);
            int split=Math.max(0,headerBounds.bottom+host.border()-offset); // Include the divider under the tabs.
            int top=c.save();
            c.clipRect(0,0,getWidth(),split);
            c.translate(0,header.getScrollY()-offset);
            header.draw(c);
            c.restoreToCount(top);
            int body=c.save();
            c.clipRect(0,split,getWidth(),getHeight());
            super.dispatchDraw(c);
            c.restoreToCount(body);
        }else super.dispatchDraw(c);
        bounds(current,large);bounds(other,small);
        if(large.isEmpty()||small.isEmpty())return;
        float t=(position-current)/(other-current), rise=current==0?1-(1-t)*(1-t):other==0?t*t:t;
        float x=large.exactCenterX()+(small.exactCenterX()-large.exactCenterX())*t;
        float y=large.exactCenterY()+(small.exactCenterY()-large.exactCenterY())*rise;
        float w=large.width()+(small.width()-large.width())*rise;
        float h=large.height()+(small.height()-large.height())*rise;
        int save=c.save();
        c.translate(x,y);
        float scale=Math.min(w*.8f,h)/Math.min(large.width()*.8f,large.height());
        c.scale(scale,scale);
        c.translate(-large.width()*.5f,-large.height()*.5f);
        cups[current].draw(c);
        c.restoreToCount(save);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        if(animation!=null)return true;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                downX=e.getX();downY=e.getY();vertical=false;
                recycle();
                velocity=VelocityTracker.obtain();velocity.addMovement(e);
                break;
            case MotionEvent.ACTION_POINTER_DOWN: vertical=true;break;
            case MotionEvent.ACTION_MOVE:
                if(vertical||velocity==null)break;
                velocity.addMovement(e);
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>slop&&Math.abs(dx)>1.25f*Math.abs(dy)){
                    int target=current+(dx>0?-1:1);
                    if(target<CHATS||target>SETTINGS){vertical=true;break;}
                    dragging=true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    prepare(target);move(current-dx/getWidth());
                    return true;
                }
                if(Math.abs(dy)>slop)vertical=true;
                break;
            case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP: recycle();break;
        }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!dragging)return true;
        velocity.addMovement(e);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_MOVE: move(current+(downX-e.getX())/getWidth());break;
            case MotionEvent.ACTION_UP:
                velocity.computeCurrentVelocity(1000);
                float vx=velocity.getXVelocity();
                int next=Math.abs(vx)>fling?(vx*(other-current)<0?other:current):Math.abs(position-current)>.33f?other:current;
                select(next);break;
            case MotionEvent.ACTION_POINTER_DOWN:case MotionEvent.ACTION_CANCEL: select(current);break;
        }
        return true;
    }
    private void recycle(){
        if(velocity!=null){velocity.recycle();velocity=null;}
    }
    private void stop(){
        recycle();dragging=false;
        if(animation!=null){animation.removeAllListeners();animation.cancel();animation=null;}
    }
    void select(int target){
        stop();
        if(!moving()&&current==target){pages[current].smoothScrollTo(0,0);return;}
        if(target!=current)prepare(target);
        float distance=Math.abs(position-target)/Math.abs(other-current);
        if(!ValueAnimator.areAnimatorsEnabled()||distance<.002f){finish(target);return;}
        animation=ValueAnimator.ofFloat(position,target);
        animation.setDuration(NativeBase.motionMs(110+Math.round(230*distance)));
        animation.setInterpolator(NativeBase.easeOut);
        animation.addUpdateListener(a->move((Float)a.getAnimatedValue()));
        animation.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){animation=null;finish(target);}
        });
        animation.start();
    }
    private void finish(int target){
        move(target);
        detach(target==current?other:current);
        current=target;other=-1;
        pages[target].setTranslationY(0);pages[target].setTranslationX(0);
        cups[target].setVisibility(VISIBLE);
        host.settled(target,pages[target]);
    }
    @Override protected void onDetachedFromWindow(){stop();super.onDetachedFromWindow();}
}
