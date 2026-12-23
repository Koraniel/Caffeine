package ru.signalwatch;

import android.app.*;
import android.content.*;
import android.os.SystemClock;
import java.time.*;
import java.util.*;
import org.json.*;
import static ru.signalwatch.ClockDesign.store;
import static ru.signalwatch.Tick.*;

/** The calendar alarms and the elapsed-duration timer have separate identities. */
public final class ClockEvents extends BroadcastReceiver {
    static final String TIMER="countdown",ROUTE="clock-ring";
    static final String FIRE="ru.signalwatch.CLOCK_FIRE";
    static int revision;
    static JSONArray alarms(Context c){
        try{return new JSONArray(store(c).getString("alarms","[]"));}
        catch(JSONException e){return new JSONArray();}
    }
    static void set(JSONObject row,String key,Object value){
        try{row.put(key,value);}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    static long next(int minute,int days,long now){
        ZoneId zone=ZoneId.systemDefault();
        LocalDate date=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        for(int i=0;i<=7;i++,date=date.plusDays(1)){
            if(days!=0&&(days&(1<<(date.getDayOfWeek().getValue()-1)))==0)continue;
            long at=date.atTime(minute/60,minute%60).atZone(zone).toInstant().toEpochMilli();
            if(at>now)return at;
        }
        throw new IllegalArgumentException();
    }
    static PendingIntent intent(Context c,String key){
        return PendingIntent.getBroadcast(c,0,new Intent(c,ClockEvents.class).setAction(FIRE+"."+key),PendingIntent.FLAG_IMMUTABLE);
    }
    static void schedule(Context c,String key,long at){
        if(at<=0){am(c).cancel(intent(c,key));return;}
        if(!am(c).canScheduleExactAlarms())throw new SecurityException();
        am(c).setAlarmClock(new AlarmManager.AlarmClockInfo(at,open(c,Main.class)),intent(c,key));
    }
    static void save(Context c,JSONArray all,JSONObject row,boolean remove){
        String key=row.optString("id");
        long at=!remove&&row.optBoolean("enabled")?next(row.optInt("minute"),row.optInt("days"),System.currentTimeMillis()):0;
        schedule(c,key,at);
        set(row,"next",at);
        JSONArray result=new JSONArray();
        for(int i=0;i<all.length();i++){
            JSONObject entry=all.optJSONObject(i);
            if(!key.equals(entry.optString("id")))result.put(entry);
        }
        if(!remove)result.put(row);
        store(c).edit().putString("alarms",result.toString()).commit();revision++;
    }
    static long left(Context c){
        SharedPreferences p=store(c);
        long deadline=p.getLong("elapsedDue",0);
        return deadline==0?p.getLong("left",300000):Math.max(0,deadline-SystemClock.elapsedRealtime());
    }
    // Android may push a very short alarm out to its minimum scheduling window.
    // Use the elapsed deadline while the activity is visible, and leave the
    // system alarm armed for process death or sleep. Both paths consume one ID.
    static final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    static Runnable shortDue;
    static void checkTimer(Context c){
        if(shortDue!=null)main.removeCallbacks(shortDue);
        shortDue=null;
        if(store(c).getLong("elapsedDue",0)==0)return;
        long remaining=left(c);
        if(remaining>6000)return;
        Context app=c.getApplicationContext();
        shortDue=()->{
            if(!Dashboard.visible()||store(app).getLong("elapsedDue",0)==0)return;
            if(left(app)>0){checkTimer(app);return;}
            new ClockEvents().onReceive(app,new Intent().setAction(FIRE+"."+TIMER));
        };
        main.postDelayed(shortDue,remaining);
    }
    static void timer(Context c,long total,long left,boolean start){
        long end=start?System.currentTimeMillis()+left:0;
        schedule(c,TIMER,end);
        store(c).edit().putLong("total",total).putLong("left",left)
            .putLong("elapsedDue",start?SystemClock.elapsedRealtime()+left:0).putLong("wallDue",end).commit();
        checkTimer(c);
        revision++;
    }
    static void restore(Context c,boolean boot){
        SharedPreferences p=store(c);
        long end=p.getLong("wallDue",0);
        if(end!=0){
            long remaining=boot?end-System.currentTimeMillis():left(c);
            if(remaining<=0&&boot)timer(c,p.getLong("total",300000),p.getLong("total",300000),false);
            else timer(c,p.getLong("total",300000),Math.max(1,remaining),true);
        }
        ClockSeries.restore(c);
        JSONArray all=alarms(c);
        for(int i=0;i<all.length();i++){
            JSONObject a=all.optJSONObject(i);
            if(!a.optBoolean("enabled"))continue;
            long at=next(a.optInt("minute"),a.optInt("days"),System.currentTimeMillis());
            schedule(c,a.optString("id"),at);set(a,"next",at);
        }
        p.edit().putString("alarms",all.toString()).apply();
        revision++;
    }
    static void ring(Context c,String route,JSONObject alarm,long now){
        boolean timer=alarm==null;
        String title=timer?Texts.pick(c,"Таймер","Timer"):alarm.optString("label");
        if(title.isEmpty())title=Texts.pick(c,"Будильник","Alarm");
        channels(c);
        // Only the countdown timer retains the existing default alert sound/level.
        Plan base=timer?new Plan(Chats.defaultMode(Tick.p(c))):null;
        String cfg=Plan.encode(false,true,0,"1:"+(timer?0:alarm.optInt("puzzle")),
                100,timer?base.alarmVolume:100,"",timer?base.alarmTone:alarm.optString("tone"));
        Chats.get(c,route).edit().putString("title",title).putString("snapshot",cfg).putLong("id",now)
            .putBoolean("countdown",timer).putInt("phase",1).remove("quiet")
            .putLong("until",now+60000).putLong("ends",now+60000).commit();
        c.startForegroundService(new Intent(c,Sound.class));
    }
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        if(action==null)return;
        try{
            if(!action.startsWith(FIRE+".")){
                if(am(c).canScheduleExactAlarms())restore(c,Intent.ACTION_BOOT_COMPLETED.equals(action));
                return;
            }
            String key=action.substring(FIRE.length()+1);
            boolean timer=key.equals(TIMER);
            SharedPreferences p=store(c);
            long now=System.currentTimeMillis();
            if(key.startsWith(ClockSeries.PREFIX)){ClockSeries.fire(c,key,now);return;}
            if(timer){
                if(!p.contains("elapsedDue")||p.getLong("elapsedDue",0)==0)return;
                if(left(c)>500){timer(c,p.getLong("total",300000),left(c),true);return;}
                long total=p.getLong("total",300000);
                timer(c,total,total,false);
                ring(c,ROUTE,null,now);
            }else{
                JSONArray all=alarms(c);
                JSONObject alarm=null;
                for(int i=0;i<all.length();i++)if(key.equals(all.optJSONObject(i).optString("id")))alarm=all.optJSONObject(i);
                if(alarm==null||!alarm.optBoolean("enabled")||alarm.optLong("next")>now+500)return;
                if(alarm.optInt("days")==0)set(alarm,"enabled",false);
                save(c,all,alarm,false);
                if(alarm.optInt("repeat")>0)ClockSeries.start(c,alarm,now);
                else ring(c,ROUTE,alarm,now);
            }
        }catch(SecurityException denied){android.util.Log.w("Clock","Alarm permission changed",denied);}
    }
}
