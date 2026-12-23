package ru.signalwatch;
import android.app.*;
import android.content.*;
import android.media.*;
import android.provider.Settings;
import static android.app.PendingIntent.*;

public class Tick extends BroadcastReceiver {
    static SharedPreferences p(Context c){return c.getSharedPreferences("prefs",0);}
    static NotificationManager nm(Context c){return c.getSystemService(NotificationManager.class);}
    static AlarmManager am(Context c){return c.getSystemService(AlarmManager.class);}
    static final AudioAttributes alarmAudio=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    static void channels(Context c){
        NotificationChannel a=new NotificationChannel("alarm",Texts.pick(c,"Будильник","Alarm"),4);
        a.setSound(null,alarmAudio);
        NotificationChannel m=new NotificationChannel("message",Texts.pick(c,"Новое сообщение","New message"),4);
        m.setSound(null,alarmAudio);
        nm(c).createNotificationChannel(new NotificationChannel("waiting",Texts.pick(c,"Ожидание ответа","Awaiting reply"),2));
        nm(c).createNotificationChannel(a);
        nm(c).createNotificationChannel(m);
    }
    static PendingIntent open(Context c,Class<?> cl){
        return getActivity(c,0,new Intent(c,cl),FLAG_IMMUTABLE);
    }
    static PendingIntent action(Context c,String route,int step,long id){
        String identity=Chats.get(c,route).getBoolean("legacy",false)?""+id:Rules.alarm(route,id);
        return getBroadcast(c,step,new Intent(c,Tick.class).setAction(identity).putExtra("route",route).putExtra("step",step),FLAG_IMMUTABLE|FLAG_UPDATE_CURRENT);
    }
    static Notification notice(Context c,int phase,boolean direct){
        boolean ring=phase>0;
        boolean alreadyVisible=ring&&direct;
        PendingIntent pi=open(c,ring?Ring.class:Main.class);
        Notification.Builder b=new Notification.Builder(c,alreadyVisible?"waiting":ring?"alarm":"message")
          .setSmallIcon(R.drawable.icon).setContentTitle(phase>=2?Texts.pick(c,"Будильник с задачей","Alarm with puzzle"):phase==1?Texts.pick(c,"Будильник Caffeine","Caffeine alarm"):Texts.pick(c,"Важное сообщение","Important message"))
          .setContentText(ring?Texts.pick(c,"Нажмите, чтобы открыть будильник","Tap to open the alarm"):Texts.pick(c,"Ожидается подтверждение","Awaiting confirmation"))
          .setCategory(ring?Notification.CATEGORY_ALARM:Notification.CATEGORY_MESSAGE)
          .setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(pi);
        if(ring&&!alreadyVisible)b.setFullScreenIntent(pi,true);
        return b.build();
    }
    static Notification waiting(Context c){
        return new Notification.Builder(c,"waiting").setSmallIcon(R.drawable.icon)
            .setContentTitle(Texts.pick(c,"Caffeine ждёт подтверждения","Caffeine is waiting for confirmation")).setContentText(Texts.pick(c,"Следующий сигнал по расписанию","Next alarm scheduled"))
            .setContentIntent(open(c,Main.class)).build();
    }
    static String config(Context c,SharedPreferences d){
        if(!d.contains("on")&&!d.contains("custom"))return Chats.defaultMode(p(c));
        return d.getString("custom",p(c).getString("plan",Plan.DEFAULT));
    }
    static Plan plan(SharedPreferences d){return new Plan(d.getString("snapshot",Plan.DEFAULT));}
    static void schedule(Context c,String route,SharedPreferences d,int step,long at){
        if(at!=0)am(c).setAlarmClock(new AlarmManager.AlarmClockInfo(at,open(c,Main.class)),action(c,route,step,d.getLong("id",0)));
        d.edit().putLong("next",at).putInt("scheduled",at==0?0:step).remove("retrySchedule").commit();
    }
    static void setLevel(MediaPlayer player,int percent){
        float gain=percent/100f;
        player.setVolume(gain,gain);
    }
    private static MediaPlayer bell;
    private static String bellRoute;
    static void stopBell(String route){
        if(bell!=null&&(route==null||route.equals(bellRoute))){
            bell.release();bell=null;bellRoute=null;
        }
    }
    static void bell(Context c,String route,Plan mode){
        if(mode.notificationVolume==0)return;
        stopBell(null);
        try{
            bell=Tones.player(c,false,mode.notificationTone,true);
            if(bell==null)return;
            bellRoute=route;
            setLevel(bell,mode.notificationVolume);
            bell.setOnCompletionListener(p->{if(p==bell)stopBell(route);});
            bell.start();
        }catch(RuntimeException ignored){stopBell(route);}
    }
    static void start(Context c,String route){
        boolean test=route.equals(Chats.TEST)||Lab.active(c);
        SharedPreferences d=Chats.get(c,route);Chats.version++;
        if(d.contains("id"))return;
        String cfg=config(c,d);
        Plan plan=new Plan(cfg);
        if(!nm(c).areNotificationsEnabled())return;
        boolean scheduled=plan.alarms&&am(c).canScheduleExactAlarms();
        if(plan.notify){
            Notification n=notice(c,0,false);
            if(!scheduled)n.flags&=~Notification.FLAG_ONGOING_EVENT;
            nm(c).notify(route,1,n);bell(c,route,plan);
        }
        if(!scheduled){
            if(plan.alarms)d.edit().putString("log",Texts.pick(c,"Разрешите точные будильники","Allow exact alarms")).apply();
            return;
        }
        long id=System.currentTimeMillis();
        d.edit().putInt("boot",Settings.Global.getInt(c.getContentResolver(),"boot_count",-1))
          .putString("snapshot",cfg).remove("quiet").remove("ends").remove("until").putLong("id",id)
          .putBoolean("test",test).putInt("phase",0).putString("log","").commit();
        try{schedule(c,route,d,1,plan.at(id,test,1));}
        catch(RuntimeException e){clear(c,route,Texts.pick(c,"Ошибка запуска будильника","Failed to start alarm"));}
    }
    static void restore(Context c,boolean force){
        int boot=Settings.Global.getInt(c.getContentResolver(),"boot_count",-1);
        for(String route:Chats.active(c)){
            SharedPreferences d=Chats.get(c,route);
            boolean reboot=d.getInt("boot",-1)!=boot;
            long now=System.currentTimeMillis();
            if(d.getLong("ends",Long.MAX_VALUE)<=now){clear(c,route,"");continue;}
            if(!reboot&&!force&&!d.getBoolean("retrySchedule",false)&&d.contains("next"))continue;
            boolean test=route.equals(Chats.TEST)||Lab.active(c);
            if(test&&reboot){clear(c,route,Texts.pick(c,"Тест завершён","Test finished"));continue;}
            long id=d.getLong("id",0);
            Plan plan=plan(d);
            int step=plan.due(id,test,now,d.getInt("phase",0)+1);
            if(!plan.has(step)){if(reboot)clear(c,route,"");continue;}
            try{
                if(!am(c).canScheduleExactAlarms())throw new SecurityException();
                int old=d.getInt("scheduled",0);
                if(old>0&&old!=step)am(c).cancel(action(c,route,old,id));
                if(!d.contains("snapshot")){
                    if(step!=1)am(c).cancel(action(c,route,1,id));
                    if(step!=2)am(c).cancel(action(c,route,2,id));
                    d.edit().putString("snapshot",Plan.DEFAULT).apply();
                }
                schedule(c,route,d,step,plan.resume(id,test,now,step));
                SharedPreferences.Editor e=d.edit().putInt("boot",boot);
                if(reboot)e.remove("until");
                e.commit();
                if(nm(c).areNotificationsEnabled()&&(plan.notify||d.getInt("phase",0)>0))nm(c).notify(route,1,waiting(c));
            }catch(RuntimeException err){d.edit().putBoolean("retrySchedule",true).apply();}
            Chats.version++;
        }
    }
    static void clear(Context c,String route,String reason){
        stopBell(route);
        SharedPreferences d=Chats.get(c,route);
        long id=d.getLong("id",0);
        int next=d.getInt("scheduled",0);
        if(next>0)am(c).cancel(action(c,route,next,id));
        if(!d.contains("snapshot"))for(int i=1;i<=2;i++)am(c).cancel(action(c,route,i,id));
        d.edit().remove("id").remove("snapshot").remove("phase").remove("until").remove("ends").remove("next")
            .remove("legacy").remove("retrySchedule").remove("quiet").putString("log",reason).commit();
        nm(c).cancel(route,1);Chats.version++;Sound.changed();
    }
    public void onReceive(Context c,Intent i){
        Chats.migrate(c);
        String route=i.getStringExtra("route");
        if(route==null)route=p(c).getString("legacyRoute","");
        SharedPreferences d=Chats.get(c,route);
        long id=d.getLong("id",0);
        String identity=d.getBoolean("legacy",false)?""+id:Rules.alarm(route,id);
        if(id==0||!identity.equals(i.getAction()))return;
        int step=i.getIntExtra("step",0);
        Plan plan=plan(d);
        if(step<=d.getInt("phase",0)||!plan.has(step))return;
        boolean test=route.equals(Chats.TEST)||Lab.active(c);
        long now=System.currentTimeMillis();
        step=plan.due(id,test,now,step);
        long until=now+(test?10000:60000);
        SharedPreferences.Editor e=d.edit().putLong("until",until).putInt("phase",step);
        if(!plan.has(step+1))e.putLong("ends",until);
        e.commit();Chats.version++;
        long at=plan.at(id,test,step+1);
        try{schedule(c,route,d,step+1,at);}
        catch(RuntimeException ex){d.edit().putBoolean("retrySchedule",true).apply();}
        if(at!=0)nm(c).notify(route,1,waiting(c));else nm(c).cancel(route,1);
        stopBell(route);
        try{c.startForegroundService(new Intent(c,Sound.class));}
        catch(RuntimeException ex){nm(c).notify(route,1,notice(c,plan.kind(step)==0?1:2,false));d.edit().putString("log",Texts.pick(c,"Ошибка звука","Audio error")).apply();}
    }
}
