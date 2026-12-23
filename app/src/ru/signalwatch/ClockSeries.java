package ru.signalwatch;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import org.json.*;
import static ru.signalwatch.ClockDesign.store;
import static ru.signalwatch.ClockEvents.*;

/** A ringing series is independent of the next calendar occurrence of its alarm.
 * Only the in-app stop action removes it. Ring.mute clears just the sound. */
final class ClockSeries {
    static final String PREFIX="repeat:";
    private static final String ACTIVE="activeSeries";

    static List<JSONObject> active(Context c){
        List<JSONObject> list=new ArrayList<>();
        try{
            JSONArray rows=new JSONArray(store(c).getString(ACTIVE,"[]"));
            for(int i=0;i<rows.length();i++)list.add(rows.getJSONObject(i));
        }catch(JSONException e){android.util.Log.e("Clock","Invalid saved series",e);}
        return list;
    }
    static boolean hasActive(Context c){return store(c).contains(ACTIVE);}
    static String token(JSONObject a){return PREFIX+a.optString("id")+":"+a.optLong("started");}
    static String route(JSONObject a){return ROUTE+"-"+a.optString("id");}
    static boolean isClock(String route){return route.equals(ROUTE)||route.startsWith(ROUTE+"-");}

    static void persist(Context c,List<JSONObject> list){
        SharedPreferences.Editor edit=store(c).edit();
        if(list.isEmpty())edit.remove(ACTIVE);
        else edit.putString(ACTIVE,new JSONArray(list).toString());
        edit.commit();revision++;
    }
    static long nextRepeat(long due,int minutes,long now){
        long period=60000L*minutes;
        return due+(1+Math.max(0,now-due)/period)*period;
    }
    private static void advance(Context c,List<JSONObject> list,JSONObject run,long now){
        long next=nextRepeat(run.optLong("due"),run.optInt("repeat"),now);
        set(run,"due",next);
        persist(c,list);
        schedule(c,token(run),next);
    }
    static void start(Context c,JSONObject alarm,long now){
        List<JSONObject> list=active(c);
        for(JSONObject run:list)if(run.optString("id").equals(alarm.optString("id")))return;
        set(alarm,"started",now);set(alarm,"due",now);
        list.add(alarm);
        advance(c,list,alarm,now);
        ring(c,route(alarm),alarm,now);
    }
    static void fire(Context c,String token,long now){
        List<JSONObject> list=active(c);
        for(JSONObject run:list){
            if(!token(run).equals(token))continue;
            if(run.optLong("due")>now+500){schedule(c,token,run.optLong("due"));return;}
            advance(c,list,run,now);
            ring(c,route(run),run,now);
            return;
        }
    }
    static void stop(Context c,String token){
        List<JSONObject> list=active(c);
        for(int i=0;i<list.size();i++){
            JSONObject run=list.get(i);
            if(!token(run).equals(token))continue;
            list.remove(i);persist(c,list);
            schedule(c,token,0);
            Tick.clear(c,route(run),"");
            return;
        }
    }
    static void restore(Context c){
        long now=System.currentTimeMillis();
        List<JSONObject> list=active(c);
        for(JSONObject run:list){
            long due=Math.min(run.optLong("due"),now+run.optInt("repeat")*60000L);
            set(run,"due",Math.max(now+1000,due));
            schedule(c,token(run),run.optLong("due"));
        }
        if(!list.isEmpty())persist(c,list);
    }
    static String sounding(Context c){
        if(!hasActive(c))return null;
        long now=System.currentTimeMillis();
        for(JSONObject run:active(c)){
            String key=route(run);
            if(Chats.get(c,key).getLong("until",0)>now)return key;
        }
        return null;
    }
    static int toneUse(Context c,String tone,boolean clear){
        int count=0;
        JSONArray all=alarms(c);
        for(int i=0;i<all.length();i++){
            JSONObject row=all.optJSONObject(i);
            if(tone.equals(row.optString("tone"))){count++;if(clear)set(row,"tone","");}
        }
        if(clear&&count>0)store(c).edit().putString("alarms",all.toString()).apply();
        List<JSONObject> list=active(c);
        boolean changed=false;
        for(JSONObject run:list){
            if(!tone.equals(run.optString("tone")))continue;
            count++;
            if(clear){set(run,"tone","");changed=true;}
        }
        if(changed)persist(c,list);
        return count;
    }
}
