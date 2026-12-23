package ru.signalwatch;
import android.app.*;
import android.animation.*;
import android.view.animation.PathInterpolator;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import java.util.*;
import org.json.*;
import static android.view.Gravity.*;
import static android.view.ViewGroup.LayoutParams.*;
import static ru.signalwatch.R.drawable.*;
abstract class NativeBase extends Dashboard {
    static final int[] mugs={mug0,mug1,mug2,mug3,mug4,mug5,mug6,mug7,mug8,mug9};
    final ArrayDeque<Panel> stack=new ArrayDeque<>();
    FrameLayout root;
    LinearLayout page;
    ScrollView scroll;
    int pageIndex;
    int width,screenH;
    int gutter(){return width<=360?12:18;}
    String t(String ru,String en){return pick(ru,en);}
    String s(String key){return data.optString(key);}
    boolean has(String key){return data.optBoolean(key);}
    int n(String key){return data.optInt(key);}
    ArrayList<JSONObject> list(String key){
        JSONArray a=data.optJSONArray(key);
        ArrayList<JSONObject> r=new ArrayList<>();
        if(a!=null)for(int i=0;i<a.length();i++)r.add(a.optJSONObject(i));
        return r;
    }
    JSONObject find(String key){
        for(JSONObject c:list("chats"))if(key.equals(c.optString("key")))return c;
        return null;
    }
    String name(JSONObject c){
        String a=c.optString("alias");return a.isEmpty()?c.optString("name").split("  ·  ")[0]:a;
    }
    static final PathInterpolator easeOut=new PathInterpolator(.2f,0,.12f,1);
    static final float MOTION_SPEED=1.5f;
    static int motionMs(int baseMs){return Math.round(baseMs/MOTION_SPEED);}
    static final ArgbEvaluator colors=new ArgbEvaluator();
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);
        l.setGravity(horizontal?CENTER_VERTICAL:CENTER_HORIZONTAL);return l;
    }
    LinearLayout row(){return box(true);}
    LinearLayout col(){return box(false);}
    <T extends View>T flex(LinearLayout p,T v){
        boolean h=p.getOrientation()==0;
        p.addView(v,new LinearLayout.LayoutParams(h?0:-1,h?-2:0,1));return v;
    }
    void space(LinearLayout container,int pixels){
        container.addView(new Space(this),1,pixels);
    }
    void rule(LinearLayout p,int color){View v=new View(this);v.setBackgroundColor(color);p.addView(v,-1,border());}
    TextView copy(LinearLayout l,String text){return put(l,lines(txt(text,15,cream,false),21.3f));}
    TextView h3(String text){
        TextView v=lines(txt(text,16,cream,true),20);v.setLetterSpacing(-.15f/16);v.setTextScaleX(1.009f);return v;
    }
    TextView serif(String str,float size){
        TextView v=txt(str,size,cream,false);v.setTypeface(Typeface.SERIF);v.setLetterSpacing(-2f/size);return v;
    }
    TextView cut(TextView v){v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);return v;}
    ImageView pic(int res,int size,int color){
        ImageView v=new ImageView(this);v.setImageResource(res);
        if(color!=0)v.setColorFilter(color);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);return v;
    }
    ImageView icon(LinearLayout l,int res,int size,int area,int color,String label,Runnable click){
        ImageView v=add(l,pic(res,size,color),area,area);
        int a=dp((area-size)/2f);v.setPadding(a,a,a,a);
        v.setContentDescription(label);tap(v,click);return v;
    }
    // Commands rebuild their form synchronously. Find the replacement switch
    // by child indices, since labels can be shared by several alarms or chats.
    private class Switch extends View {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean enabled;
        float value;
        Switch(boolean on,String label,Runnable action){
            super(NativeBase.this);enabled=on;value=on?1:0;
            setContentDescription(label);setStateDescription(on?t("Включено","On"):t("Выключено","Off"));
            tap(this,()->{
                ArrayDeque<Integer> path=new ArrayDeque<>();
                View anchor=this;
                while(anchor!=root&&anchor.getParent() instanceof ViewGroup parent){
                    path.push(parent.indexOfChild(anchor));anchor=parent;
                }
                action.run();
                while(!path.isEmpty()&&anchor instanceof ViewGroup parent)anchor=parent.getChildAt(path.pop());
                if(anchor instanceof Switch next&&next.enabled!=enabled)next.slide(value);
            });
        }
        void slide(float start){
            if(!ValueAnimator.areAnimatorsEnabled())return;
            ValueAnimator slide=ValueAnimator.ofFloat(start,value);
            slide.setDuration(motionMs(200));slide.setInterpolator(easeOut);
            slide.addUpdateListener(a->{value=(float)a.getAnimatedValue();invalidate();});
            slide.start();
        }
        protected void onDraw(Canvas c){
            float x=getWidth()/2f,y=getHeight()/2f;
            pen.setColor((int)colors.evaluate(value,0xff776456,gold));
            float w=dp(43)*.5f,h=dp(26)*.5f;c.drawRoundRect(x-w,y-h,x+w,y+h,h,h,pen);
            pen.setColor((int)colors.evaluate(value,0xfff8e4ca,0xff28190f));
            c.drawCircle(x+(value-.5f)*dp(17),y,dp(20)*.5f,pen);
        }
    }
    View toggle(boolean on,String label,Runnable action){return new Switch(on,label,action);}
    LinearLayout item(LinearLayout l,int res,String title,String hint,View right,Runnable action){
        boolean pref=l==preferencesList, scheduled=res==ic_calendar&&right!=null;
        LinearLayout r=put(l,row());int spacing=pref?dp(13):floorDp(14);
        r.setMinimumHeight(dp(pref?66:58));
        if(res!=0){add(r,pic(res,21,gold),21,21);gap(r,12);}
        LinearLayout text=flex(r,col());
        // Keep the switch's full touch target without adding text padding to its height.
        if(pref&&right instanceof Switch)text.setPadding(0,spacing,0,spacing);
        else r.setPadding(0,spacing,0,pref||right==null?spacing:dp(14));
        put(text,h3(title));
        if(!hint.isEmpty()){gap(text,3);TextView sub=small(text,hint);sub.setTranslationY(-dp(.45f));if(pref||scheduled)sub.setTextColor(muted);}
        if(scheduled){gap(r,12);add(r,pic(ic_right,16,gold),16,16);}
        if(right!=null){
            gap(r,12);
            if(right instanceof Switch)add(r,right,54,44);
            else if(right instanceof TextView||right instanceof LinearLayout)add(r,right,-2,-2);
            else if(right.getTag() instanceof Integer size)add(r,right,size,size);
            else add(r,right,44,44);
        }else if(action!=null){gap(r,12);add(r,pic(ic_right,18,gold),18,18);}
        tap(r,action);return r;
    }
    LinearLayout preferencesList;
    void option(LinearLayout l,int res,String title,String hint,Runnable action){
        item(l,res,title,hint,null,action);rule(l,l==preferencesList?thin:divider);
    }
    ImageView mark(){ImageView v=pic(ic_check,21,gold);v.setTag(21);return v;}
    void check(LinearLayout l,String title,String hint,boolean on,Runnable a){
        if(l.getChildCount()>0)rule(l,thin);
        ImageView tick=mark();
        tick.setVisibility(on?View.VISIBLE:View.INVISIBLE);
        item(l,0,title,hint,tick,a).setSelected(on);
    }
    void hide(){if(getCurrentFocus() instanceof EditText)getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);}
    class Panel {
        final String title;
        final LinearLayout body=col(),foot=row(),shell=col();
        final ScrollView area=new ScrollView(NativeBase.this);
        final Panel previous=stack.peek();
        final PanelMask mask=new PanelMask();
        class PanelMask extends FrameLayout {
            final int slop=ViewConfiguration.get(NativeBase.this).getScaledTouchSlop();
            float startX,startY;
            boolean candidate,dragging;
            VelocityTracker speed;
            PanelMask(){super(NativeBase.this);}
            public boolean dispatchTouchEvent(MotionEvent e){
                if(stack.peek()!=Panel.this)return true;
                boolean handled=super.dispatchTouchEvent(e);
                if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)resetTouch();
                return handled;
            }
            void resetTouch(){
                candidate=dragging=false;
                if(speed!=null){speed.recycle();speed=null;}
            }
            protected void onDetachedFromWindow(){resetTouch();super.onDetachedFromWindow();}
            public boolean onInterceptTouchEvent(MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        resetTouch();
                        startX=e.getX();startY=e.getY();
                        float y=startY-shell.getY();
                        // The header always works. A scrolled list keeps the entire
                        // gesture, even if it reaches the beginning halfway through.
                        candidate=y>=0&&(y<area.getTop()||y>=area.getBottom()||!area.canScrollVertically(-1));
                        if(candidate){
                            speed=VelocityTracker.obtain();speed.addMovement(e);
                        }
                        break;
                    case MotionEvent.ACTION_POINTER_DOWN: candidate=false;break;
                    case MotionEvent.ACTION_MOVE:
                        if(!candidate)break;
                        speed.addMovement(e);
                        float dy=e.getY()-startY,dx=Math.abs(e.getX()-startX);
                        if(dy>slop&&dy>dx*1.2f){
                            finishPanelMotion();
                            dragging=true;
                            revealPrevious();
                            follow(e);
                            return true;
                        }
                        if(dy< -slop||dx>slop)candidate=false;
                        break;
                }
                return false;
            }
            void follow(MotionEvent e){
                float distance=Math.max(0,e.getY()-startY-slop);
                positionPanel(Panel.this,previous,1-Math.min(1,distance/Math.max(1,shell.getHeight())));
            }
            public boolean onTouchEvent(MotionEvent e){
                if(!dragging)return super.onTouchEvent(e);
                speed.addMovement(e);
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_MOVE: follow(e);break;
                    case MotionEvent.ACTION_UP:
                        follow(e);speed.computeCurrentVelocity(1000);
                        float vy=speed.getYVelocity(),distance=shell.getTranslationY();
                        boolean far=distance>=Math.min(dp(156),shell.getHeight()*.32f);
                        boolean flick=vy>dp(750)&&distance>dp(22);
                        release(flick||far&&vy> -dp(550));
                        break;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL: release(false);break;
                }
                return true;
            }
            void release(boolean dismiss){
                resetTouch();
                if(dismiss)up();
                else animatePanel(Panel.this,previous,true,visiblePart());
            }
        }
        float visiblePart(){return Math.max(0,1-shell.getTranslationY()/Math.max(1,shell.getHeight()));}
        void revealPrevious(){
            if(previous!=null&&previous.mask.getParent()==null)
                root.addView(previous.mask,root.indexOfChild(mask),new FrameLayout.LayoutParams(-1,-1));
        }
        Runnable refresh;
        Panel(String title){
            this.title=title;
            mask.setBackgroundColor(0xff100905);mask.getBackground().setAlpha(158);
            mask.addOnLayoutChangeListener((v,x,y,w,h,ox,oy,ow,oh)->{
                int top=Math.round((h-y)*.04f);
                if(v.getPaddingTop()!=top)v.post(()->v.setPadding(0,top,0,0));
            });tap(mask,()->up());
            shell.setClickable(true);
            GradientDrawable back=bg(surface,0);float r=dp(27);
            back.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            GradientDrawable edge=bg(0xff654835,0);edge.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            LayerDrawable layers=new LayerDrawable(new Drawable[]{edge,back});
            layers.setLayerInset(1,0,border(),0,0);shell.setBackground(layers);
            FrameLayout.LayoutParams layout=new FrameLayout.LayoutParams(-1,-2,BOTTOM);
            mask.addView(shell,layout);
            gap(shell,7);
            add(shell,new View(NativeBase.this),32,3).setBackground(bg(0xff866952,2));
            LinearLayout top=put(shell,row());top.setPadding(dp(18),floorDp(17)+border()-dp(7)-dp(3),dp(18),dp(12));
            if(!stack.isEmpty()){icon(top,ic_back,21,42,gold,t("Назад","Back"),()->up());gap(top,6);}
            flex(top,h2(title));gap(top,6);
            icon(top,ic_close,21,42,gold,t("Закрыть","Close"),()->close()).setBackground(bg(brown,21));
            area.addView(body,-1,-2);area.setVerticalScrollBarEnabled(false);
            shell.addView(area,new LinearLayout.LayoutParams(-1,-2,1));
            put(shell,foot);body.setPadding(dp(gutter()),floorDp(2),dp(gutter()),dp(18));
        }
        TextView action(String title,int style,Runnable a){
            if(foot.getChildCount()>0)gap(foot,10);
            else{
                View border=new View(NativeBase.this);border.setBackgroundColor(divider);
                shell.addView(border,shell.indexOfChild(foot),new LinearLayout.LayoutParams(-1,border()));
                foot.setPadding(dp(18),dp(12),dp(18),dp(16)-Math.max(0,dp(46)-floorDp(46)));
            }
            return flex(foot,button(title,style,a));
        }
        void ok(String label,Runnable a){action(label,1,a);}
    }
    private ValueAnimator panelMotion;
    void finishPanelMotion(){
        if(panelMotion!=null)panelMotion.end();
        Panel p=stack.peek();
        if(p!=null&&p.mask.dragging){
            p.mask.resetTouch();
            completePanel(p,p.previous,true);
        }
    }
    // The front panel moves over the previous step. Keep a single dim layer
    // throughout the transition, even when the keyboard resizes the window.
    private void positionPanel(Panel front,Panel behind,float visible){
        int height=front.shell.getHeight();
        front.shell.setTranslationY((1-visible)*(height==0?dp(screenH):height));
        front.mask.getBackground().setAlpha(behind==null?Math.round(158*visible):0);
        if(behind!=null&&height>0)
            behind.shell.setTranslationY(visible*Math.max(dp(20),behind.shell.getHeight()-height+dp(26)));
    }
    private void completePanel(Panel front,Panel behind,boolean opening){
        Panel removed=opening?behind:front;
        if(removed!=null)root.removeView(removed.mask);
        front.mask.getBackground().setAlpha(158);
        front.shell.setTranslationY(0);
        if(behind!=null)behind.shell.setTranslationY(0);
    }
    private void animatePanel(Panel front,Panel behind,boolean opening,float start){
        float end=opening?1:0;
        if(!ValueAnimator.areAnimatorsEnabled()||start==end){
            completePanel(front,behind,opening);
            return;
        }
        ValueAnimator motion=ValueAnimator.ofFloat(start,end);
        panelMotion=motion;
        motion.setDuration(motionMs(Math.round(100+(opening?200:120)*Math.abs(end-start))));
        motion.setInterpolator(opening||start<1?easeOut:new PathInterpolator(.4f,0,.8f,.5f));
        motion.addUpdateListener(a->positionPanel(front,behind,(float)a.getAnimatedValue()));
        motion.addListener(new AnimatorListenerAdapter(){
            public void onAnimationEnd(Animator a){
                panelMotion=null;
                completePanel(front,behind,opening);
            }
        });
        motion.start();
    }
    Panel sheet(String title){
        hide();finishPanelMotion();
        Panel behind=stack.peek(),p=new Panel(title);
        stack.push(p);root.addView(p.mask,-1,-1);
        animatePanel(p,behind,true,0);
        return p;
    }
    void close(){
        hide();finishPanelMotion();
        Panel current=stack.peek();stack.clear();
        if(current!=null)animatePanel(current,null,false,1);
    }
    void up(){
        hide();finishPanelMotion();
        if(stack.isEmpty())return;
        Panel front=stack.pop(),behind=stack.peek();
        front.revealPrevious();
        animatePanel(front,behind,false,front.visiblePart());
        if(behind!=null&&behind.refresh!=null)behind.refresh.run();
    }
    void ask(String title,String msg,String confirm,Runnable yes){
        Panel p=sheet(title);copy(p.body,msg);
        p.action(t("Отмена","Cancel"),0,()->up());p.action(confirm,2,()->{close();yes.run();});
    }
    ImageView face(JSONObject c,int index,int size,int color){
        ImageView v=pic(mugs[index],size,0);v.setBackground(bg(color,size));
        if(c!=null&&has("importPhotos")&&!c.optBoolean("fixed")&&!c.optString("photo").isEmpty()){
            String key=c.optString("key");
            Bitmap b=BitmapFactory.decodeFile(PhotoStore.file(this,key).getPath());
            if(b!=null){
                // Software rendering cannot rely on View.setClipToOutline for a photo.
                Drawable photo=new Drawable(){
                    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
                    protected void onBoundsChange(Rect bounds){
                        super.onBoundsChange(bounds);
                        BitmapShader shader=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                        float scale=Math.max(bounds.width()/(float)b.getWidth(),bounds.height()/(float)b.getHeight());
                        Matrix m=new Matrix();m.setScale(scale,scale);
                        m.postTranslate(bounds.exactCenterX()-b.getWidth()*scale/2,bounds.exactCenterY()-b.getHeight()*scale/2);
                        shader.setLocalMatrix(m);paint.setShader(shader);
                    }
                    public void setAlpha(int alpha){paint.setAlpha(alpha);}
                    public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
                    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
                    public void draw(Canvas c){
                        Rect r=getBounds();c.drawCircle(r.exactCenterX(),r.exactCenterY(),Math.min(r.width(),r.height())*.5f,paint);
                    }
                };
                v.setScaleType(ImageView.ScaleType.FIT_XY);v.setImageDrawable(photo);
            }
        }
        v.setClipToOutline(true);return v;
    }
    private final CoffeeArt coffeeArt=new CoffeeArt();
    View coffee(){
        int design=n("foam");
        View cup=new View(this){
            final Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onSizeChanged(int w,int h,int oldW,int oldH){
                if(w<=0||h<=0)return;
                float radius=Math.min(w*.4f,h*.5f);
                shadow.setShader(new RadialGradient(w*.515f,h*.58f,radius*1.19f,
                        new int[]{0x55100800,0x45100800,0x00100800},new float[]{0,.72f,1},Shader.TileMode.CLAMP));
            }
            protected void onDraw(Canvas canvas){
                int w=getWidth(),h=getHeight();
                canvas.drawRect(-w*.15f,0,w*1.15f,h*1.25f,shadow);
                coffeeArt.draw(canvas,getResources(),design,w*.5f,h*.5f,w,h);
            }
        };
        cup.setTag("coffee");return cup;
    }
    protected void onCreate(Bundle b){
        super.onCreate(b);
        WindowMetrics metrics=getWindowManager().getCurrentWindowMetrics();
        Insets system=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        float density=getResources().getDisplayMetrics().density;
        screenH=Math.round((metrics.getBounds().height()-system.top-system.bottom)/density);
        width=Math.round((metrics.getBounds().width()-system.left-system.right)/density);
        root=new FrameLayout(this);root.setBackgroundColor(ink);
        root.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return w;
        });
        setContentView(root);
    }
    void token(){
        Panel p=sheet(t("Подключить Telegram","Connect Telegram"));
        EditText e=field(p.body,"",t("Токен от @BotFather","Token from @BotFather"),false,180);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setSaveEnabled(false);
        focus(e);
        Runnable paste=()->{
            e.requestFocus();
            e.selectAll();
            if(!e.onTextContextMenuItem(android.R.id.pasteAsPlainText)||e.length()==0){
                toast(t("Скопируйте токен и повторите вставку","Copy the token and try pasting again"));
            }else{
                e.setError(null);e.setSelection(e.length());
            }
        };
        btn(p.body,t("Вставить из буфера","Paste from clipboard"),0,paste);
        e.setOnKeyListener((v,code,event)->{
            if(code!=KeyEvent.KEYCODE_V||!(event.isCtrlPressed()||event.isMetaPressed()))return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)paste.run();
            return true;
        });
        Runnable submit=()->{
            String v=e.getText().toString().trim();
            if(!v.matches("[0-9]{5,20}:[a-zA-Z0-9_-]{25,100}")){e.setError(t("Проверьте токен","Check the token"));return;}
            try{
                if(!prefs.edit().putString("botKey",Vault.seal(v.getBytes())).commit())throw new java.io.IOException();
                e.setText("");close();connect();sync(true);
            }catch(Exception ex){toast(t("Не удалось сохранить токен","Could not save token"));}
        };
        done(e,submit);p.ok(t("Подключить","Connect"),submit);
    }
}
