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
abstract class Editors extends SoundEditor {
    String save(){return t("Сохранить","Save");}
    String chatAlertTitle(){return t("Режим уведомлений","Alert settings");}
    String two(long n){return (n<10?"0":"")+n;}
    String clock(int m){
        int h=m/60;boolean half=!has("is24");
        return (half?""+((h+11)%12+1):two(h))+":"+two(m%60)+(half?h>=12?" PM":" AM":"");
    }
    String[] days(){return t("Пн Вт Ср Чт Пт Сб Вс","Mo Tu We Th Fr Sa Su").split(" ");}
    Hours hours(JSONObject c){
        String cfg=c==null?"":c.optString("hours");return new Hours(cfg.isEmpty()?s("defaultHours"):cfg);
    }
    String hoursLabel(JSONObject c){
        Hours h=hours(c);StringJoiner j=new StringJoiner(", ");
        for(int i=0;i<7;i++)if((h.days&(1<<i))!=0)j.add(days()[i]);
        String label=switch(h.days){case 31->t("Пн–Пт","Mon–Fri");case 96->t("Сб–Вс","Sat–Sun");case 127->t("Ежедневно","Daily");default->j.toString();};
        return label+" · "+(h.start==h.end?t("весь день","all day"):clock(h.start)+"–"+clock(h.end)+(h.end<h.start?" +1":""));
    }
    void monitor(JSONObject c){
        command(c.optBoolean("on")?"disable":"enable","key",c.optString("key"),"cfg",c.optBoolean("configured")?c.optString("cfg"):s("template"));
    }
    void bulk(JSONObject acct,int on,int count){
        if(on!=0&&on!=count){
            Panel p=sheet(t("Чаты аккаунта","Account chats"));
            put(p.body,h3(acct.optString("name")));btn(p.body,t("Включить все","Enable all"),1,()->confirmBulk(acct,true,count));
            btn(p.body,t("Выключить все","Disable all"),0,()->confirmBulk(acct,false,count));
        }else confirmBulk(acct,on==0,count);
    }
    void confirmBulk(JSONObject a,boolean on,int count){
        String verb=on?t("Включить","Enable"):t("Выключить","Disable");
        Panel p=sheet(verb+t(" все чаты?"," all chats?"));
        put(p.body,h3(a.optString("name")));gap(p.body,11);
        copy(p.body,verb+t(" все чаты аккаунта ("," all chats on this account (")+count+")? "+(on?t("У каждого сохранится свой режим.","Each chat keeps its alert settings."):t("Напоминания в этих чатах прекратятся.","Reminders in these chats will stop.")));
        String cancel=t("Отмена","Cancel");
        long deadline=SystemClock.elapsedRealtime()+3000;
        TextView left=p.action(cancel,0,this::close);
        TextView right=p.action(verb,on?1:2,()->{if(SystemClock.elapsedRealtime()<deadline)return;close();command("bulk","on",on,"owner",a.optString("key"));});
        new Runnable(){public void run(){
            if(p!=stack.peek())return;
            long sec=(deadline-SystemClock.elapsedRealtime()+999)/1000;
            String suffix=sec>0?" · "+sec:"";
            left.setText(cancel+suffix);right.setText(verb+suffix);
            for(View v:new View[]{left,right}){v.setEnabled(sec<=0);v.setAlpha(sec>0?.54f:1);}
            if(sec>0)handler.postDelayed(this,150);
        }}.run();
    }
    void addChat(){
        if(!has("poll")||!has("bot")){telegram();return;}
        var acc=list("accounts");
        if(acc.isEmpty()){newAccount();return;}
        Panel p=sheet(t("Добавить чат","Add chat"));
        copy(p.body,t("Аккаунт","Account"));gap(p.body,11);int[] selected={0};
        TextView choose=put(p.body,txt(acc.get(0).optString("name"),16,cream,false));
        choose.setBackground(inputBox(false));choose.setMinimumHeight(dp(46));choose.setPadding(dp(17),0,dp(4),0);
        Drawable arrow=getDrawable(ic_right).mutate();arrow.setTint(cream);
        RotateDrawable down=new RotateDrawable();down.setDrawable(arrow);down.setFromDegrees(90);down.setToDegrees(90);down.setLevel(10000);down.setBounds(0,0,dp(12),dp(12));
        choose.setCompoundDrawables(null,null,down,null);
        tap(choose,()->{
            Panel q=sheet(t("Аккаунт","Account"));
            for(int i=0;i<acc.size();i++){int index=i;String label=acc.get(i).optString("name");
                check(q.body,label,"",selected[0]==index,()->{selected[0]=index;choose.setText(label);up();});}
        });
        gap(p.body,11);copy(p.body,t("Собеседник","Contact"));gap(p.body,11);EditText input=field(p.body,"",t("@username или Telegram ID","@username or Telegram ID"),false,96);
        note(p.body,t("В Telegram откройте «Настройки → Автоматизация чатов» и разрешите боту доступ к нужным ЛС. Писать собеседнику не нужно.","In Telegram, open Settings → Chat Automation and grant the bot access to the relevant private chats. You do not need to send a message.")).setPadding(dp(3),0,dp(3),dp(2));
        Runnable next=()->{
            String target=Chats.normalize(input.getText().toString()),owner=acc.get(selected[0]).optString("key");
            if(target.isEmpty()||target.equals(owner)){input.setError(t("Нужен @username или Telegram ID","Enter a @username or Telegram ID"));return;}
            for(JSONObject c:list("chats"))if(owner.equals(c.optString("owner"))&&(c.optString("key").equals(owner+"_"+target)||Arrays.asList(c.optString("name").toLowerCase(Locale.ROOT).split(" +")).contains(target))){
                mode(c.optBoolean("on")?"edit":"enable",c.optString("key"),owner,target,c.optString("cfg"));return;
            }
            mode("add","",owner,target,s("template"));
        };
        done(input,next);p.ok(t("Далее","Next"),next);
    }
    void detail(String key){
        Panel p=sheet(t("Личный чат","Private chat"));LinearLayout l=p.body;
        p.refresh=()->{
            JSONObject c=find(key);if(c==null){close();return;}
            l.removeAllViews();LinearLayout head=put(l,col());pad(head,0,13);
            add(head,face(c,c.optInt("cup"),82,0xffb37047),82,82);
            tap(head,()->avatar(c));space(head,floorDp(6));put(head,center(lines(txt(t("Изменить аватар","Change avatar"),13,gold,true),18.46f)));
            space(head,floorDp(6));put(head,center(h2(name(c))));space(head,floorDp(6));center(small(head,c.optString("account")));
            rule(l,divider);
            if(has("importPhotos")&&!has("lab")&&!c.optBoolean("fixed")){
                String status=switch(c.optString("photoState")){
                    case "loading" -> t("Загружаю фото…","Loading photo…");
                    case "limited" -> t("Telegram просит подождать. Повторю позже.","Telegram requested a pause. Will retry later.");
                    case "empty" -> t("Боту недоступно фото. Нажмите на аватар, чтобы повторить.","No photo available to the bot. Tap the avatar to retry.");
                    case "error" -> t("Не удалось загрузить фото. Попробую ещё раз.","Photo download failed. Will retry.");
                    default -> !has("online")?t("Жду подключения к Telegram","Waiting for Telegram"):"";
                };
                if(!status.isEmpty())center(note(head,status));
            }
            String alias=t("Имя контакта","Contact name");
            option(l,ic_chat,alias,c.optString("alias").isEmpty()?t("Как в Telegram","Use Telegram name"):name(c),()->{
                Panel q=sheet(alias);EditText e=field(q.body,name(c),alias,false,64);
                note(q.body,t("В Telegram имя не изменится. Чтобы вернуть исходное имя, очистите поле.","Your Telegram name stays the same. Clear this field to restore the original name."));
                Runnable r=()->{up();command("rename","key",key,"name",e.getText().toString().trim());};
                done(e,r);q.ok(save(),r);focus(e);
            });
            option(l,ic_clock,chatAlertTitle(),summary(c.optString("cfg")),()->mode("edit",key,"","",c.optString("cfg")));
            String monitor=t("Наблюдение","Monitoring"),sched=t("По расписанию","Schedule");
            item(l,ic_bell,monitor,"",toggle(c.optBoolean("on"),monitor,()->monitor(c)),null);rule(l,divider);
            Hours h=hours(c);
            item(l,ic_calendar,sched,hoursLabel(c),toggle(c.optBoolean("useHours"),sched,()->command("hours","key",key,"enabled",!c.optBoolean("useHours"),"hours",h.days+","+h.start+","+h.end)),()->schedule(key,null));
            deleteButton(l,t("Удалить чат","Delete chat"),()->{
                String account=c.optString("account").trim();
                String contact=name(c)+(account.isEmpty()?"":" · "+account);
                String details=t("Напоминания прекратятся. Чат не вернётся автоматически. Переписка и доступ бота в Telegram сохранятся.",
                        "Reminders will stop. This chat will not return automatically. Your Telegram history and bot access stay unchanged.");
                ask(t("Удалить чат?","Delete chat?"),contact+"\n\n"+details,t("Удалить","Delete"),()->command("delete","key",key));
            });
        };p.refresh.run();
    }
    void deleteButton(LinearLayout parent,String label,Runnable click){
        gap(parent,11);LinearLayout delete=put(parent,row());delete.setGravity(CENTER);
        delete.setMinimumHeight(floorDp(46));delete.setBackground(bg(0xff522921,16));
        add(delete,pic(ic_trash,21,red),21,21);gap(delete,10);
        add(delete,txt(label,15,red,true),-2,-2);
        tap(delete,click);
    }
    void avatar(JSONObject c){
        Panel p=sheet(t("Аватар","Avatar"));String key=c.optString("key");
        if(has("importPhotos"))btn(p.body,c.optBoolean("fixed")?t("Фото Telegram","Telegram photo"):t("Обновить фото из Telegram","Refresh Telegram photo"),c.optBoolean("fixed")?0:1,()->{up();command("avatar","key",key,"cup",-1);});
        else note(p.body,t("Импорт из Telegram выключен в настройках.","Photo import is disabled in settings."));
        int[] colors={0xffffd4a1,0xffbce2cc,0xffffdf92,0xffc6dff6,0xffffc9d3,0xffcbd1fc,0xffe3cff8,0xffffbd94,0xffc5e6e3,0xfff4d4b5};
        for(int r=0;r<2;r++){
            space(p.body,r==0?floorDp(11):floorDp(6));LinearLayout line=put(p.body,row());
            for(int i=0;i<5;i++){
                if(i>0)gap(line,6);
                int id=r*5+i;LinearLayout b=flex(line,col());b.setPadding(dp(4),floorDp(4),dp(4),floorDp(4));
                int size=Math.max(20,(width-gutter()*2-24)/5-8);
                add(b,face(null,id,size,colors[id]),size,size);
                if(id==c.optInt("cup")&&(c.optBoolean("fixed")||c.optString("photo").isEmpty())){GradientDrawable edge=bg(0,size);edge.setStroke(dp(2),gold);b.setBackground(edge);}
                b.setContentDescription(t("Кружка ","Cup ")+(id+1));tap(b,()->{up();command("avatar","key",key,"cup",id);});
            }
        }
        note(p.body,t("Выбранная вручную кружка останется, даже если в Telegram появится фото.","A cup you pick will stay even if a Telegram photo becomes available."));
    }
    static int num(EditText e){try{return Integer.parseInt(e.getText().toString());}catch(Exception ignored){return 0;}}
    void mode(String op,String key,String owner,String target,String config){
        boolean adding=op.equals("add"),template=op.equals("template");
        Panel p=sheet(template?t("Режим по умолчанию","Default alerts"):adding?t("Выберите режим","Choose alerts"):chatAlertTitle());
        class Draft {
            Plan plan;
            boolean notify,alarms,repeat;
            int interval,notificationVolume,alarmVolume;
            String notificationTone,alarmTone;
            final ArrayList<int[]> slots=new ArrayList<>();
            final ArrayList<EditText> fields=new ArrayList<>();
            EditText every;
            void init(String cfg){
                plan=new Plan(cfg);notify=plan.notify;alarms=plan.alarms;repeat=plan.repeat>0;interval=repeat?plan.repeat:5;
                notificationVolume=plan.notificationVolume;alarmVolume=plan.alarmVolume;
                notificationTone=plan.notificationTone;alarmTone=plan.alarmTone;
                slots.clear();for(int i=0;i<plan.times.length;i++)slots.add(new int[]{plan.times[i],plan.kinds[i]});draw();
            }
            void read(){
                for(int i=0;i<fields.size();i++)slots.get(i)[0]=num(fields.get(i));
                if(every!=null)interval=num(every);
            }
            void change(Runnable r){read();r.run();draw();}
            void forgetTone(String id){
                if(!id.equals(notificationTone)&&!id.equals(alarmTone))return;
                change(()->{
                    if(id.equals(notificationTone))notificationTone="";
                    if(id.equals(alarmTone))alarmTone="";
                });
            }
            void draw(){
                LinearLayout l=p.body;l.removeAllViews();fields.clear();every=null;
                note(l,adding?t("Шаг 1 из 2 · ","Step 1 of 2 · ")+target:template?t("Для новых чатов. Настройки добавленных чатов сохранятся.","For new chats. Existing chats keep their alert settings."):find(key)!=null?name(find(key)):target);
                String msg=t("Уведомление","Notification"),bell=t("Будильники","Alarms");
                gap(l,11);rule(l,divider);
                item(l,ic_bell,msg,t("Сразу при получении","When a message arrives"),
                        soundControls(false,notify,msg,notificationVolume,notificationTone,()->change(()->notify=!notify),
                                (v,id)->change(()->{notificationVolume=v;notificationTone=id;}),this::forgetTone),null);
                rule(l,divider);
                item(l,ic_clock,bell,t("От прихода сообщения","From message arrival"),
                        soundControls(true,alarms,bell,alarmVolume,alarmTone,()->change(()->alarms=!alarms),
                                (v,id)->change(()->{alarmVolume=v;alarmTone=id;}),this::forgetTone),null);
                rule(l,divider);
                String help=alarms?t("От 1 до 1440 минут. Сигналы должны идти по возрастанию.","Enter 1–1440 minutes in increasing order."):"";
                if(find(key)!=null&&find(key).optLong("id")>0)help=(help+t(" Текущий таймер сохранит старый режим."," The active timer keeps its current settings.")).trim();
                if(!alarms){if(!help.isEmpty())note(l,help);return;}
                gap(l,11);LinearLayout bar=put(l,row());flex(bar,h3(t("Сигналы · ","Alerts · ")+slots.size()));
                TextView more=add(bar,button(t("Добавить","Add"),0,()->change(()->{
                    int last=slots.get(slots.size()-1)[0];if(last>=1440){toast(t("Максимум 1440 минут","Maximum 1440 minutes"));return;}
                    slots.add(new int[]{Math.min(1440,last+5),0});p.area.post(()->p.area.fullScroll(ScrollView.FOCUS_DOWN));
                })),-2,-2);
                more.setTextSize(2,14);more.setMinimumHeight(dp(38));pad(more,13,9);more.setBackground(bg(brown,13));
                Drawable plus=getDrawable(ic_plus).mutate();plus.setTint(gold);plus.setBounds(0,0,dp(16),dp(16));
                more.setCompoundDrawables(plus,null,null,null);more.setCompoundDrawablePadding(dp(5));
                gap(l,11);
                for(int[] a:slots){
                    rule(l,divider);
                    LinearLayout block=put(l,col());pad(block,0,14);
                    LinearLayout r=put(block,row());flex(r,txt("№ "+(fields.size()+1),15,cream,true));
                    LinearLayout time=add(r,row(),-2,-2);time.setGravity(CENTER);
                    add(time,txt(t("Через","After"),14,cream,false),-2,-2);gap(time,5);
                    LinearLayout f=add(time,col(),69,-2);fields.add(field(f,""+a[0],"",true,4));gap(time,5);add(time,txt(t("мин","min"),14,cream,false),-2,-2);
                    if(slots.size()>1){
                        LinearLayout end=flex(r,row());end.setGravity(END|CENTER_VERTICAL);
                        ImageView trash=icon(end,ic_trash,21,32,red,t("Удалить","Delete"),()->change(()->slots.remove(a)));
                        trash.getLayoutParams().height=dp(42);trash.setPadding(dp(5.5f),dp(10.5f),dp(5.5f),dp(10.5f));
                    }
                    String q=t("Головоломка","Puzzle");gap(block,9);
                    LinearLayout puzzle=put(block,row());
                    add(puzzle,pic(ic_puzzle,19,gold),19,19);gap(puzzle,9);
                    flex(puzzle,txt(q,15,cream,false));
                    add(puzzle,toggle(a[1]!=0,q,()->change(()->a[1]=a[1]==0?n("def"):0)),54,44);
                    if(a[1]>0)gap(block,9);
                    if(a[1]>0)tabs(block,kindLabel(1),kindLabel(2),a[1]-1,i->change(()->a[1]=i+1));
                }
                String rep=t("Повторять последний","Repeat last alert");
                rule(l,divider);
                item(l,0,rep,"",toggle(repeat,rep,()->change(()->repeat=!repeat)),null);
                if(repeat){
                    rule(l,divider);LinearLayout r=put(l,row());pad(r,0,14);flex(r,h3(t("Каждые","Every")));
                    every=field(add(r,col(),69,-2),""+interval,"",true,4);gap(r,5);add(r,txt(t("мин","min"),14,cream,false),-2,-2);
                }
                rule(l,divider);note(l,help);
            }
            void apply(){
                read();int last=0;StringJoiner join=new StringJoiner(",");
                boolean invalid=repeat&&(interval<1||interval>1440);
                for(int[] a:slots){invalid|=a[0]<=last||a[0]>1440;last=a[0];join.add(a[0]+":"+a[1]);}
                if(invalid&&alarms){toast(t("Укажите целые минуты от 1 до 1440 по возрастанию","Enter whole minutes from 1 to 1440 in increasing order"));return;}
                String cfg=Plan.encode(notify,alarms,invalid?5:repeat?interval:0,
                        invalid?"15:0,20:"+n("def"):join.toString(),notificationVolume,alarmVolume,notificationTone,alarmTone);
                if(adding){
                    if(!canStart(new Plan(cfg)))return;
                    schedule("",()->{if(!canStart(new Plan(cfg)))return;close();command("add","owner",owner,"target",target,"cfg",cfg,"useHours",draftEnabled,"hours",draftEnabled?draftHours:"");});
                }else{
                    if(owner.isEmpty())up();else close();
                    command(op,"key",key,"cfg",cfg);
                }
            }
        }
        draftHours=s("defaultHours");draftEnabled=false;draftTarget=target;
        Draft d=new Draft();d.init(config);p.action(t("Сбросить","Reset"),0,()->d.init(template?"1|1|5|15:0,20:"+n("def"):s("template")));
        p.ok(adding?t("Далее","Next"):save(),d::apply);
    }
    void tabs(LinearLayout l,String a,String b,int index,java.util.function.IntConsumer choose){
        LinearLayout r=put(l,row());r.setBackground(bg(0xff221610,14));pad(r,3,3);
        for(int i=0;i<2;i++){
            if(i>0)gap(r,3);int value=i;boolean selected=index==i;
            TextView v=flex(r,center(txt(i==0?a:b,width<=360?12:14,selected?gold:grey,true)));
            v.setSelected(selected);v.setMinimumHeight(dp(38));v.setBackground(bg(selected?brown:0,10));
            tap(v,()->choose.accept(value));
        }
    }
    boolean draftEnabled;
    String draftHours,draftTarget;

