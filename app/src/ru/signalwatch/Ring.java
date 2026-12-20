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
    Random random=new Random();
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
        String tip=kind==0?Texts.pick(this,"Заглушить сигнал","Silence this alert"):kind==1?Texts.pick(this,"Дальше — три примера","Next — three math problems"):Texts.pick(this,"Дальше — ввод слов","Next — enter words");
        if(!locked&& !Lab.active(this))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        WakeFace face=new WakeFace(this,label,caption,tip,()->{
            if(!valid()){refresh();return;}
            if(kind==0){mute();return;}
            setContentView(sc);
            column.removeAllViews();
            line("CAFFEINE    /    "+caption,15,mint);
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
        line(Texts.pick(this,"Введите слова","Enter the words"),28,white);
        line(Texts.pick(this,"В том же порядке, через пробел. Регистр не важен.","Type the words in order, separated by spaces. Capitalization does not matter."),16,gray);
        String target="";
        try(java.io.InputStream in=getAssets().open("words.txt")){
            String[] banks=new String(in.readAllBytes(),"UTF-8").split("\n");
            List<String> list=Arrays.asList(banks[p(this).getInt("language",0)].trim().split(" "));
            Collections.shuffle(list);
            target=String.join(" ",list.subList(0,p(this).getInt("words",3)));
        }catch(Exception e){target="кофе";}
        final String sample=target;
        line(sample,25,mint);
        EditText answer=new EditText(this);
        answer.setTextColor(white);answer.setHintTextColor(gray);answer.setHint(Texts.pick(this,"Ваш ответ","Your answer"));
        answer.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        answer.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        column.addView(answer);
        Runnable check=()->{if(Plan.wordsMatch(sample,answer.getText().toString()))mute();else answer.setError(Texts.pick(this,"Проверьте слова и порядок","Check the words and their order"));};
        button(Texts.pick(this,"Проверить","Check"),true,check);
        answer.setOnEditorActionListener((v,id,e)->{check.run();return true;});
        answer.requestFocus();
        answer.post(()->getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(answer,0));
    }
    void problem(boolean mistake){
        while(column.getChildCount()>1)column.removeViewAt(1);
        line(Texts.pick(this,"Решите примеры","Solve the problems"),26,white);
        line((mistake?Texts.pick(this,"Попробуйте снова.  ","Try again.  "):"")+Texts.pick(this,"Верно  ","Correct  ")+correct+" / 3",16,gray);
        int a=3+random.nextInt(7),b=4+random.nextInt(6),c=11+random.nextInt(29);
        line(a+" × "+b+" + "+c,38,mint);
        int answer=a*b+c,slot=random.nextInt(4);
        for(int j=0;j<4;j++){
            int choice=answer+(j-slot)*3;
            button(""+choice,false,()->{
                if(!valid()){refresh();return;}
                if(choice!=answer){correct=0;problem(true);}
                else if(++correct==3)mute();
                else problem(false);
            });
        }
    }
}
