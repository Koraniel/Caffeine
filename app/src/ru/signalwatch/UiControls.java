package ru.signalwatch;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import static android.view.Gravity.*;

// Shared controls for the dashboard and the independent lock-screen alarm.
abstract class UiControls extends Activity {
    abstract String t(String ru,String en);
    static final int ink=0xff1a120f,cream=0xfffff1dd,gold=0xffedc184,muted=0xffd1bca8,line=0xff68503b,
        surface=0xff211712,grey=0xffcbb2a1,divider=0xff533b2a,brown=0xff432f22,red=0xffff9985,thin=0xff38291f;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    int floorDp(float v){return (int)(v*getResources().getDisplayMetrics().density);}
    int border(){return Math.max(1,(int)getResources().getDisplayMetrics().density);}
    int scaled(float v){return Math.round(android.util.TypedValue.applyDimension(2,v,getResources().getDisplayMetrics()));}
    void tap(View v,Runnable r){
        if(r==null)return;
        v.setOnClickListener(x->r.run());v.setFocusable(true);
        if(v instanceof LinearLayout||v instanceof TextView||v instanceof ImageView){
            v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x40ffce95),null,
                    bg(Color.WHITE,v instanceof ImageView?30:14)));
        }
    }
    GradientDrawable bg(int color,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    <T extends View>T add(ViewGroup p,T v,int w,int h){
        p.addView(v,w<0?w:dp(w),h<0?h:dp(h));return v;
    }
    <T extends View>T put(ViewGroup p,T v){return add(p,v,-1,-2);}
    void gap(LinearLayout p,int d){add(p,new Space(this),p.getOrientation()==0?d:1,p.getOrientation()==0?1:d);}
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
    TextView h2(String text){
        TextView v=lines(txt(text,21,cream,true),25.2f);v.setLetterSpacing(-.65f/21);return v;
    }
    TextView center(TextView v){v.setGravity(CENTER);return v;}
    TextView note(LinearLayout l,String value){
        if(l.getChildCount()>0)gap(l,11);TextView v=small(l,value);v.setTranslationY(-dp(.8f));return v;
    }
    TextView button(String str,int style,Runnable action){
        TextView v=center(txt(str,15,style==1?0xff241612:style==2?red:gold,true));
        v.setBackground(bg(style==1?gold:style==2?0xff522921:style==3?0:brown,15));pad(v,14,11);
        v.setMinimumHeight(floorDp(46));tap(v,action);return v;
    }
    void btn(LinearLayout p,String str,int style,Runnable a){if(p.getChildCount()>0)gap(p,11);put(p,button(str,style,a));}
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

    EditText wordPuzzle(LinearLayout body,String sample){
        note(body,t("В том же порядке, через пробел. Регистр не важен.","Type the words in order, separated by spaces. Capitalization does not matter."));
        gap(body,11);put(body,lines(txt(sample,26,gold,true),36.4f)).setLetterSpacing(-.5f/26);gap(body,11);
        EditText answer=field(body,"",t("Ваш ответ","Your answer"),false,600);
        answer.setRawInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        return answer;
    }
    void mathPuzzle(LinearLayout body,int solved,boolean mistake,java.util.function.Consumer<Boolean> choose){
        var random=java.util.concurrent.ThreadLocalRandom.current();
        int a=random.nextInt(3,10),b=random.nextInt(4,10),c=random.nextInt(11,40),pos=random.nextInt(4);
        body.removeAllViews();
        note(body,(mistake?t("Ошибка, начнём сначала. ","Try again from the start. "):"")+t("Верно ","Correct ")+solved+" / 3");
        gap(body,11);put(body,lines(txt(a+" × "+b+" + "+c,29,cream,true),34.8f)).setLetterSpacing(-1.25f/29);
        for(int i=0;i<4;i++){
            boolean ok=i==pos;
            btn(body,""+(a*b+c+(i-pos)*3),0,()->choose.accept(ok));
        }
    }
}
