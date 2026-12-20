package ru.signalwatch;
import android.content.*;
import android.os.Build;
import static ru.signalwatch.Tick.*;

final class Lab {
    static boolean allowed(Context c){
        return (Build.HARDWARE.contains("ranchu")||Build.MODEL.contains("sdk_gphone")||Build.DEVICE.startsWith("emu")||Build.FINGERPRINT.contains("generic"))
            &&!p(c).contains("botKey");
    }
    static boolean active(Context c){return allowed(c)&&p(c).getBoolean("lab",false);}
    static void seed(Context c){
        if(!allowed(c)||active(c))return;
        SharedPreferences.Editor e=p(c).edit().putBoolean("lab",true).putInt("language",1);
        for(long owner:new long[]{101,102}){
            String account=owner==101?"Рабочий аккаунт":"Личный аккаунт";
            e.putLong("owner:demo"+owner,owner).putString("account:demo"+owner,account).putBoolean("enabled:demo"+owner,true);
        }
        e.commit();
        long now=System.currentTimeMillis()/1000;
        Chats.enable(Chats.register(c,101,301,"Рабочий аккаунт","Марина Орлова"),now);
        Chats.enable(Chats.register(c,101,302,"Рабочий аккаунт","Илья Соколов"),now);
        Chats.register(c,102,303,"Личный аккаунт","Анна Смирнова");
    }
    static void event(Context c,SharedPreferences d,boolean reply){
        if(!active(c)||d==null||!d.getBoolean("on",false))return;
        Chats.message(c,d.getLong("owner",0),d.getLong("peer",0),d.getString("account",""),d.getString("title",""),
            System.currentTimeMillis()/1000,System.currentTimeMillis(),reply);
    }
}
