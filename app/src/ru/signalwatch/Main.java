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
public final class Main extends ClockPage {
    final Map<TextView,Long> timers=new HashMap<>();
    int oldY;
    SwipeTabs tabs;
    boolean deferred,onboarding;
    final TextView[] names=new TextView[3], stars=new TextView[3];
    final ImageView[] icons=new ImageView[3];
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        if(saved!=null){pageIndex=saved.getInt("page");clockMode=saved.getInt("mode",0);oldY=saved.getInt("scroll");}
    }
    protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("page",pageIndex);b.putInt("mode",clockMode);
        b.putInt("scroll",scroll==null?oldY:scroll.getScrollY());
    }
    protected void onStart(){
        super.onStart();
        if(stack.isEmpty()&&ClockSeries.hasActive(this)){
            pageIndex=1;clockMode=0;
            if(scroll!=null)scroll.scrollTo(0,0);
            oldY=0;
        }
    }
    protected void onStop(){
        finishPanelMotion();super.onStop();
        if(stack.isEmpty()&&page!=null){
            tabs=null;deferred=false;clearNav();
            oldY=scroll.getScrollY();root.removeView(page);preferencesList=null;scroll=null;page=null;timers.clear();data=null;prev="";
        }
    }
    public void onBackPressed(){
        if(!stack.isEmpty())up();else if(tabs!=null&&tabs.moving())tabs.select(0);else if(pageIndex!=0)tab(false);else finish();
    }
    void close(){
        super.close();bgPanel=null;bgRefresh=null;
    }
    void up(){
        super.up();if(!stack.contains(bgPanel)){bgPanel=null;bgRefresh=null;}
    }
    void tab(boolean value){navigate(value?2:0);}
    void navigate(int tab){goTo(SwipeTabs.route(tab,0));}
    void openClock(int mode){goTo(SwipeTabs.route(1,mode));}
    private void goTo(int route){
        close();
        if(tabs!=null){tabs.select(route);return;}
        pageIndex=SwipeTabs.tab(route);
        if(pageIndex==1)clockMode=route-SwipeTabs.ALARMS;
        oldY=0;if(scroll!=null)scroll.scrollTo(0,0);changed(true);
    }
    void settled(int route,ScrollView selected){
        pageIndex=SwipeTabs.tab(route);scroll=selected;
        if(pageIndex==1)bindClock(selected);else releaseClock();
        if(pageIndex!=0)timers.clear();
        if(pageIndex!=2)preferencesList=null;
        if(deferred||(pageIndex==0&&onboarding)){deferred=false;changed(true);}
    }
    ScrollView contentPage(int route){
        int index=SwipeTabs.tab(route);
        boolean first=index==0&&onboarding;
        ScrollView sc=new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);sc.setFillViewport(first);
        LinearLayout content=col();sc.addView(content,-1,-2);
        int side=dp(first?Math.min(30,Math.max(18,width*.06f)):width<=360?13:20);
        content.setPadding(side,dp(first?8:13),side,first?dp(12):dp(26));
        if(first)welcome(content);else if(index==2)preferences(content);else if(index==1)sc.setTag(clocks(content,route-SwipeTabs.ALARMS));else dashboard(content);
        return sc;
    }
    void clearNav(){
        Arrays.fill(names,null);Arrays.fill(stars,null);Arrays.fill(icons,null);
    }
    void tintTabs(float position){
        for(int i=0;i<3;i++){
            float weight=Math.max(0,1-Math.abs(position-i));
            int color=(int)colors.evaluate(weight,grey,gold);
            icons[i].setColorFilter(color);
            names[i].setTextColor(color);
            names[i].setTypeface(Typeface.SERIF,weight>.5f?1:0);
            stars[i].setAlpha(weight);stars[i].setScaleX(weight);stars[i].setScaleY(weight);
            float offset=-(1-weight)*(stars[i].getMeasuredWidth()+dp(4))*.5f;
            icons[i].setTranslationX(offset);names[i].setTranslationX(offset);
        }
    }
    void heartbeat(){
        for(var entry:timers.entrySet()){
            long sec=Math.max(0,(entry.getValue()-System.currentTimeMillis()+999)/1000);
            entry.getKey().setText(two(sec/60)+":"+two(sec%60));
        }
        if(bgRefresh!=null&&stack.peek()==bgPanel)bgRefresh.run();
    }
    void changed(boolean force){
        if(tabs!=null&&tabs.moving()){deferred=true;return;}
        tabs=null;clearNav();
        int sy=scroll==null?oldY:scroll.getScrollY();
        timers.clear();preferencesList=null;
        if(page!=null)root.removeView(page);
        onboarding=!has("bot")&&list("chats").isEmpty()&&list("pending").isEmpty();
        boolean first=pageIndex==0&&onboarding;
        page=new LinearLayout(this){
            final Paint pen=new Paint();
            protected void onSizeChanged(int w,int h,int a,int b){
                if(w==0||h==0)return;
                RadialGradient g=new RadialGradient(first?w*.5f:w*.95f,(first?.34f:.13f)*h,w*(first?.438406f:.577707f),
                  first?new int[]{0xff6d3b19,0xff2a180f,0xff1b120f}:new int[]{0xff412b1b,ink},first?new float[]{0,36f/62f,1}:null,Shader.TileMode.CLAMP);
                Matrix m=new Matrix();m.setScale(1,(float)h/w*(first?.66f/.5f:.87f/.95f),0,(first?.34f:.13f)*h);g.setLocalMatrix(m);pen.setShader(g);
            }
            protected void onDraw(Canvas c){c.drawPaint(pen);}
        };
        page.setOrientation(1);page.setWillNotDraw(false);root.addView(page,0,new FrameLayout.LayoutParams(-1,-1));
        int route=SwipeTabs.route(pageIndex,clockMode);
        scroll=contentPage(route);
        if(first)flex(page,scroll);
        else tabs=flex(page,new SwipeTabs(this,route,scroll));
        if(!first){
            LinearLayout nav=put(page,col());pad(nav,6,0);rule(nav,0xff493326);
            LinearLayout r=put(nav,row());int margin=0;r.setPadding(margin,floorDp(6),margin,floorDp(10));
            for(int i=0;i<3;i++){
                int dest=i;boolean pref=i==2,active=pageIndex==i;int color=active?gold:grey;
                LinearLayout button=flex(r,row());button.setGravity(CENTER);button.setMinimumHeight(floorDp(42));
                stars[i]=add(button,txt("✦",12,gold,false),-2,-2);gap(button,4);
                stars[i].setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                icons[i]=add(button,pic(pref?ic_gear:i==1?ic_clock:ic_chat,20,color),20,20);gap(button,4);
                TextView name=serif(pref?t("Настройки","Settings"):i==1?t("Часы","Clock"):t("Чаты","Chats"),width<=360?13:15);
                name.setLetterSpacing(0);name.setTextColor(color);name.setTypeface(Typeface.SERIF,active?1:0);
                names[i]=add(button,name,-2,-2);tap(button,()->navigate(dest));
            }
            r.addOnLayoutChangeListener((v,a,b,c,d,e,f,g,h)->{
                if(names[0]!=null&&(tabs==null||!tabs.moving()))tintTabs(pageIndex);
            });
        }
        ScrollView sc=scroll;if(sy>0)sc.post(()->sc.scrollTo(0,sy));
        if(!stack.isEmpty()&&stack.peek().refresh!=null)stack.peek().refresh.run();
        heartbeat();
        if(pageIndex==1){bindClock(scroll);scroll.post(this::activateClock);}else releaseClock();
    }
    void welcome(LinearLayout l){
        int w=Math.min(width,520);l.setClipChildren(false);l.setClipToPadding(false);
        LinearLayout head=put(l,row());head.setMinimumHeight(dp(52));
        TextView brand=flex(head,serif("Caffeine",33));brand.setLetterSpacing(-1.5f/33);brand.setTranslationY(-dp(.7f));
        TextView lang=button(t("RU","EN"),0,this::languages);
        lang.setTextSize(2,13);lang.setTypeface(Typeface.DEFAULT);lang.setLetterSpacing(.6f/13);
        lang.setTextColor(cream);GradientDrawable edge=bg(0,23);edge.setStroke(border(),0x70bb8d65);lang.setBackground(edge);
        Drawable globe=getDrawable(ic_globe).mutate();globe.setTint(cream);globe.setBounds(0,0,dp(17),dp(17));
        lang.setCompoundDrawables(globe,null,null,null);lang.setCompoundDrawablePadding(dp(6));
        pad(lang,12,0);lang.setMinimumHeight(dp(40));add(head,lang,-2,-2);
        gap(l,28);flex(l,new Space(this));
        int size=Math.max(165,Math.round(Math.min(350,Math.min(width*.76f,screenH*.37f))));
        FrameLayout ring=add(l,new FrameLayout(this),size,size);ring.setClipChildren(false);ring.setTranslationY(dp(2));
        for(int i:new int[]{0,13}){
            GradientDrawable d=bg(0,size);d.setStroke(border(),i==0?0x40ffc282:0x1affc282);
            View v=new View(this);v.setBackground(d);
            ring.addView(v,new FrameLayout.LayoutParams(dp(size+i*2),dp(size+i*2),CENTER));
        }
        View art=coffee();art.setTranslationY(-dp(size*.01f));art.setTranslationX(-dp(.5f));
        ring.addView(art,new FrameLayout.LayoutParams(Math.round((dp(size)-2*border())*1.13f),dp(size)-border()*2,CENTER));
        for(int[] xy:new int[][]{{4,8,18},{87,80,21},{94,18,10},{1,71,9}}){
            TextView star=serif("✦",xy[2]);star.setTextColor(0xffffd498);
            star.setX(dp(size*xy[0]/100f)+border());star.setY(dp(size*xy[1]/100f)+border());ring.addView(star,-2,-2);
        }
        gap(l,28);flex(l,new Space(this));
        float sz=Math.min(46,Math.max(34,width*.118f));
        TextView slogan=put(l,center(serif(t("Важное\nне остынет","Remember\nto reply"),sz)));
        slogan.setTranslationY(dp(.5f));slogan.setLetterSpacing(-1.5f/sz);slogan.setLineHeight(scaled(sz*1.05f));
        gap(l,16);TextView intro=center(txt(t("Выберите чаты в Telegram. Если забудете ответить, Caffeine напомнит о сообщении.","Choose your Telegram chats. If you forget to reply, Caffeine will remind you."),16,0xffd5bda9,false));
        intro.setTranslationY(-dp(1.7f));add(l,lines(intro,23.68f),Math.min(312,(w*88)/100),-2);gap(l,28);flex(l,new Space(this));rule(l,line);
        LinearLayout c=put(l,row());pad(c,4,0);c.setMinimumHeight(dp(58)-border()*2);flex(c,txt(t("Подключить Telegram","Connect Telegram"),17,gold,true));
        add(c,pic(ic_back,22,gold),22,22).setRotation(180);tap(c,this::telegram);rule(l,line);
        LinearLayout links=put(l,row());TextView clockLink=flex(links,center(txt(t("Часы","Clock"),15,gold,true)));clockLink.setMinimumHeight(dp(52));tap(clockLink,()->navigate(1));
        TextView help=flex(links,center(txt(t("Как это работает?","How does it work?"),14,0xffd5bda9,false)));help.setMinimumHeight(dp(52));tap(help,this::help);
    }
    void help(){
        Panel p=sheet(t("Как это работает?","How does it work?"));
        item(p.body,ic_chat,t("Подключите Telegram","Connect Telegram"),t("Создайте бота и дайте ему доступ только к нужным личным чатам.","Create a bot and give it access only to the private chats you choose."),null,null);
        item(p.body,ic_clock,t("Настройте напоминания","Choose your alerts"),t("По умолчанию первый сигнал прозвучит через 15 минут, а через 20 минут появится головоломка.","By default, the first alarm sounds after 15 minutes and a puzzle appears after 20 minutes."),null,null);
        item(p.body,ic_check,t("Остановите напоминания","Stop reminders"),t("Ответьте в Telegram или отметьте в Caffeine, что ответ не нужен. Иначе сигнал повторится через 5 минут.","Reply in Telegram or mark the message as needing no reply in Caffeine. Otherwise the alarm repeats every 5 minutes."),null,null);
        put(p.body,button(t("Настройки и разрешения","Settings and permissions"),0,()->tab(true)));
        TextView link=p.action(t("Подключить Telegram","Connect Telegram"),3,this::telegram);
        link.setMinimumHeight(dp(58));link.setTextSize(2,17);
        GradientDrawable edge=bg(line,0);LayerDrawable d=new LayerDrawable(new Drawable[]{edge,bg(surface,0)});
        d.setLayerInset(1,0,border(),0,border());link.setBackground(d);
    }
    void dashboard(LinearLayout l){
        LinearLayout head=put(l,row());head.setMinimumHeight(dp((width<=360?34:39)*1.15f));
        TextView brand=flex(head,serif("Caffeine",width<=360?34:39));brand.setTranslationY(-dp(.8f));brand.setLetterSpacing(-1.9f/(width<=360?34:39));tap(brand,()->{if(has("lab"))lab();else tab(true);});
        icon(head,ic_plus,25,44,ink,t("Добавить чат","Add chat"),this::addChat).setBackground(bg(gold,22));
        space(l,floorDp(14));
        ArrayList<JSONObject> all=list("chats");int count=0,active=0;
        for(JSONObject c:all){if(c.optBoolean("on")&&!c.optString("key").equals("test"))count++;if(c.optLong("id")>0)active++;}
        boolean poll=has("poll");
        var accounts=list("accounts");
        boolean waiting=has("bot")&&poll&&has("online")&&accounts.isEmpty()&&all.isEmpty();
        int heroHeight=Math.round(Math.min(183,Math.max(142,width*.46f)));
        FrameLayout hero=put(l,new FrameLayout(this));
        hero.setMinimumHeight(dp(heroHeight));
        hero.setClipChildren(false);l.setClipChildren(false);
        int usable=width-(width<=360?26:40),size=Math.round(usable*.60f);
        FrameLayout.LayoutParams a=new FrameLayout.LayoutParams(dp(size),dp(heroHeight)-2*border(),RIGHT|CENTER_VERTICAL);a.rightMargin=-dp(usable*.06f);a.topMargin=a.bottomMargin=border();
        hero.addView(coffee(),a);
        LinearLayout header=col();header.setGravity(CENTER_VERTICAL);
        boolean addPrompt=has("bot")&&poll&&!waiting&&all.isEmpty();
        TextView h=serif(!has("bot")?t("Начнём?","Get started"):!poll?t("Пауза","Paused"):waiting?t("Бот онлайн","Bot online"):addPrompt?t("Добавьте\nчат","Add a chat"):plural(count),Math.max(30,Math.min(43,width*.11f)));
        h.setMaxLines(2);
        if(addPrompt&&!english){
            float firstWord=h.getPaint().measureText("Добавьте");
            float available=dp(usable*.47f);
            if(firstWord>available)h.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,h.getTextSize()*available/firstWord);
        }
        put(header,h);gap(header,8);
        TextView hint=lines(txt(!has("bot")?t("Подключите своего бота для важных сообщений.","Connect your bot for important messages."):!poll?t("Приём сообщений остановлен.","Message monitoring paused."):waiting?t("Ждём первое событие из Telegram.","Waiting for the first Telegram update."):count==0?t("Выберите, чьи сообщения важны.","Choose which chats to monitor."):active==0?t("Нет новых сообщений","No new messages"):t("Без ответа · ","Unanswered · ")+active,14,muted,false),21);
        add(header,hint,Math.min(128,(int)(usable*.44)),-2);pad(header,0,14);hint.setTranslationY(-dp(1.3f));
        hero.addView(header,new FrameLayout.LayoutParams(dp(usable*.49f),-2,CENTER_VERTICAL));
        if(!has("bot"))btn(l,t("Подключить Telegram","Connect Telegram"),1,this::telegram);
        else if(!poll)btn(l,t("Возобновить","Resume"),1,()->command("reconnect"));
        boolean showNotice=!has("lab")&&(!has("notify")||!has("battery")||!has("full")||!has("exact")||poll&&!has("online"));
        if(showNotice||active>0){gap(l,12);rule(l,line);}
        if(showNotice){
            String label=poll&&!has("online")?(s("status").isEmpty()?t("Проверьте подключение","Check connection"):s("status")):t("Проверить разрешения","Review permissions");
            LinearLayout notice=put(l,row());
            flex(notice,txt(label,15,gold,true));gap(notice,12);
            add(notice,pic(ic_right,18,gold),18,18);
            pad(notice,0,13);tap(notice,()->tab(true));rule(l,line);
        }
        for(JSONObject c:all)if(c.optLong("id")>0)timer(l,c);
        for(JSONObject a1:accounts){
            String owner=a1.optString("key");ArrayList<JSONObject> group=new ArrayList<>();
            for(JSONObject c:all)if(c.optString("owner").equals(owner)&&!c.optString("key").equals("test"))group.add(c);
            if(group.isEmpty())continue;
            space(l,floorDp(a1==accounts.get(0)?14:18));LinearLayout r=put(l,row());
            String label=a1.optString("name");
            if(has("lab")&&a1.optString("alias").isEmpty()){
                if(owner.equals("101"))label=t("Рабочий","Work");
                if(owner.equals("102"))label=t("Личный","Personal");
            }
            tap(r,()->renameAccount(a1));
            eyebrow(r,label);int enabled=0;for(JSONObject c:group)if(c.optBoolean("on"))enabled++;
            int how=enabled;icon(r,ic_power,19,44,how==0?0xffb59b89:gold,label,()->bulk(a1,how,group.size()));
            rule(l,line);
            boolean last=accounts.size()>1&&accounts.get(accounts.size()-1)==a1;
            for(JSONObject c:group){
                if(group.get(0)!=c)rule(l,thin);
                String k=c.optString("key");boolean on=c.optBoolean("on");
                LinearLayout chat=put(l,row());chat.setMinimumHeight(group.get(0)==c?dp(86):dp(85));
                LinearLayout left=flex(chat,row());left.setMinimumHeight(dp(85));
                add(left,face(c,c.optInt("cup"),width<=360?37:45,last?0xffac7566:c==group.get(0)?0xffb37047:0xffcf955a),width<=360?37:45,width<=360?37:45);gap(left,12);
                LinearLayout words=flex(left,col());words.setTranslationX(dp(.4f));put(words,lines(cut(txt(name(c),16,cream,true)),22.72f)).setTranslationY(dp(1));gap(words,3);
                put(words,lines(cut(txt(on?summary(c.optString("cfg")):t("Выключено","Off"),width<=360?13:14,muted,false)),width<=360?18.46f:19.88f)).setTranslationY(-dp(.6f));
                tap(left,()->detail(k));
                if(c.optBoolean("useHours"))icon(chat,ic_calendar,18,36,gold,t("Расписание","Schedule"),()->schedule(k,null));
                gap(chat,4);add(chat,toggle(on,name(c),()->monitor(c)),54,44);
                if(!c.optString("error").isEmpty()&&c.optString("error").matches("(?i).*(ошиб|разреш|восстанов|error|allow|restore).*"))note(l,c.optString("error")).setTextColor(red);
            }
        }
        var pending=list("pending");
        if(!pending.isEmpty()&&(!all.isEmpty()||!showNotice)){gap(l,18);rule(l,line);}
        for(JSONObject p:pending){
            String label="";
            for(JSONObject acc:accounts)if(acc.optString("key").equals(p.optString("owner")))label=acc.optString("name");
            ImageView delete=pic(ic_trash,20,red);pad(delete,12,12);
            tap(delete,()->command("unwait","owner",p.optString("owner"),"target",p.optString("name")));
            item(l,ic_clock,p.optString("name"),t("Жду первое сообщение · ","Waiting for the first message · ")+label,delete,null);rule(l,thin);
        }
        if(all.isEmpty()&&pending.isEmpty()&&poll&&has("online")){
            section(l,t("Чаты Telegram","Telegram chats"));
            if(waiting){
                gap(l,14);
                put(l,h3(t("Аккаунт ещё не найден","Waiting for an account")));
                note(l,t("После установки бот получает только новые события. Первый обмен сообщениями в доступном боту чате добавит аккаунт и чат автоматически.","A new installation only receives new updates. The first message sent or received in an allowed chat adds the account and chat automatically."));
                btn(l,t("Как подключить аккаунт","How to connect an account"),0,this::newAccount);
            }else{
                for(JSONObject linked:accounts){
                    item(l,ic_people,linked.optString("name"),t("Аккаунт подключён","Account connected"),mark(),null);
                    rule(l,thin);
                }
                note(l,t("Бот не получает список старых переписок. Чат появится после нового входящего или исходящего сообщения.","Bots do not receive a list of past conversations. Chats appear when a new message is sent or received."));
                btn(l,t("Добавить чат заранее","Add a chat now"),0,this::addChat);
            }
        }
    }
    void timer(LinearLayout l,JSONObject c){
        LinearLayout reminder=put(l,col());pad(reminder,0,16);
        String k=c.optString("key");int step=c.optInt("step");
        int kind=step==0?0:new Plan(c.optString("snap")).kind(step);
        boolean quiz=kind>0&&step!=c.optInt("quiet"),ringing=c.optLong("until")>System.currentTimeMillis();
        long next=c.optLong("next");
        int light=0xffffe1b8;
        LinearLayout top=put(reminder,row()),info=flex(top,col());
        TextView label=cut(h3(name(c)));label.setTextColor(light);put(info,label);
        if(!c.optString("account").isEmpty()){gap(info,3);small(info,c.optString("account"));}
        gap(top,10);add(top,pic(ic_bell,21,light),21,21);
        gap(reminder,11);LinearLayout r=put(reminder,row());
        flex(r,txt(ringing?t("Звонит будильник","Alarm active"):next>0?t("До сигнала","Next alert in"):t("Последний сигнал","Last alert"),15,light,false));
        TextView counter=lines(txt("",32,light,true),45.44f);counter.setLetterSpacing(-1f/32);counter.setFontFeatureSettings("tnum");
        timers.put(add(r,counter,-2,-2),next>0?next:c.optLong("ends"));
        Runnable confirm=()->command("confirm","key",k,"id",c.optLong("id"));
        btn(reminder,quiz?t("Решить · ","Solve · ")+kindLabel(kind):ringing?t("Заглушить","Silence"):t("Подтвердить","Confirm"),1,quiz||ringing?()->command("solve","key",k,"id",c.optLong("id")):confirm);
        if(k.equals("test"))btn(reminder,t("Завершить тест","End test"),3,confirm);
        rule(l,line);
    }
}
