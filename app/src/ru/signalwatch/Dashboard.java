package ru.signalwatch;
import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;

import java.util.*;
import org.json.*;
import static ru.signalwatch.Tick.*;

abstract class Dashboard extends Activity {
    static Dashboard foreground;
    static boolean visible(){return foreground!=null;}
    SharedPreferences prefs;
    final Handler handler=new Handler(Looper.getMainLooper());
    JSONObject data;
    boolean english;
    abstract void changed(boolean force);
    abstract void token();
    abstract void heartbeat();
    String pick(String ru,String en){return english?en:ru;}
    void toast(String s){android.widget.Toast.makeText(this,s,0).show();}
    void open(Intent i){
        try{startActivity(i);}catch(ActivityNotFoundException|SecurityException e){
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
        }
    }
    final Runnable pulse=new Runnable(){
        public void run(){
            if(foreground!=Dashboard.this)return;
            sync(false);heartbeat();
            handler.postDelayed(this,750);
        }
    };
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        prefs=p(this);
        english=Texts.en(this);
        channels(this);Watch.channel(this);Chats.migrate(this);
        Tick.restore(this,Telegram.live==null);
        if(prefs.getBoolean("poll",false))startForegroundService(new Intent(this,Watch.class));
        if(getIntent().getBooleanExtra("preview",false))Lab.seed(this);
        if(!Lab.active(this))getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(0xff1a120f);
        getWindow().setNavigationBarColor(0xff1a120f);
        Screen.edge(this);
    }
    protected void onResume(){
        super.onResume();foreground=this;LauncherIcon.refresh(this);Tick.restore(this,false);
        prev="";pulse.run();
    }
    protected void onPause(){
        if(foreground==this)foreground=null;
        handler.removeCallbacks(pulse);super.onPause();
    }
    void command(String op,Object... pairs){
        try{
            JSONObject j=new JSONObject().put("op",op);
            for(int i=0;i<pairs.length;i+=2)j.put((String)pairs[i],pairs[i+1]);
            action(j);sync(true);
        }catch(Exception e){toast(pick("Не удалось выполнить действие","Action failed"));}
    }
    String prev="";
    long checkAfter=Long.MAX_VALUE,sentCheck=-1;
    void sync(boolean force){

        int foam=Foam.now();
        boolean is24=Texts.is24(this);
        String stamp=is24+"/"+foam+"/"+Chats.version+"/"+Telegram.revision+"/"+prefs.getLong("autoTime",0);
        long checked=Telegram.lastCheck;
        if(!force&&prev.equals(stamp)&&System.currentTimeMillis()<checkAfter){
            // Empty long polls only change two timestamps, not the entire dashboard.
            if(sentCheck!=checked){
                try{data.put("check",checked).put("dark",Math.max(Telegram.lastDark,prefs.getLong("darkCheck",0)));}catch(JSONException ignored){}
                sentCheck=checked;
            }
            return;
        }
        checkAfter=Long.MAX_VALUE;
        try{
            JSONObject j=new JSONObject().put("language",Texts.language(this)).put("iconMode",LauncherIcon.mode(this)).put("foam",foam).put("is24",is24).put("format",Texts.format(this)).put("defaultHours",prefs.getString("defaultHours",Hours.DEFAULT));
            JSONArray contacts=new JSONArray(),pending=new JSONArray(),owners=new JSONArray();
            Map<Long,String> accounts=new TreeMap<>();
            Set<String> keys=Chats.keys(this);keys.add(Chats.TEST);
            for(String key:keys){
                SharedPreferences d=Chats.get(this,key);
                boolean test=key.equals(Chats.TEST);
                long now=System.currentTimeMillis();
                if(d.contains("id")&&d.getLong("ends",Long.MAX_VALUE)<=now)clear(this,key,"");
                if(d.getLong("until",0)>now)checkAfter=Math.min(checkAfter,d.getLong("until",0));
                if(test&&!d.contains("id"))continue;
                long owner=d.getLong("owner",0);
                if(!test)accounts.put(owner,d.getString("account",""));
                JSONObject row=new JSONObject().put("key",key).put("name",d.getString("title",Texts.pick(this,"Проверка сигнала","Test alarm")))
                    .put("owner",""+owner).put("on",d.getBoolean("on",false))
                    .put("configured",d.contains("custom")||d.contains("on")).put("cfg",config(this,d)).put("id",d.getLong("id",0)).put("next",d.getLong("next",0))
                    .put("step",d.getInt("phase",0)).put("quiet",d.getInt("quiet",0)).put("until",d.getLong("until",0))
                    .put("ends",d.getLong("ends",0)).put("snap",d.getString("snapshot",Plan.DEFAULT))
                    .put("error",d.getBoolean("retrySchedule",false)?Texts.pick(this,"Таймер не восстановлен","Timer could not be restored"):Texts.status(this,d.getString("log","")));
                if(!test){
                    row.put("useHours",d.getBoolean("useHours",false)).put("hours",d.getString("hours",""));
                    row.put("alias",d.getString("alias","")).put("cup",Portraits.cup(this,key))
                       .put("fixed",d.getBoolean("manualCup",false)).put("photo",Portraits.enabled(this)?PhotoStore.image(this,key,d):"");
                    checkAfter=Math.min(checkAfter,Portraits.load(this,key));
                    row.put("photoState",Portraits.state(key,d));
                }
                contacts.put(row);
            }
            for(String k:prefs.getAll().keySet()){
                if(k.startsWith("owner:")&&prefs.getBoolean("enabled:"+k.substring(6),false))
                    accounts.put(prefs.getLong(k,0),prefs.getString("account:"+k.substring(6),""));
                if(k.startsWith("pending:")){
                    String[] a=k.split(":",3);
                    pending.put(new JSONObject().put("owner",a[1]).put("name",a[2]).put("cfg",prefs.getString("cfg:"+k,Plan.DEFAULT)));
                }
            }
            LinkedHashSet<Long> ordered=new LinkedHashSet<>();
            for(String value:prefs.getString("accountOrder","").split(",")){
                if(!value.isEmpty()&&accounts.containsKey(Long.valueOf(value)))ordered.add(Long.valueOf(value));
            }
            ordered.addAll(accounts.keySet());
            for(long id:ordered){
                String source=accounts.get(id);
                if(Lab.active(this)&&id<=102)source=Texts.status(this,source);
                String display=Chats.accountName(prefs,id,source);
                if(display.isEmpty())display=pick("Аккаунт ","Account ")+(owners.length()+1);
                accounts.put(id,display);
                owners.put(new JSONObject().put("key",""+id).put("name",display)
                    .put("alias",prefs.getString("accountAlias:"+id,"")).put("auto",prefs.contains("auto:"+id)));
            }
            for(int i=0;i<contacts.length();i++){
                JSONObject row=contacts.getJSONObject(i);
                row.put("account",accounts.getOrDefault(row.optLong("owner"),""));
            }
            j.put("template",Chats.defaultMode(prefs)).put("importPhotos",Portraits.enabled(this)).put("overlay",Settings.canDrawOverlays(this));
            AudioManager audio=getSystemService(AudioManager.class);
            j.put("chats",contacts).put("accounts",owners).put("pending",pending)
              .put("def",prefs.getInt("default",1)).put("words",prefs.getInt("words",3)).put("lang",prefs.getInt("language",0))
              .put("bot",prefs.contains("botKey")).put("poll",prefs.getBoolean("poll",false)).put("online",Telegram.online)
              .put("botName",prefs.getString("botName","Telegram")).put("status",Texts.status(this,Telegram.status))
              .put("check",Telegram.lastCheck).put("dark",Math.max(Telegram.lastDark,prefs.getLong("darkCheck",0)))
              .put("boot",prefs.getLong("autoTime",0)).put("reason",prefs.getString("autoReason","")).put("warning",Texts.status(this,prefs.getString("resumeError","")))
              .put("cpu",prefs.getBoolean("keepCpu",true)).put("battery",getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()))
              .put("notify",nm(this).areNotificationsEnabled()).put("exact",am(this).canScheduleExactAlarms()).put("full",nm(this).canUseFullScreenIntent())
              .put("channel",nm(this).getNotificationChannel(Watch.CHANNEL).getImportance()!=0)
              .put("volume",audio.getStreamVolume(4)+" / "+audio.getStreamMaxVolume(4));
            if(Lab.active(this))j.put("lab",true).put("online",true).put("bot",true).put("poll",true)
                .put("botName",Texts.pick(this,"Демо на Android","Android demo")).put("status",Texts.pick(this,"Тестовые данные на эмуляторе","Sample data on the emulator"));
            data=j;prev=stamp;sentCheck=checked;
            changed(force);
        }catch(Exception e){toast(Texts.pick(this,"Не удалось загрузить настройки","Could not load settings"));}
    }
    void connect(){
        prefs.edit().putBoolean("poll",true).apply();
        startForegroundService(new Intent(this,Watch.class));
    }
    void action(JSONObject j)throws Exception{
        String op=j.getString("op"),key=j.optString("key"),cfg=j.optString("cfg",Plan.DEFAULT);
        if(op.equals("auto"))cfg=Chats.defaultMode(prefs);
        Plan plan=new Plan(cfg);
        long owner=j.optLong("owner",0),now=System.currentTimeMillis()/1000;
        SharedPreferences d=Chats.keys(this).contains(key)||key.equals(Chats.TEST)?Chats.get(this,key):null;
        if(op.equals("add")||op.equals("auto")||op.equals("test")||op.equals("enable")){
            if((plan.notify||plan.alarms)&&!nm(this).areNotificationsEnabled()){toast(Texts.pick(this,"Разрешите уведомления в настройках","Allow notifications in settings"));return;}
            if(plan.alarms&&!am(this).canScheduleExactAlarms()){toast(Texts.pick(this,"Разрешите точные будильники в настройках","Allow exact alarms in settings"));return;}
        }
        if(Lab.active(this)&&Arrays.asList("token","botfather","forget","pause","reconnect").contains(op)){toast(Texts.pick(this,"Демо без подключения к Telegram","Demo without Telegram"));return;}
        switch(op){
            case "iconMode":{
                String choice=j.getString("mode");
                if(choice.equals("auto")||choice.equals("moon")||choice.equals("sun")||choice.equals("cat")){
                    getSharedPreferences("interface",0).edit().putString("iconMode",choice).apply();
                    LauncherIcon.refresh(this);
                }
                break;
            }
            case "format":{
                int mode=j.getInt("format");
                if(mode==0||mode==12||mode==24)getSharedPreferences("interface",0).edit().putInt("format",mode).apply();
                break;}
            case "hours":{
                String value=j.getString("hours");
                new Hours(value);
                if(key.isEmpty())prefs.edit().putString("defaultHours",value).apply();
                else if(d!=null)d.edit().putString("hours",value).putBoolean("useHours",j.getBoolean("enabled")).apply();
                break;}
            case "uiLanguage":{
                String language=j.getString("language");
                var editor=getSharedPreferences("interface",0).edit();
                switch(language){
                    case "system" -> editor.remove("english");
                    case "ru","en" -> editor.putBoolean("english",language.equals("en"));
                    default -> {return;}
                }
                editor.apply();
                channels(this);Watch.channel(this);
                english=Texts.en(this);return;}
            case "template":prefs.edit().putString("template",cfg).apply();break;
            case "order":{
                JSONArray ids=j.getJSONArray("ids");
                LinkedHashSet<String> order=new LinkedHashSet<>();
                for(int i=0;i<ids.length();i++){
                    long id=ids.getLong(i);
                    if(id<=0)return;
                    order.add(Long.toString(id));
                }
                prefs.edit().putString("accountOrder",String.join(",",order)).apply();break;}
            case "labAccount":{
                if(!Lab.active(this))return;
                String label=j.getString("name").trim();
                if(label.isEmpty()||label.length()>48)return;
                long id=103;
                while(prefs.contains("owner:demo"+id))id++;
                prefs.edit().putLong("owner:demo"+id,id).putString("account:demo"+id,label)
                    .putBoolean("enabled:demo"+id,true).apply();break;}
            case "copyBot":{
                String bot=prefs.getString("botName","");
                if(bot.startsWith("@")){
                    getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Telegram",bot));
                }break;}
            case "renameAccount":Chats.renameAccount(prefs,owner,j.getString("name"));break;
            case "rename":
                if(d!=null){String value=j.getString("name").trim();if(value.length()<=64)d.edit().putString("alias",value).apply();}break;
            case "photoImport":Portraits.toggle(this,j.getBoolean("enabled"));break;
            case "avatar":
                if(d!=null){
                    int cup=j.getInt("cup");
                    if(cup>=0&&cup<10)d.edit().putInt("cup",cup).putBoolean("manualCup",true).apply();
                    else if(cup==-1)d.edit().putBoolean("manualCup",false).remove("photoAfter").remove("photoState").apply();
                }break;
            case "bulk":
                if(owner<=0)return;
                boolean turnOn=j.getBoolean("on");
                if(turnOn)for(String route:Chats.keys(this)){
                    SharedPreferences item=Chats.get(this,route);
                    if(item.getLong("owner",0)!=owner)continue;
                    Plan x=new Plan(config(this,item));
                    if((x.notify||x.alarms)&&!nm(this).areNotificationsEnabled()||x.alarms&&!am(this).canScheduleExactAlarms()){
                        toast(Texts.pick(this,"Сначала разрешите уведомления и будильники","Allow notifications and exact alarms first"));return;
                    }
                }
                Chats.switchAccount(this,owner,turnOn,now);
                if(!turnOn)for(String route:Chats.keys(this))if(Chats.get(this,route).getLong("owner",0)==owner)nm(this).cancel(route,1);
                break;
            case "appInfo":open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));break;
            case "overlay":open(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));break;
            case "fake":case "reply":Lab.event(this,d,op.equals("reply"));break;
            case "resetDemo":
                if(Lab.active(this)){
                    for(String k:Chats.active(this))clear(this,k,"");
                    Chats.forget(this);Lab.seed(this);
                }break;
            case "prefs":{
                int kind=j.getInt("def"),words=j.getInt("words"),lang=j.getInt("lang");
                if(kind<1||kind>2||words<1||words>20||lang<0||lang>1)return;
                prefs.edit().putInt("default",kind).putInt("words",words).putInt("language",lang).apply();break;}
            case "enable":case "edit":
                if(d!=null){d.edit().putString("custom",cfg).apply();if(op.equals("enable")){Chats.enable(d,now);prefs.edit().remove("paused:"+d.getLong("owner",0)).apply();}}
                break;
            case "disable":case "delete":
                if(d==null)return;
                if(op.equals("delete"))Chats.drop(this,key);
                else{if(d.contains("id"))clear(this,key,"");d.edit().putBoolean("on",false).apply();}
                nm(this).cancel(key,1);break;
            case "add":{
                String target=Chats.normalize(j.getString("target"));
                if(owner<=0||target.isEmpty()||target.equals(""+owner))return;
                prefs.edit().remove("paused:"+owner).apply();
                String account="";
                for(String k:prefs.getAll().keySet())if(k.startsWith("owner:")&&prefs.getLong(k,0)==owner)account=prefs.getString("account:"+k.substring(6),"");
                String hours=j.optBoolean("useHours",false)?j.getString("hours"):"";
                if(Lab.active(this)&&target.startsWith("@")){
                    long uid=10000000000L+Integer.toUnsignedLong(target.hashCode());
                    Chats.arm(this,owner,account,Long.toString(uid),now,cfg,hours);
                    Chats.register(this,owner,uid,account,target);break;
                }
                Chats.arm(this,owner,account,target,now,cfg,hours);
                break;}
            case "unwait":{
                String k="pending:"+owner+":"+j.getString("target");prefs.edit().remove(k).remove("cfg:"+k).remove("hours:"+k).apply();break;}
            case "auto":prefs.edit().remove("paused:"+owner).putLong("auto:"+owner,now).remove("cfg:auto:"+owner).apply();break;
            case "noauto":prefs.edit().remove("auto:"+owner).remove("cfg:auto:"+owner).apply();break;
            case "confirm":case "solve":
                if(d==null||!d.contains("id")||j.getLong("id")!=d.getLong("id",0))return;
                int step=d.getInt("phase",0);
                if(op.equals("solve"))open(new Intent(this,Ring.class).putExtra("route",key));
                else if(key.equals(Chats.TEST)||plan(d).kind(step)==0||step==d.getInt("quiet",0))clear(this,key,"");break;
            case "test":
                if(!Chats.get(this,Chats.TEST).contains("id")){
                    Chats.get(this,Chats.TEST).edit().putString("custom",cfg).apply();Tick.start(this,Chats.TEST);
                }break;
            case "token":token();break;
            case "botfather":open(new Intent(Intent.ACTION_VIEW,Uri.parse("https://t.me/BotFather")));break;
            case "reconnect":Telegram.stop();connect();break;
            case "pause":case "forget":
                if(!Chats.active(this).isEmpty()){toast(Texts.pick(this,"Сначала завершите таймеры","End active timers first"));return;}
                prefs.edit().putBoolean("poll",false).apply();Telegram.stop();stopService(new Intent(this,Watch.class));
                if(op.equals("forget"))Chats.forget(this);break;
            case "cpu":
                prefs.edit().putBoolean("keepCpu",!prefs.getBoolean("keepCpu",true)).apply();
                Telegram t=Telegram.live;if(t!=null&&!prefs.getBoolean("keepCpu",true))t.releaseCpu();break;
            case "channel":open(Watch.settingsIntent(this));break;
            case "notify":case "battery":case "full":case "exact":{
                if(op.equals("notify")&&!prefs.getBoolean("asked",false)){
                    prefs.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);break;
                }
                String a=op.equals("battery")?Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS:op.equals("full")?Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT:
                    op.equals("exact")?Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM:Settings.ACTION_APPLICATION_DETAILS_SETTINGS;
                open(new Intent(a,Uri.parse("package:"+getPackageName())));
                break;}
        }
        Chats.version++;
    }
}