    void weekdays(LinearLayout parent,int initial,boolean enabled,java.util.function.IntConsumer changed){
        LinearLayout week=put(parent,row());
        String[] labels=days();
        int[] mask={initial};
        for(int i=0;i<7;i++){
            int bit=1<<i;if(i>0)gap(week,4);
            TextView day=flex(week,center(txt(labels[i],13,gold,true)));day.setMinimumHeight(dp(41));
            Runnable mark=()->{
                boolean selected=(mask[0]&bit)!=0;day.setSelected(selected);
                day.setBackground(bg(selected?gold:brown,18));day.setTextColor(selected?ink:gold);
            };
            mark.run();day.setEnabled(enabled);
            if(enabled)tap(day,()->{mask[0]^=bit;mark.run();changed.accept(mask[0]);});
        }
    }
    void schedule(String key,Runnable create){
        boolean adding=create!=null;
        Panel p=sheet(adding||!key.isEmpty()?t("Расписание","Schedule"):t("Расписание по умолчанию","Default schedule"));
        Hours base=adding?new Hours(draftHours):hours(find(key));
        class WindowDraft {
            int mask=base.days;
            int[] values={base.start,base.end};
            String pack(){return mask+","+values[0]+","+values[1];}
            void draw(){
                LinearLayout l=p.body;l.removeAllViews();
                if(adding){
                    String text=t("По расписанию","Schedule");
                    note(l,t("Шаг 2 из 2 · ","Step 2 of 2 · ")+draftTarget);
                    gap(l,16);LinearLayout toggleRow=put(l,row());
                    add(toggleRow,pic(ic_calendar,21,gold),21,21);gap(toggleRow,12);flex(toggleRow,h3(text));
                    add(toggleRow,toggle(draftEnabled,text,()->{draftEnabled=!draftEnabled;draw();}),54,44);
                }else{
                    put(l,h3(find(key)==null?t("При первом включении","When first enabled"):name(find(key))));
                }
                gap(l,16);boolean enabled=!adding||draftEnabled;
                LinearLayout controls=put(l,col());controls.setAlpha(enabled?1:.38f);
                weekdays(controls,mask,enabled,value->{mask=value;remember();});
                gap(controls,16);LinearLayout fields=put(controls,row());
                for(int i=0;i<2;i++){
                    int idx=i;if(i==1)gap(fields,12);LinearLayout f=flex(fields,col());
                    put(f,lines(txt(i==0?t("С","From"):t("До","To"),14,grey,false),19.88f));
                    LinearLayout click=put(f,row());pad(click,width<=360?4:12,13);
                    flex(click,lines(txt(clock(values[i]),width<=360?17:21,cream,false),width<=360?24.14f:29.82f));add(click,pic(ic_clock,18,gold),18,18);
                    tap(click,()->time(idx,values[idx],v->{values[idx]=v;remember();draw();}));click.setEnabled(enabled);rule(f,0xff886446);
                }
                gap(l,16);small(l,!enabled?t("Без расписания сообщения учитываются в любое время.","Without a schedule, messages are monitored at all times."):values[0]==values[1]?t("Одинаковое время — весь выбранный день.","Matching times cover each full day."):values[0]>values[1]?t("Окончание на следующий день. Выберите дни начала.","Ends the next day. Select the days it starts."):t("Местное время телефона.","Local time on this device.")).setTranslationY(-dp(.8f));
                if(!adding){gap(l,16);small(l,key.isEmpty()?t("Уже настроенные чаты сохранят своё расписание.","Existing schedules will stay the same."):t("Расписание ограничивает только новые сообщения. Начатые напоминания продолжатся до ответа или подтверждения.","Only new messages are filtered. Active reminders continue until you reply or confirm.")).setTranslationY(-dp(.8f));}
            }
            void remember(){if(adding&&mask!=0)draftHours=pack();}
            void apply(){
                if((!adding||draftEnabled)&&mask==0){toast(t("Выберите хотя бы один день","Pick at least one day"));return;}
                if(adding){remember();create.run();}
                else{up();command("hours","key",key,"hours",pack(),"enabled",true);}
            }
        }
        WindowDraft d=new WindowDraft();d.draw();p.ok(adding?t("Создать чат","Create chat"):find(key)!=null&&!find(key).optBoolean("useHours")?t("Сохранить и включить","Save and enable"):save(),d::apply);
    }
    int wheelStep(){return Math.round(Math.max(dp(40),Math.min(dp(54),scrollHeight()*.07f)));}
    int scrollHeight(){return root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();}
    class Wheel extends ScrollView {
        int count,step=wheelStep();LinearLayout rows=col();
        Wheel(int count,int initial){
            super(Editors.this);this.count=count;setVerticalScrollBarEnabled(false);
            addView(rows,-1,-2);rows.setPadding(0,2*step,0,2*step);
            for(int i=0;i<count;i++){
                int index=i;TextView v=center(txt(count==12?""+(i==0?12:i):two(i),21,muted,false));
                v.setTextSize(2,25);rows.addView(v,-1,step);tap(v,()->smoothScrollTo(0,index*step));
            }
            post(()->{scrollTo(0,initial*step);highlight();});
            setOnScrollChangeListener((v,x,y,a,b)->{highlight();removeCallbacks(snap);postDelayed(snap,150);});
        }
        public boolean dispatchTouchEvent(MotionEvent event){
            getParent().requestDisallowInterceptTouchEvent(event.getActionMasked()!=MotionEvent.ACTION_UP&&event.getActionMasked()!=MotionEvent.ACTION_CANCEL);
            return super.dispatchTouchEvent(event);
        }
        int value(){return Math.max(0,Math.min(count-1,Math.round((float)getScrollY()/step)));}
        void highlight(){
            for(int i=0;i<count;i++){
                TextView v=(TextView)rows.getChildAt(i);if(v.isSelected()!=(value()==i)){v.setSelected(value()==i);v.setTextSize(2,value()==i?32:25);}v.setTextColor(value()==i?0xffffdb99:0xffc4aa92);v.setAlpha(Math.min(1f,Math.max(0,(2.5f-Math.abs(i-getScrollY()/(float)step))/1.6f)));
            }
        }
        Runnable snap=()->smoothScrollTo(0,value()*step);
    }
    // A single highlight runs behind all the wheels, including the separator.
    LinearLayout timeWheels(LinearLayout parent,int widthPx){
        int step=wheelStep();
        FrameLayout holder=new FrameLayout(this);
        parent.addView(holder,new LinearLayout.LayoutParams(widthPx,5*step));
        View band=new View(this);band.setBackground(bg(0xff463121,8));
        holder.addView(band,new FrameLayout.LayoutParams(-1,step,CENTER));
        LinearLayout row=row();holder.addView(row,-1,-1);
        return row;
    }
    void time(int side,int initial,java.util.function.IntConsumer callback){
        Panel p=sheet(side==2?t("Время будильника","Alarm time"):side==0?t("Время начала","Start time"):t("Время окончания","End time"));
        boolean half=!has("is24");int[] pm={initial>=720?1:0};
        LinearLayout picker=put(p.body,row());picker.setGravity(CENTER);
        Wheel h=new Wheel(half?12:24,initial/60%(half?12:24)),m=new Wheel(60,initial%60);
        int inner=width-2*gutter();
        int wheelWidth=dp(Math.min(108,Math.max(32,Math.min(inner*.30f,(inner-(half?102:30))/2f))));
        LinearLayout wheels=timeWheels(picker,2*wheelWidth+dp(24));
        wheels.addView(h,wheelWidth,-1);
        TextView sep=center(txt(":",28,gold,false));add(wheels,sep,24,-2);
        wheels.addView(m,wheelWidth,-1);
        if(half){
            gap(picker,16);
            LinearLayout col=add(picker,col(),56,-2);
            Runnable period=new Runnable(){public void run(){
                col.removeAllViews();
                for(int i=0;i<2;i++){
                    int index=i;
                    if(i>0)gap(col,7);
                    TextView part=put(col,button(i==0?"AM":"PM",pm[0]==i?1:0,()->{pm[0]=index;run();}));
                    part.setSelected(i==pm[0]);part.setTextSize(2,16);pad(part,1,13);
                    part.setTextColor(i==pm[0]?0xff25180f:grey);part.setBackground(bg(i==pm[0]?gold:0xff32231a,14));
                }
            }};period.run();gap(p.body,12);center(small(p.body,t("12:00 AM — полночь · 12:00 PM — полдень","12:00 AM is midnight · 12:00 PM is noon"))).setTranslationY(-dp(.8f));
        }else gap(p.body,12);
        p.action(t("Отмена","Cancel"),0,this::up);
        p.ok(t("Готово","Done"),()->{int minutes=(h.value()+(half?pm[0]*12:0))*60+m.value();up();callback.accept(minutes);});
    }
    void puzzles(){
        Panel p=sheet(t("Головоломки","Puzzles"));
        int[] values={n("def")-1,n("lang")};
        put(p.body,h3(t("По умолчанию","Default puzzle")));gap(p.body,11);
        LinearLayout type=put(p.body,col());
        note(p.body,t("Этот тип подставляется при включении задачи. Сохранённые режимы не меняются.","This type is selected when you enable a puzzle. Saved alerts keep their current settings."));
        gap(p.body,27);TextView heading=put(p.body,lines(txt(t("Ввод слов","Word entry"),17,cream,true),20.4f));heading.setTranslationY(-dp(2));
        heading.setLetterSpacing(-.65f/17);gap(p.body,19);LinearLayout lang=put(p.body,col());
        Runnable draw=new Runnable(){public void run(){
            type.removeAllViews();lang.removeAllViews();
            tabs(type,kindLabel(1),kindLabel(2),values[0],i->{values[0]=i;run();});
            tabs(lang,"Русский","English",values[1],i->{values[1]=i;run();});
        }};draw.run();
        gap(p.body,18);rule(p.body,divider);
        LinearLayout field=col();
        EditText input=field(add(field,col(),69,-2),""+n("words"),"",true,2);
        item(p.body,0,t("Количество слов","Word count"),t("От 1 до 20","1 to 20"),field,null);rule(p.body,divider);
        java.util.function.BooleanSupplier valid=()->{if(num(input)>=1&&num(input)<=20)return true;input.setError("1–20");return false;};
        btn(p.body,t("Попробовать головоломку","Try puzzle"),0,()->{
            if(!valid.getAsBoolean())return;
            if(values[0]==0)practice(sheet(t("Решите примеры","Solve the problems")),0,false);
            else try(var stream=getAssets().open("words.txt")){
                var list=Arrays.asList(new String(stream.readAllBytes(),"UTF-8").split("\n")[values[1]].trim().split(" "));
                Collections.shuffle(list);String answer=String.join(" ",list.subList(0,num(input)));
                Panel q=sheet(t("Введите слова","Enter the words"));
                EditText e=wordPuzzle(q.body,answer);
                Runnable check=()->{if(Plan.wordsMatch(answer,e.getText().toString())){up();toast(t("Готово!","Done!"));}else e.setError(t("Проверьте слова и порядок","Check the words and their order"));};
                q.ok(t("Проверить","Check"),check);done(e,check);focus(e);
            }catch(Exception error){toast(t("Не удалось открыть словарь","Cannot load words"));}
        });
        p.ok(save(),()->{if(valid.getAsBoolean()){close();command("prefs","def",values[0]+1,"lang",values[1],"words",num(input));}});
    }
    void practice(Panel p,int solved,boolean mistake){
        if(solved==3){up();toast(t("Готово!","Done!"));return;}
        mathPuzzle(p.body,solved,mistake,ok->practice(p,ok?solved+1:0,!ok));
    }
}
