package ru.signalwatch;
import android.content.*;
import android.provider.Settings;
import java.util.*;
import static ru.signalwatch.Tick.*;

final class Chats {
    static final String TEST="test";
    static int version;
    static SharedPreferences get(Context c,String key){
        return c.getSharedPreferences("dialog_"+key,0);
    }
    static Set<String> keys(Context c){
        return new TreeSet<>(p(c).getStringSet("dialogs",Collections.emptySet()));
    }
    static SharedPreferences register(Context c,long owner,long peer,String account,String title){
        String key=Rules.route(owner,peer);
        Set<String> all=keys(c);
        if(all.add(key))p(c).edit().putStringSet("dialogs",all).commit();
        SharedPreferences d=get(c,key);
        d.edit().putLong("owner",owner).putLong("peer",peer).putString("account",account).putString("title",title).apply();
        version++;
        return d;
    }
    static List<String> active(Context c){
        List<String> list=new ArrayList<>();
        Set<String> all=keys(c);all.add(TEST);
        for(String k:all)if(get(c,k).contains("id"))list.add(k);
        list.sort(Comparator.comparingLong(k->get(c,k).getLong("id",0)));
        return list;
    }
    static String sounding(Context c){
        String clock=ClockSeries.sounding(c);if(clock!=null)return clock;
        if(get(c,ClockEvents.ROUTE).getLong("until",0)>System.currentTimeMillis())return ClockEvents.ROUTE;
        for(String k:active(c))if(get(c,k).getLong("until",0)>System.currentTimeMillis())return k;
        return null;
    }
    static void migrate(Context c){
        SharedPreferences old=p(c);
        if(old.contains("multi"))return;
        String selected=old.getString("binding","");
        for(String k:old.getAll().keySet())if(k.startsWith("peer:")){
            int pos=k.lastIndexOf(':');if(pos<=5)continue;
            String cid=k.substring(5,pos);
            long owner=old.getLong("owner:"+cid,0),peer=Long.parseLong(k.substring(pos+1));
            if(owner<=0)continue;
            SharedPreferences d=register(c,owner,peer,old.getString("account:"+cid,""),old.getString(k,""));
            SharedPreferences.Editor e=d.edit();
            if(old.getBoolean("in:"+k,false))e.putBoolean("in",true);
            if(old.getBoolean("out:"+k,false))e.putBoolean("out",true);
            if(cid.equals(selected)&&peer==old.getLong("chat",0)&&old.getBoolean("on",false))
                e.putBoolean("on",true).putLong("since",old.getLong("since",0)).putLong("last",old.getLong("last",0));
            e.commit();
        }
        if(old.contains("id")){
            long owner=old.getLong("owner:"+selected,0),peer=old.getLong("chat",0);
            String route=old.getBoolean("test",false)?TEST:Rules.route(owner,peer);
            if(!route.equals(TEST)&&!keys(c).contains(route))
                register(c,owner,peer,"",old.getString("name","Сообщение"));
            SharedPreferences.Editor e=get(c,route).edit();
            for(String field:new String[]{"id","first","second"})e.putLong(field,old.getLong(field,0));
            for(String field:new String[]{"phase","quiet","scheduled","boot"})e.putInt(field,old.getInt(field,0));
            e.putBoolean("test",route.equals(TEST)).putBoolean("legacy",true).commit();
            old.edit().putString("legacyRoute",route).remove("id").commit();
            for(int i=1;i<=3;i++)nm(c).cancel(i);
        }
        old.edit().putBoolean("multi",true).commit();
    }
    static String display(SharedPreferences d){
        String alias=d.getString("alias","");
        return alias.isEmpty()?d.getString("title","Проверка сигнала").split("  ·  ")[0]:alias;
    }
    static String accountName(SharedPreferences root,long owner,String source){
        String custom=root.getString("accountAlias:"+owner,"");
        if(!custom.isEmpty())return custom;
        // Both existing installations and incoming updates store the full Telegram label.
        String suffix="  ·  "+owner;
        if(!source.endsWith(suffix))return source;
        String name=source.substring(0,source.length()-suffix.length());
        int at=name.lastIndexOf("  @");
        return (at>0?name.substring(0,at):name).trim();
    }
    static void renameAccount(SharedPreferences root,long owner,String input){
        String name=input.trim();
        if(owner<=0||name.length()>48)return;
        String key="accountAlias:"+owner;
        if(name.isEmpty())root.edit().remove(key).apply();
        else root.edit().putString(key,name).apply();
    }
    static void switchAccount(Context c,long owner,boolean on,long since){
        for(String key:keys(c)){
            SharedPreferences d=get(c,key);
            if(d.getLong("owner",0)!=owner)continue;
            if(on){
                if(!d.contains("on")&&!d.contains("custom"))d.edit().putString("custom",defaultMode(p(c))).apply();
                enable(d,since);
            }
            else{
                Tick.stopBell(key);
                if(d.contains("id"))clear(c,key,"");
                if(d.contains("on"))d.edit().putBoolean("on",false).apply();
            }
        }
        p(c).edit().putBoolean("paused:"+owner,!on).commit();
        version++;
    }
    static void drop(Context c,String key){
        Tick.stopBell(key);
        Set<String> all=keys(c);
        if(!all.remove(key))return;
        SharedPreferences d=get(c,key);
        if(d.contains("id"))clear(c,key,"");
        SharedPreferences.Editor edit=p(c).edit().putStringSet("dialogs",all).putBoolean("removed:"+key,true);
        long peer=d.getLong("peer",0),owner=d.getLong("owner",0);
        for(String k:p(c).getAll().keySet())if(k.startsWith("owner:")&&p(c).getLong(k,0)==owner){
            String legacy="peer:"+k.substring(6)+":"+peer;
            edit.remove(legacy).remove("in:"+legacy).remove("out:"+legacy);
        }
        if(p(c).getLong("chat",0)==peer)edit.remove("name").remove("chat");
        edit.commit();
        PhotoStore.remove(c,key);d.edit().clear().commit();version++;
    }
    static void forget(Context c){
        Tick.stopBell(null);
        for(String k:keys(c)){PhotoStore.remove(c,k);get(c,k).edit().clear().commit();}
        get(c,TEST).edit().clear().commit();
        p(c).edit().clear().putBoolean("multi",true).commit();version++;
    }
    static String normalize(String input){
        String value=input.trim().toLowerCase(Locale.ROOT).replaceFirst("^(https?://)?t[.]me/","").replaceFirst("/$","");
        if(value.matches("[1-9][0-9]{0,15}")&&Long.parseLong(value)<(1L<<52))return value;
        if(value.matches("@?[a-z][a-z0-9_]{0,31}"))return "@"+value.replace("@","");
        return "";
    }
    static void enable(SharedPreferences d,long since){
        if(d.getBoolean("on",false))return;
        d.edit().putBoolean("on",true).putLong("since",since)
            .putLong("last",Math.max(d.getLong("seen",0),d.getLong("last",0))).putString("log","").commit();
        version++;
    }
    static void configure(SharedPreferences d,String cfg,String hours){
        SharedPreferences.Editor e=d.edit().putString("custom",cfg).putBoolean("useHours",!hours.isEmpty());
        if(hours.isEmpty())e.remove("hours");else e.putString("hours",hours);
        e.apply();
    }
    static void arm(Context c,long owner,String account,String target,long since,String cfg,String hours){
        if(!hours.isEmpty())new Hours(hours);
        if(target.startsWith("@")){
            String key="pending:"+owner+":"+target;
            p(c).edit().putLong(key,since).putString("cfg:"+key,cfg).putString("hours:"+key,hours).commit();
            version++;
        }else{
            long peer=Long.parseLong(target);
            p(c).edit().remove("removed:"+Rules.route(owner,peer)).commit();
            SharedPreferences d=get(c,Rules.route(owner,peer));
            if(!d.contains("owner"))d=register(c,owner,peer,account,"ID "+target);
            configure(d,cfg,hours);
            enable(d,since);
        }
    }
    static String defaultMode(SharedPreferences root){
        return root.getString("template","1|1|5|15:0,20:"+root.getInt("default",1));
    }
    static class ToneUse {
        boolean defaults,active;
        int chats,pending;
    }
    private static boolean toneIn(SharedPreferences store,String key,String tone,boolean remove){
        String old=store.getString(key,""),updated=Plan.withoutTone(old,tone);
        if(old.equals(updated))return false;
        if(remove)store.edit().putString(key,updated).apply();
        return true;
    }
    // Read again at confirmation: a pending chat may have been added while the menu was open.
    static ToneUse toneUse(Context c,String tone,boolean remove){
        ToneUse use=new ToneUse();
        SharedPreferences root=p(c);
        use.defaults=toneIn(root,"template",tone,remove);
        use.defaults|=toneIn(root,"plan",tone,remove);
        for(String key:root.getAll().keySet())
            if(key.startsWith("cfg:")&&toneIn(root,key,tone,remove))use.pending++;
        Set<String> routes=keys(c);routes.add(TEST);
        for(String route:routes){
            SharedPreferences chat=get(c,route);
            boolean custom=toneIn(chat,"custom",tone,remove);
            boolean active=toneIn(chat,"snapshot",tone,remove);
            if(!route.equals(TEST)&&(custom||active))use.chats++;
            use.active|=active;
        }
        if(remove)version++;
        return use;
    }
    static void message(Context app,long owner,long peer,String account,String title,long date,long mid,boolean out){
        message(app,owner,peer,account,title,date,mid,out,"");
    }
    static void message(Context app,long owner,long peer,String account,String title,long date,long mid,boolean out,String username){
        String key=Rules.route(owner,peer);
        SharedPreferences root=p(app);

        String pending="pending:"+owner+":@"+username.toLowerCase(Locale.ROOT);
        long since=root.getLong(pending,0);
        boolean named=!username.isEmpty()&&since>0&&date>=since;
        if(root.getBoolean("removed:"+key,false)){
            if(!named)return;
            root.edit().remove("removed:"+key).commit();
        }
        SharedPreferences d=register(app,owner,peer,account,title);
        if(named){
            configure(d,root.getString("cfg:"+pending,Plan.DEFAULT),root.getString("hours:"+pending,""));
            if(!root.getBoolean("paused:"+owner,false))enable(d,since);
            root.edit().remove(pending).remove("cfg:"+pending).remove("hours:"+pending).commit();
        }
        long auto=root.getLong("auto:"+owner,0);
        if(!root.getBoolean("paused:"+owner,false)&&auto>0&&date>=auto&&!d.contains("on")&&!d.contains("seen")){
            d.edit().putString("custom",defaultMode(root)).apply();
            enable(d,auto);
        }
        d.edit().putBoolean(out?"out":"in",true).apply();
        if(!d.getBoolean("on",false)){
            d.edit().putLong("seen",Math.max(d.getLong("seen",0),mid)).apply();
            return;
        }
        if(d.contains("id")&&d.getLong("ends",Long.MAX_VALUE)<=System.currentTimeMillis())clear(app,key,"");
        Rules.Action action=Rules.event(true,d.getLong("peer",0),peer,d.getLong("since",0),date,
            d.getLong("last",0),mid,out,d.contains("id"),false);
        if(action==Rules.Action.IGNORE)return;
        if(out)Tick.stopBell(key);
        if(action==Rules.Action.CANCEL)clear(app,key,"Ответ в Telegram • повторы сняты");
        if(action==Rules.Action.START){
            boolean allowed=!d.getBoolean("useHours",false)||new Hours(d.getString("hours",Hours.DEFAULT))
                .includes(date,java.time.ZoneId.systemDefault());
            if(allowed)Tick.start(app,key);
        }
        d.edit().putLong("last",mid).apply();
    }
}
