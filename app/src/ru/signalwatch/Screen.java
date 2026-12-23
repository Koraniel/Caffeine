package ru.signalwatch;
import android.app.*;
import android.widget.*;
import android.graphics.drawable.*;
import android.graphics.*;
import android.view.*;
import android.os.*;
import android.content.*;
import static ru.signalwatch.Tick.*;

abstract class Screen extends UiControls {
    String t(String ru,String en){return Texts.pick(this,ru,en);}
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
    protected void onCreate(Bundle b){
        super.onCreate(b);edge(this);
        prefs=p(this);
        sc=new ScrollView(this);
        sc.setBackgroundColor(surface);
        sc.setOnApplyWindowInsetsListener((v,w)->{
            Insets x=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(x.left,x.top,x.right,x.bottom);return w;
        });
        column=new LinearLayout(this);column.setOrientation(1);column.setPadding(dp(18),dp(18),dp(18),dp(16));
        sc.addView(column);setContentView(sc);
    }
    Handler handler=new Handler(Looper.getMainLooper());
    Runnable pulse=new Runnable(){public void run(){refresh();handler.postDelayed(this,500);}};
    protected void onResume(){super.onResume();pulse.run();}
    protected void onPause(){handler.removeCallbacks(pulse);super.onPause();}
    abstract void refresh();
}
