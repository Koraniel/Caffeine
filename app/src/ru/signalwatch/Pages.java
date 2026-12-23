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
abstract class Pages extends NativeBase {
    abstract void tab(boolean settings);
    boolean canStart(Plan plan){
        if((plan.notify||plan.alarms)&&!has("notify")){
            toast(t("Разрешите уведомления в настройках","Allow notifications in settings"));return false;
        }
        if(plan.alarms&&!has("exact")){
            toast(t("Разрешите точные будильники в настройках","Allow exact alarms in settings"));return false;
        }
        return true;
    }
    void tryDefaults(){
        String cfg=s("template");Plan plan=new Plan(cfg);
        if(!plan.notify&&!plan.alarms){toast(t("Включите хотя бы один сигнал","Enable at least one alert"));return;}
        if(!canStart(plan))return;
        tab(false);command("test","cfg",cfg);
    }
    abstract void puzzles();
    abstract void schedule(String key,Runnable submit);
    abstract void mode(String op,String key,String owner,String target,String cfg);
    abstract String hoursLabel(JSONObject c);
    abstract String clock(int time);
    Runnable bgRefresh;
    Panel bgPanel;
    String plural(int k){
        return k+" "+(english?k==1?"chat":"chats":k%100>=11&&k%100<=14?"чатов":k%10==1?"чат":k%10>=2&&k%10<=4?"чата":"чатов");
    }
    String kindLabel(int i){return i==1?t("Примеры","Math"):t("Слова","Words");}
    String repeatSuffix(int minutes){
        return minutes<=0?"":" ↻\u00a0"+minutes+t("\u00a0мин","\u00a0min");
    }
    String summary(String config){
        Plan p=new Plan(config);
        if(!p.alarms)return p.notify?t("Только уведомление","Notification only"):t("Звук отключён","Sound off");
        StringJoiner times=new StringJoiner(p.times.length==2?t(" и "," and "):" · ");
        for(int x:p.times)times.add(""+x);
        return times+t(" мин"," min")+repeatSuffix(p.repeat);
    }
    void eyebrow(LinearLayout l,String text){
        TextView v=flex(l,cut(txt(text.toUpperCase(Locale.ROOT),12,gold,true)));v.setLetterSpacing(.11f);
    }
    void section(LinearLayout l,String title){
        gap(l,20);TextView heading=put(l,lines(txt(title.toUpperCase(Locale.ROOT),11,gold,true),15.62f));
        heading.setLetterSpacing(1.3f/11);gap(l,12);rule(l,line);
    }
    String language(String id){return id.equals("system")?t("Как в системе","System default"):id.equals("ru")?"Русский":"English";}
    void languages(){
        Panel p=sheet(t("Язык приложения","App language"));
        for(String id:new String[]{"system","ru","en"})check(p.body,language(id),id.equals("system")&&id.equals(s("language"))?t("Русский","English"):"",id.equals(s("language")),()->{close();command("uiLanguage","language",id);});
    }
    String iconName(String id){
        return switch(id){case "moon"->t("Лунный латте","Moon latte");case "sun"->t("Солнышко","Sunshine");case "cat"->t("Котёнок","Kitten");default->t("По времени","Automatic");};
    }
    // The settings thumbnails use the round 3.11 artwork, independently of the
    // device's adaptive launcher mask. Outline clipping is ineffective in software.
    View iconPreview(int resource){
        AdaptiveIconDrawable icon=(AdaptiveIconDrawable)getDrawable(resource);
        Drawable cup=icon.getForeground().mutate();
        int[] colors=((GradientDrawable)icon.getBackground()).getColors();
        return new View(this){
            final Paint background=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onSizeChanged(int w,int h,int oldW,int oldH){
                if(w<=0||h<=0)return;
                background.setShader(new LinearGradient(0,0,.3f*w,h,colors,null,Shader.TileMode.CLAMP));
                // Restore the transparent padding around the launcher foreground.
                int inset=Math.round(w*AdaptiveIconDrawable.getExtraInsetFraction());
                cup.setBounds(-inset,-inset,w+inset,h+inset);
            }
            protected void onDraw(Canvas canvas){
                float radius=getWidth()*.5f;
                canvas.drawCircle(radius,radius,radius,background);
                cup.draw(canvas);
            }
        };
    }
    void icons(){
        Panel p=sheet(t("Иконка приложения","App icon"));
        int[] times={1380,480,720,1380};String[] ids={"auto","moon","sun","cat"};
        StringJoiner hint=new StringJoiner("\n");
        for(int i=0;i<3;i++)hint.add(iconName(ids[i+1])+" · "+clock(times[i])+"–"+clock(times[i+1]));
        int[] previews={launcher_moon,launcher_sun,launcher_cat};
        for(int i=0;i<ids.length;i++){
            if(i>0)rule(p.body,thin);
            String id=ids[i];
            LinearLayout end=row();if(id.equals(s("iconMode"))){add(end,mark(),21,21);gap(end,12);}
            if(i==0)add(end,pic(ic_clock,28,gold),28,28);
            else add(end,iconPreview(previews[i-1]),44,44);
            item(p.body,0,iconName(id),i==0?hint.toString():"",end,()->{up();command("iconMode","mode",id);});
        }
    }
    String format(int f){return f==0?t("Как в системе","System default"):f+t(f==12?" часов":" часа","-hour");}
    void formats(){
        Panel p=sheet(t("Формат времени","Time format"));
        for(int f:new int[]{0,24,12})check(p.body,format(f),f==0?"":f==12?"6:00 PM":"18:00",n("format")==f,()->{up();command("format","format",f);});
    }
    void preferences(LinearLayout l){
        preferencesList=l;
        LinearLayout top=put(l,row());top.setClipChildren(false);TextView titleView=flex(top,serif(t("Настройки","Settings"),32));
        titleView.setTag("settingsTitle");titleView.setLetterSpacing(-1.8f/32);add(top,coffee(),78,62);
        section(l,t("Приложение","App"));
        option(l,ic_globe,t("Язык приложения","App language"),language(s("language")),this::languages);
        option(l,ic_cup,t("Иконка приложения","App icon"),iconName(s("iconMode")),this::icons);
        option(l,ic_clock,t("Формат времени","Time format"),format(n("format")),this::formats);
        boolean random=ClockDesign.random(this);
        String clockTitle=t("Случайные часы","Random clocks");
        item(l,ic_shuffle,clockTitle,random?t("Новые при каждом входе","New on each app open"):t("Текущие часы закреплены","Current designs are fixed"),toggle(random,clockTitle,()->{
            ClockDesign.setRandom(this,!random);changed(true);
        }),null);
        rule(l,thin);
        option(l,ic_people,t("Аккаунты","Accounts"),t("Названия и порядок · ","Names and order · ")+list("accounts").size(),this::accounts);
        option(l,ic_send,s("botName"),!has("bot")?t("Подключите личного бота","Connect your bot"):has("poll")?s("status"):t("На паузе","Paused"),this::telegram);
        option(l,ic_moon,t("Работа в фоне","Background activity"),has("poll")?t("Автозапуск после разблокировки","Start after unlock"):t("Наблюдение приостановлено","Monitoring paused"),this::background);
        String photos=t("Фото из Telegram","Telegram photos");
        item(l,ic_cup,photos,has("lab")?t("В демо доступны только кружки","Demo uses cups only"):t("Если фото нет, появится кружка","Show a cup if no photo is available"),toggle(has("importPhotos"),photos,()->command("photoImport","enabled",!has("importPhotos"))),null);
        section(l,t("Напоминания","Reminders"));
        option(l,ic_calendar,t("Расписание по умолчанию","Default schedule"),hoursLabel(null),()->schedule("",null));
        option(l,ic_clock,t("Режим по умолчанию","Default alerts"),summary(s("template")),()->mode("template","","","",s("template")));
        option(l,ic_puzzle,t("Головоломки","Puzzles"),kindLabel(n("def")),this::puzzles);
        option(l,ic_play,t("Проверить режим","Test default alerts"),t("1 минута = 1 секунда","1 minute = 1 second"),this::tryDefaults);
        if(has("lab"))item(l,ic_send,t("Тестовое сообщение","Test message"),t("Демо без Telegram","Demo without Telegram"),null,this::lab);
        section(l,t("Доступ","Permissions"));
        for(String[] a:new String[][]{{"notify","Уведомления","Notifications"},{"exact","Точные будильники","Exact alarms"},{"full","На заблокированном экране","Lock screen"},{"battery","Без ограничений батареи","Unrestricted battery use"},{"overlay","Поверх других приложений","Display over other apps"}}){
            boolean overlay=a[0].equals("overlay");
            String hint=overlay?t("Автоматически открывать экран будильника","Open the alarm screen automatically"):"";
            View access;
            if(has(a[0]))access=mark();
            else{
                LinearLayout grant=row();
                add(grant,txt(t("Разрешить","Allow"),14,gold,true),-2,-2);gap(grant,6);
                add(grant,pic(ic_right,18,gold),18,18);
                access=grant;
            }
            item(l,0,t(a[1],a[2]),hint,access,()->{
                    if(overlay)alarmAccess();else command(a[0]);
                })
                .setMinimumHeight(dp(66)-border());
            rule(l,thin);
        }
        item(l,0,t("Статус в шторке","Status notification"),has("channel")?t("Отображается","Visible"):t("Скрыт","Hidden"),null,()->command("channel"));
        gap(l,40);
        TextView attribution=center(small(l,t("Данные о городах","City data")));
        attribution.setTextColor(gold);pad(attribution,8,12);
        tap(attribution,()->{
            Panel panel=sheet(t("Данные о городах","City data"));
            copy(panel.body,t("Справочник работает без интернета. Время рассчитывает Android.","The city list works offline. Android calculates local time."));
            note(panel.body,t("GeoNames · CC BY 4.0. Данные отобраны, дополнены и сжаты. Дополнительные названия из Wikidata · CC0.","GeoNames · CC BY 4.0. Data filtered, enriched and compressed. Additional labels from Wikidata · CC0."));
            for(String url:new String[]{"https://www.geonames.org/","https://creativecommons.org/licenses/by/4.0/","https://www.wikidata.org/"})
                option(panel.body,0,url.substring(8),"",()->open(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url))));
        });
        center(lines(small(l,"Caffeine · "+getStringVersion()),20)).setLetterSpacing(.3f/13);
        gap(l,6);
    }
    void alarmAccess(){
        Panel panel=sheet(t("Экран будильника","Alarm screen"));
        LinearLayout l=panel.body;
        panel.refresh=()->{
            l.removeAllViews();
            boolean granted=has("overlay");
            copy(l,t("Когда вы в другом приложении, Caffeine откроет будильник со свайпом. Обычные сообщения останутся уведомлениями.","While you use another app, Caffeine opens the swipe-to-dismiss alarm. Regular messages stay in notifications."));
            gap(l,12);
            item(l,ic_bell,t("Поверх других приложений","Display over other apps"),granted?t("Разрешено","Allowed"):t("Выберите Caffeine и включите доступ","Choose Caffeine and allow access"),granted?mark():null,()->command("overlay"));
            rule(l,divider);
            item(l,ic_moon,t("На заблокированном экране","Lock screen"),has("full")?t("Разрешено","Allowed"):t("Разрешите полноэкранные уведомления","Allow full-screen notifications"),has("full")?mark():null,()->command("full"));
            if(!granted){
                gap(l,14);
                put(l,h3(t("Переключатель недоступен?","Switch disabled?")));
                note(l,t("Нажмите на выключенный переключатель в Android и закройте предупреждение. Откройте сведения о приложении → ⋮ → «Разрешить запрещённые настройки». Подтвердите действие и вернитесь сюда, чтобы включить показ поверх приложений.","Tap the disabled switch in Android and close the warning. Open App info → ⋮ → Allow restricted settings. Confirm, then return here to enable Display over other apps."));
                btn(l,t("Сведения о приложении","Open app info"),0,()->command("appInfo"));
            }
        };
        panel.refresh.run();
    }
    String getStringVersion(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException e){return "";}
    }
    void telegram(){
        Panel p=sheet("Telegram");LinearLayout l=p.body;
        p.refresh=()->{
            l.removeAllViews();
            if(has("bot")){
                put(l,h3(s("botName")));gap(l,11);copy(l,has("poll")?s("status"):t("На паузе","Paused"));
                btn(l,has("poll")?t("Переподключить","Reconnect"):t("Возобновить","Resume"),0,()->command("reconnect"));
                if(has("poll"))btn(l,t("Приостановить все чаты","Pause all chats"),0,()->command("pause"));
            }else{
                copy(l,t("Создайте отдельного бота командой /newbot. Включите Secretary Mode в его настройках и введите токен в Caffeine.","Create a dedicated bot with /newbot. Enable Secretary Mode in its settings and enter the token in Caffeine."));
                btn(l,t("Открыть @BotFather","Open @BotFather"),0,()->command("botfather"));
                btn(l,t("Ввести токен","Enter token"),1,()->command("token"));
            }
            TextView hint=note(l,t("В Telegram выберите «Настройки → Автоматизация чатов» и дайте боту доступ к нужным ЛС.","In Telegram, open Settings → Chat Automation and give the bot access to the private chats you choose."));
            hint.setPadding(dp(3),0,dp(3),dp(has("bot")?1:2));
            if(!list("accounts").isEmpty()){
                gap(l,11);put(l,h3(t("Новые чаты","New chats")));
                note(l,t("Чат появится после первого входящего или исходящего сообщения, которое получит бот. Включите наблюдение, чтобы применять режим по умолчанию. Иначе чат появится выключенным.","Chats appear after the bot receives the first incoming or outgoing message. Turn on monitoring to use the default alerts. Otherwise new chats will start with monitoring off."));
            }
            for(JSONObject a:list("accounts")){
                boolean auto=a.optBoolean("auto");String label=t("Включать наблюдение автоматически","Monitor new chats automatically");
                item(l,ic_chat,a.optString("name"),label,toggle(auto,label,()->command(auto?"noauto":"auto","owner",a.optString("key"))),null);rule(l,thin);
            }
            if(has("bot"))btn(l,t("Забыть бота","Forget bot"),2,()->ask(t("Забыть бота?","Forget bot?"),t("Токен и список чатов будут удалены с устройства.","The bot token and chat list will be removed from this device."),t("Забыть","Forget"),()->command("forget")));
        };p.refresh.run();
    }
    String stamp(String key){
        long v=data.optLong(key);return v==0?"—":new java.text.SimpleDateFormat(has("is24")?"HH:mm:ss":"h:mm:ss a",Locale.US).format(new Date(v));
    }
    void background(){
        Panel p=sheet(t("Работа в фоне","Background activity"));bgPanel=p;
        LinearLayout l=p.body;
        p.refresh=()->{
            l.removeAllViews();String title=t("Связь во сне","Keep connected during sleep");
            item(l,ic_moon,title,t("До секунды на обработку новых сообщений. Во время ожидания блокировка сна выключена.","Up to one second for new messages. No wake lock while waiting."),toggle(has("cpu"),title,()->command("cpu")),null);
            rule(l,divider);item(l,0,t("Автозапуск","Auto-start"),has("poll")?t("После первой разблокировки","After the first unlock"):t("Пауза","Paused"),null,null);
            rule(l,line);
            TextView a=statusRow(l,t("Ответ Telegram","Telegram response"));rule(l,divider);
            TextView b=statusRow(l,t("С погашенным экраном","Screen off"));rule(l,divider);
            String reason=switch(s("reason")){
                case "update"->t("После обновления","After update");
                case "sticky"->t("Перезапуск службы","Service restarted");
                case "boot"->t("После разблокировки","After unlock");
                default->t("Последний запуск службы","Last service start");
            };
            statusRow(l,reason).setText(data.optLong("boot")==0?t("Нет данных","No data"):stamp("boot"));
            rule(l,divider);
            bgRefresh=()->{a.setText(stamp("check"));b.setText(stamp("dark"));};bgRefresh.run();
            note(l,s("warning").isEmpty()?t("Для своевременной доставки разрешите приложению работать без ограничений батареи.","For timely delivery, allow unrestricted battery use."):s("warning"));
        };p.refresh.run();
    }
    TextView statusRow(LinearLayout l,String title){
        LinearLayout box=put(l,col());box.setPadding(0,floorDp(14),0,floorDp(14));put(box,h3(title));gap(box,3);return small(box,"");
    }
    void lab(){
        Panel p=sheet(t("Тестовое сообщение","Test message"));
        note(p.body,t("Входящее запускает настоящий таймер Android. Для ускорения минуты заменены секундами.","An incoming message starts a real Android timer. One second represents one minute."));
        for(JSONObject c:list("chats")){
            String k=c.optString("key");if(!c.optBoolean("on")||k.equals("test"))continue;
            rule(p.body,divider);LinearLayout sample=put(p.body,col());pad(sample,0,16);
            put(sample,lines(txt(name(c),15,cream,true),21.3f));gap(sample,11);LinearLayout r=put(sample,row());
            flex(r,button(t("Входящее","Incoming"),1,()->{close();command("fake","key",k);}));gap(r,10);
            flex(r,button(t("Ответить","Reply"),0,()->{close();command("reply","key",k);}));
        }
        if(p.body.getChildCount()==1)small(p.body,t("Включите чат для теста","Enable a chat to test"));
        p.action(t("Сбросить демо","Reset demo"),0,()->{close();command("resetDemo");});
    }
    void accounts(){
        Panel p=sheet(t("Аккаунты","Accounts"));
        p.refresh=()->{
            p.body.removeAllViews();
            if(list("accounts").isEmpty())copy(p.body,t("Подключите первый аккаунт Telegram.","Connect your first Telegram account."));
            else note(p.body,t("Нажмите на название, чтобы изменить его. Потяните за полоски справа, чтобы изменить порядок.","Tap a name to edit it. Drag the bars on the right to reorder accounts."));
            LinearLayout rows=put(p.body,col());
            // Draw separators without adding children to the draggable account list.
            GradientDrawable div=bg(divider,0);div.setSize(1,border());
            rows.setDividerDrawable(div);
            rows.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE|LinearLayout.SHOW_DIVIDER_END);
            for(JSONObject a:list("accounts")){
                String key=a.optString("key");int count=0;
                for(JSONObject c:list("chats"))if(c.optString("owner").equals(key))count++;
                ImageView handle=pic(ic_grip,24,gold);pad(handle,12,12);handle.setTag(48);
                handle.setContentDescription(t("Перетащите","Drag"));
                int position=rows.getChildCount()+1;
                LinearLayout r=item(rows,0,a.optString("name"),plural(count),handle,()->renameAccount(a));r.setTag(key);
                r.addView(txt(""+position,13,grey,true),0,new LinearLayout.LayoutParams(dp(20),-2));
                r.setMinimumHeight(dp(66));r.setPadding(0,dp(6),0,dp(6));
                handle.setOnTouchListener(new View.OnTouchListener(){
                    float offset;
                    public boolean onTouch(View view,MotionEvent e){
                        int[] pos=new int[2];rows.getLocationOnScreen(pos);
                        float y=e.getRawY()-pos[1];int idx=rows.indexOfChild(r);
                        switch(e.getActionMasked()){
                            case MotionEvent.ACTION_DOWN:offset=y-r.getTop();rows.requestDisallowInterceptTouchEvent(true);r.setElevation(dp(6));r.setBackground(bg(brown,14));break;
                            case MotionEvent.ACTION_MOVE:
                                r.setTranslationY(y-offset-r.getTop());
                                int[] top=new int[2];p.area.getLocationOnScreen(top);
                                if(e.getRawY()<top[1]+dp(25))p.area.scrollBy(0,-dp(8));
                                if(e.getRawY()>top[1]+p.area.getHeight()-dp(25))p.area.scrollBy(0,dp(8));
                                break;
                            case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP:
                                rows.requestDisallowInterceptTouchEvent(false);
                                r.setTranslationY(0);r.setElevation(0);r.setBackground(null);
                                if(e.getActionMasked()==MotionEvent.ACTION_UP){
                                    ArrayList<String> ids=new ArrayList<>();int to=0;
                                    for(int i=0;i<rows.getChildCount();i++){
                                        View child=rows.getChildAt(i);if(child==r)continue;
                                        ids.add((String)child.getTag());if(y>(child.getTop()+child.getBottom())/2f)to++;
                                    }
                                    ids.add(to,key);if(idx!=to)command("order","ids",new JSONArray(ids));
                                }
                        }
                        return true;
                    }
                });
            }
        };
        p.refresh.run();
        TextView add=p.action(t("Добавить аккаунт","Add account"),1,this::newAccount);
        Drawable plus=getDrawable(ic_plus).mutate();plus.setTint(0xff241612);plus.setBounds(0,0,dp(21),dp(21));
        add.setCompoundDrawables(plus,null,null,null);add.setCompoundDrawablePadding(dp(10));
        add.addOnLayoutChangeListener((v,x,y,r,b,ox,oy,or,ob)->{
            int space=Math.max(dp(8),(int)((r-x-dp(31)-add.getPaint().measureText(add.getText().toString()))/2));
            if(v.getPaddingLeft()!=space)v.setPadding(space,dp(11),space,dp(11));
        });
    }
    void renameAccount(JSONObject account){
        String title=t("Название аккаунта","Account name");
        Panel panel=sheet(title);
        String alias=account.optString("alias");
        EditText edit=field(panel.body,alias,account.optString("name"),false,48);
        note(panel.body,t("Только в Caffeine. Оставьте поле пустым, чтобы использовать имя из Telegram.","Only in Caffeine. Leave blank to use the Telegram name."));
        Runnable save=()->{
            String value=edit.getText().toString().trim();
            up();command("renameAccount","owner",account.optString("key"),"name",value);
        };
        done(edit,save);panel.ok(t("Сохранить","Save"),save);focus(edit);edit.selectAll();
    }
    void newAccount(){
        Panel p=sheet(t("Добавить аккаунт","Add account"));
        if(has("lab")){
            copy(p.body,t("Название в эмуляторе","Name in emulator"));gap(p.body,11);
            EditText e=field(p.body,"",t("Например, Учёба","For example, School"),false,48);
            note(p.body,t("Тестовый аккаунт без подключения к Telegram.","Test account without a Telegram connection."));
            Runnable save=()->{
                String v=e.getText().toString().trim();
                if(v.isEmpty())return;
                for(JSONObject a:list("accounts"))if(v.equalsIgnoreCase(a.optString("name"))){toast(t("Такой аккаунт уже есть","Account already exists"));return;}
                up();command("labAccount","name",v);
            };
            focus(e);done(e,save);p.ok(t("Добавить","Add"),save);
        }else if(!has("poll")||!s("botName").startsWith("@")){
            copy(p.body,t("Сначала подключите бота и дождитесь связи с Telegram.","Connect your bot first and wait for Telegram to respond."));p.ok(t("Подключение к Telegram","Connect Telegram"),this::telegram);
        }else{
            int count=list("accounts").size();
            copy(p.body,t("1. Переключитесь в Telegram на нужный аккаунт.","1. Switch to the account you want in Telegram."));gap(p.body,11);
            copy(p.body,t("2. Откройте «Настройки → Автоматизация чатов» и подключите бота ","2. Open Settings → Chat Automation and connect the bot ")+s("botName")+".");gap(p.body,11);
            copy(p.body,t("3. Разрешите доступ к нужным личным чатам и сохраните изменения.","3. Grant access to the private chats and save your changes."));
            note(p.body,t("Уже подключено? Аккаунт появится после нового сообщения в доступном боту чате или после изменения настроек подключения в Telegram. Список старых чатов не передаётся.","Already connected? Your account will appear after a new message in an allowed chat or a change to the bot connection settings in Telegram. Previous chats are not sent."));
            p.ok(t("Скопировать имя бота","Copy bot username"),()->command("copyBot"));
            p.refresh=()->{if(list("accounts").size()>count)up();};
        }
    }
}
