package ru.signalwatch;
import android.app.*;
import android.widget.*;
import android.graphics.drawable.*;
import android.graphics.*;
import android.view.*;
import android.os.*;
import android.content.*;
import static ru.signalwatch.Tick.*;

abstract class Screen extends Activity {
    static final int ink=0xff1a120f,mint=0xffedc184,white=0xfff2f6fa,gray=0xffcfc4b9,panel=0xff38281e;
    LinearLayout column;
    ScrollView sc;
    SharedPreferences prefs;
    static void edge(Activity activity){
        Window w=activity.getWindow();
        w.setDecorFitsSystemWindows(false);
        w.setNavigationBarContrastEnforced(false);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.getDecorView();
        WindowInsetsController controller=w.getInsetsController();
        if(controller!=null)controller.setSystemBarsAppearance(0,
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS|WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
    }
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    protected void onCreate(Bundle b){
        super.onCreate(b);edge(this);
        prefs=p(this);
        sc=new ScrollView(this);
        sc.setBackgroundColor(ink);
        sc.setOnApplyWindowInsetsListener((v,w)->{
            Insets x=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(x.left,x.top,x.right,x.bottom);return w;
        });
        column=new LinearLayout(this);column.setOrientation(1);column.setPadding(dp(22),dp(26),dp(22),dp(44));
        sc.addView(column);setContentView(sc);
    }
    TextView line(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,dp(7),0,dp(7));t.setLineSpacing(0,1.12f);
        if(size>=22)t.setTypeface(Typeface.DEFAULT_BOLD);
        column.addView(t);return t;
    }
    void section(String s){line("\n"+s,13,mint).setLetterSpacing(.10f);}
    void button(String s,boolean primary,Runnable click){
        TextView v=line(s,17,primary?ink:white);
        GradientDrawable bg=new GradientDrawable();bg.setColor(primary?mint:panel);bg.setCornerRadius(dp(16));
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33777777),bg,null));
        v.setPadding(dp(16),dp(16),dp(16),dp(16));
        ((LinearLayout.LayoutParams)v.getLayoutParams()).topMargin=dp(8);
        v.setOnClickListener(x->click.run());
    }
    Handler handler=new Handler(Looper.getMainLooper());
    Runnable pulse=new Runnable(){public void run(){refresh();handler.postDelayed(this,500);}};
    protected void onResume(){super.onResume();pulse.run();}
    protected void onPause(){handler.removeCallbacks(pulse);super.onPause();}
    abstract void refresh();
}
