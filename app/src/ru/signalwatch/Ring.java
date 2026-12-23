package ru.signalwatch;
import java.util.*;
import android.view.*;
import android.widget.*;
import static ru.signalwatch.Tick.*;

public class Ring extends Screen {
    static boolean showing;
    protected void onResume(){showing=true;super.onResume();}
    protected void onPause(){showing=false;super.onPause();}
    int shown=-1,correct,kind;
    long cycle;
    LinearLayout puzzleBody;
    String route;
    void refresh(){
        String target=getIntent().getStringExtra("route");
        if(target==null)target=Chats.sounding(this);
        if(target==null){finish();return;}
        if(!target.equals(route)){route=target;shown=-1;prefs=Chats.get(this,route);}
        int phase=prefs.getInt("phase",0);
        if(phase==0||prefs.getInt("quiet",0)==phase||prefs.getLong("ends",Long.MAX_VALUE)<=System.currentTimeMillis()){finish();return;}
        if(shown==phase&&cycle==prefs.getLong("id",0))return;
        if(shown>0&&cycle==prefs.getLong("id",0)&&phase>plan(prefs).times.length&&kind==plan(prefs).kind(phase)){
            shown=phase;return;
        }
        cycle=prefs.getLong("id",0);shown=phase;correct=0;
        Plan plan=plan(prefs);kind=plan.kind(phase);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        boolean locked=getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
        String label=locked?Texts.pick(this,"Важное сообщение","Important message"):Chats.TEST.equals(route)?Texts.pick(this,"Проверка сигнала","Test alarm"):Chats.display(prefs);
        String caption=Texts.pick(this,"Сигнал ","Alert ")+phase+"   ·   "+plan.minute(phase)+(prefs.getBoolean("test",false)?Texts.pick(this," сек"," sec"):Texts.pick(this," мин"," min"));
        if(ClockSeries.isClock(route)){
            label=locked?Texts.pick(this,"Будильник","Alarm"):prefs.getString("title","Caffeine");
            caption=prefs.getBoolean("countdown",false)?Texts.pick(this,"Время вышло","Time is up"):"";
        }
        String tip=kind==0?Texts.pick(this,"Заглушить сигнал","Silence this alert"):kind==1?Texts.pick(this,"Дальше — три примера","Next — three math problems"):Texts.pick(this,"Дальше — ввод слов","Next — enter words");
        if(route.startsWith(ClockEvents.ROUTE+"-")){
            tip=kind==0?Texts.pick(this,"Свайп глушит только этот сигнал","Swipe silences this ring only"):tip;
            caption=Texts.pick(this,"Остановить повторы в Caffeine","Stop repeats in Caffeine");
        }
        if(!locked&& !Lab.active(this))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        WakeFace face=new WakeFace(this,label,caption,tip,()->{
            if(!valid()){refresh();return;}
            if(kind==0){mute();return;}
            setContentView(sc);
            column.removeAllViews();
            sc.scrollTo(0,0);
            put(column,h2(t(kind==1?"Решите примеры":"Введите слова",kind==1?"Solve the problems":"Enter the words")));
            gap(column,14);
            puzzleBody=put(column,new LinearLayout(this));
            puzzleBody.setOrientation(LinearLayout.VERTICAL);
            if(kind==1)problem(false);else words();
        });
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xff1a120f);
        root.setOnApplyWindowInsetsListener((v,w)->{
            android.graphics.Insets x=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(x.left,x.top,x.right,x.bottom);return w;
        });
        root.addView(face);setContentView(root);
    }
    protected void onNewIntent(android.content.Intent i){super.onNewIntent(i);setIntent(i);refresh();}
    boolean valid(){return cycle==prefs.getLong("id",0)&&shown==prefs.getInt("phase",0);}
    void mute(){
        if(!valid()){refresh();return;}
        if(!plan(prefs).has(shown+1))clear(this,route,"");
        else{
            prefs.edit().remove("until").putInt("quiet",shown).apply();
            Chats.version++;Sound.changed();
        }
        getIntent().removeExtra("route");refresh();
    }
    void words(){
        String target="";
        try(java.io.InputStream in=getAssets().open("words.txt")){
            String[] banks=new String(in.readAllBytes(),"UTF-8").split("\n");
            List<String> list=Arrays.asList(banks[p(this).getInt("language",0)].trim().split(" "));
            Collections.shuffle(list);
            target=String.join(" ",list.subList(0,p(this).getInt("words",3)));
        }catch(Exception e){target="кофе";}
        final String sample=target;
        EditText answer=wordPuzzle(puzzleBody,sample);
        Runnable check=()->{
            if(Plan.wordsMatch(sample,answer.getText().toString()))mute();
            else answer.setError(t("Проверьте слова и порядок","Check the words and their order"));
        };
        gap(column,18);
        View rule=new View(this);rule.setBackgroundColor(divider);column.addView(rule,-1,border());
        gap(column,12);put(column,button(t("Проверить","Check"),1,check));
        done(answer,check);focus(answer);
    }
    void problem(boolean mistake){
        mathPuzzle(puzzleBody,correct,mistake,ok->{
            if(!valid()){refresh();return;}
            if(!ok){correct=0;problem(true);}
            else if(++correct==3)mute();
            else problem(false);
        });
    }
}
