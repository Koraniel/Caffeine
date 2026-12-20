package ru.signalwatch;
import android.app.*;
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
    static final int ink=0xff1a120f,cream=0xfffff1dd,gold=0xffedc184,muted=0xffd1bca8,line=0xff68503b,
        surface=0xff211712,grey=0xffcbb2a1,divider=0xff533b2a,dark=0xff2f211a,brown=0xff432f22,red=0xffff9985,thin=0xff38291f;
    static final int[] mugs={mug0,mug1,mug2,mug3,mug4,mug5,mug6,mug7,mug8,mug9};
    final ArrayDeque<Panel> stack=new ArrayDeque<>();
    FrameLayout root;
    LinearLayout page;
    ScrollView scroll;
    boolean settings;
    int width,screenH;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    int floorDp(float v){return (int)(v*getResources().getDisplayMetrics().density);}
    int border(){return Math.max(1,(int)getResources().getDisplayMetrics().density);}
    int gutter(){return width<=360?12:18;}
    int scaled(float v){return Math.round(android.util.TypedValue.applyDimension(2,v,getResources().getDisplayMetrics()));}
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
    void tap(View v,Runnable r){
        if(r!=null){v.setOnClickListener(x->r.run());v.setFocusable(true);}
    }
    GradientDrawable bg(int color,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    GradientDrawable card(){
        GradientDrawable d=bg(dark,17);d.setStroke(border(),0xff4c3c2e);return d;
    }
    LinearLayout cardBody(LinearLayout parent){
        LinearLayout body=put(parent,col());body.setBackground(card());
        body.setPadding(dp(15)+border(),border(),dp(15)+border(),border());return body;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);
        l.setGravity(horizontal?CENTER_VERTICAL:CENTER_HORIZONTAL);return l;
    }
    LinearLayout row(){return box(true);}
    LinearLayout col(){return box(false);}
    <T extends View>T add(ViewGroup p,T v,int w,int h){
        p.addView(v,w<0?w:dp(w),h<0?h:dp(h));return v;
    }
    <T extends View>T put(ViewGroup p,T v){return add(p,v,-1,-2);}
    <T extends View>T flex(LinearLayout p,T v){
        boolean h=p.getOrientation()==0;
        p.addView(v,new LinearLayout.LayoutParams(h?0:-1,h?-2:0,1));return v;
    }
    void space(LinearLayout container,int pixels){
        container.addView(new Space(this),1,pixels);
    }
    void gap(LinearLayout p,int d){add(p,new Space(this),p.getOrientation()==0?d:1,p.getOrientation()==0?1:d);}
    void rule(LinearLayout p,int color){View v=new View(this);v.setBackgroundColor(color);p.addView(v,-1,border());}
    TextView txt(String str,float size,int color,boolean bold){
        TextView v=new TextView(this);v.setIncludeFontPadding(false);
        v.setTextColor(color);v.setTextSize(2,size);
        // Match the width of 3.11's small Roboto labels before measuring line wraps.
        if(!bold&&size>=13&&size<=15)v.setTextScaleX(1.016f);
        v.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        v.setText(str);
        v.setGravity(START|CENTER_VERTICAL);v.setLineSpacing(0,1);
        if(bold)v.setTypeface(Typeface.create(Typeface.SANS_SERIF,600,false));
        return v;
    }
    TextView lines(TextView v,float dp){
        int h=scaled(dp);
        v.setLineHeight(h); v.setMinimumHeight(h);
        int extra=Math.max(0,h-v.getPaint().getFontMetricsInt(null));
        v.setPadding(0,extra/2,0,extra-extra/2);
        return v;
    }
    TextView small(LinearLayout l,String text){
        TextView v=txt(text,13,grey,false);
        if(text.indexOf('↻')>=0)v.setFallbackLineSpacing(false);
        return put(l,lines(v,18.46f));
    }
    TextView copy(LinearLayout l,String text){return put(l,lines(txt(text,15,cream,false),21.3f));}
    TextView h3(String text){
        TextView v=lines(txt(text,16,cream,true),20);v.setLetterSpacing(-.15f/16);v.setTextScaleX(1.009f);return v;
    }
    TextView h2(String text){
        TextView v=lines(txt(text,21,cream,true),25.2f);v.setLetterSpacing(-.65f/21);return v;
    }
    TextView serif(String str,float size){
        TextView v=txt(str,size,cream,false);v.setTypeface(Typeface.SERIF);v.setLetterSpacing(-2f/size);return v;
    }
    TextView center(TextView v){v.setGravity(CENTER);return v;}
    TextView cut(TextView v){v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);return v;}
    TextView note(LinearLayout l,String value){
        if(l.getChildCount()>0)gap(l,11);TextView v=small(l,value);v.setTranslationY(-dp(.8f));return v;
    }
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
    TextView button(String str,int style,Runnable action){
        TextView v=center(txt(str,15,style==1?0xff241612:style==2?red:gold,true));
        v.setBackground(bg(style==1?gold:style==2?0xff522921:style==3?0:brown,15));pad(v,14,11);
        v.setMinimumHeight(floorDp(46));tap(v,action);return v;
    }
    void btn(LinearLayout p,String str,int style,Runnable a){if(p.getChildCount()>0)gap(p,11);put(p,button(str,style,a));}
    View toggle(boolean on,String label,Runnable action){
        View v=new View(this){
            final Paint pen=new Paint(3);
            protected void onDraw(Canvas c){
                float x=getWidth()/2f,y=getHeight()/2f;
                pen.setColor(on?gold:0xff776456);
                float w=dp(43)*.5f,h=dp(26)*.5f;c.drawRoundRect(x-w,y-h,x+w,y+h,h,h,pen);
                pen.setColor(on?0xff28190f:0xfff8e4ca);
                c.drawCircle(x+(on?1:-1)*dp(17)*.5f,y,dp(20)*.5f,pen);
            }
        };
        v.setTag("switch");v.setContentDescription(label);v.setStateDescription(on?t("Включено","On"):t("Выключено","Off"));tap(v,action);return v;
    }
    LinearLayout item(LinearLayout l,int res,String title,String hint,View right,Runnable action){
        boolean pref=l==preferencesList, scheduled=res==ic_calendar&&right!=null;
        LinearLayout r=put(l,row());int spacing=pref?dp(13):floorDp(14);
        r.setPadding(0,spacing,0,pref||right==null?spacing:dp(14));r.setMinimumHeight(dp(pref?66:58));
        if(res!=0){add(r,pic(res,21,gold),21,21);gap(r,12);}
        LinearLayout text=flex(r,col());
        put(text,h3(title));
        if(!hint.isEmpty()){gap(text,3);TextView sub=small(text,hint);sub.setTranslationY(-dp(.45f));if(pref||scheduled)sub.setTextColor(muted);}
        if(scheduled){gap(r,12);add(r,pic(ic_right,16,gold),16,16);}
        if(right!=null){
            gap(r,12);
            if("switch".equals(right.getTag()))add(r,right,54,44);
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
        item(l,0,title,hint,on?mark():null,a);
    }
    GradientDrawable inputBox(boolean focus){
        GradientDrawable d=bg(0xff221610,12);d.setStroke(focus?border()*2:border(),focus?0xffdb782e:0xff624832);return d;
    }
    EditText field(LinearLayout l,String value,String hint,boolean number,int max){
        EditText e=new EditText(this);e.setTextSize(2,number?17:16);e.setTextColor(cream);e.setHintTextColor(0xff757575);
        e.setHint(hint);e.setSingleLine();e.setImportantForAutofill(2);
        if(number)e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        StateListDrawable box=new StateListDrawable();
        box.addState(new int[]{android.R.attr.state_focused},inputBox(true));
        box.addState(new int[0],inputBox(false));e.setBackground(box);
        e.setIncludeFontPadding(false);e.setGravity(number?CENTER:START|CENTER_VERTICAL);
        pad(e,number?4:13,number?8:12);e.setMinimumHeight(floorDp(number?42:48.5f));e.setText(value);e.setSelection(value.length()>max?max:value.length());put(l,e);return e;
    }
    void focus(EditText e){e.requestFocus();e.post(()->getSystemService(InputMethodManager.class).showSoftInput(e,0));}
    void done(EditText e,Runnable r){e.setOnEditorActionListener((v,a,k)->{r.run();return true;});}
    void hide(){if(getCurrentFocus() instanceof EditText)getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);}
    class Panel {
        final String title;
        final LinearLayout body=col(),foot=row(),shell=col();
        final ScrollView area=new ScrollView(NativeBase.this);
        final FrameLayout mask=new FrameLayout(NativeBase.this);
        Runnable refresh;
        Panel(String title){
            this.title=title;
            mask.setBackgroundColor(0x9e100905);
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
            LinearLayout top=put(shell,row());top.setPadding(dp(18),floorDp(17)+border(),dp(18),dp(12));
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
    Panel sheet(String title){
        hide();if(!stack.isEmpty())root.removeView(stack.peek().mask);
        Panel p=new Panel(title);stack.push(p);root.addView(p.mask,-1,-1);return p;
    }
    void close(){hide();if(!stack.isEmpty())root.removeView(stack.peek().mask);stack.clear();}
    void up(){
        hide();if(stack.isEmpty())return;
        root.removeView(stack.pop().mask);
        if(!stack.isEmpty()){
            Panel p=stack.peek();root.addView(p.mask,-1,-1);if(p.refresh!=null)p.refresh.run();
        }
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
    Bitmap foam;
    int foamIndex=-1,sample=0;
    void clearFoam(){
        if(foam!=null){foam.recycle();foam=null;}
    }
    ImageView coffee(){
        ImageView v=new ImageView(this){
            final Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onSizeChanged(int w,int h,int oldW,int oldH){
                if(w<=0||h<=0)return;
                float radius=Math.min(w*.4f,h*.5f);
                shadow.setShader(new RadialGradient(w*.515f,h*.58f,radius*1.19f,
                        new int[]{0x55100800,0x45100800,0x00100800},new float[]{0,.72f,1},Shader.TileMode.CLAMP));
            }
            protected void onDraw(Canvas canvas){
                canvas.drawRect(-getWidth()*.15f,0,getWidth()*1.15f,getHeight()*1.25f,shadow);
                super.onDraw(canvas);
            }
        };
        int size=settings?4:dp(width-40)>1100||!has("bot")?1:2;
        if(foam==null||foamIndex!=n("foam")||size!=sample){
            clearFoam();foamIndex=n("foam");sample=size;
            BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=sample;
            foam=BitmapFactory.decodeResource(getResources(),WakeFace.ART[foamIndex],opt);
        }
        v.setImageBitmap(foam);
        return v;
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
        e.setInputType(129);focus(e);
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
