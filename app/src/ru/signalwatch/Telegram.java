package ru.signalwatch;

import android.content.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.util.concurrent.*;
import static ru.signalwatch.Tick.*;

final class Telegram {
    static final Handler ui=new Handler(Looper.getMainLooper());
    static volatile Telegram live;
    static String status="";
    static int revision;
    static volatile boolean online;
    static volatile long lastCheck, lastDark;
    final PowerManager power;
    final PowerManager.WakeLock cpu;
    Thread worker;
    // No lock while waiting on the network. Bound each hand-off and the
    // total requested duration even if the same batch keeps being retried.
    static long eligibleAt;
    static volatile long acquisitions,responses,events,errors;
    synchronized void beginDelivery(){
        long now=SystemClock.elapsedRealtime();
        if(live!=this||power.isInteractive()||!prefs.getBoolean("keepCpu",true))return;
        synchronized(Telegram.class){
            if(now<eligibleAt)return;
            eligibleAt=now+120000;
            cpu.acquire(1000L);
            acquisitions++;
        }
    }
    synchronized void releaseCpu(){if(cpu.isHeld())cpu.release();}
    final Context app;
    final SharedPreferences prefs;
    volatile HttpsURLConnection network;
    volatile String token;
    long offset;
    Telegram(Context c){app=c.getApplicationContext();prefs=p(app);
        power=app.getSystemService(PowerManager.class);
        cpu=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ru.signalwatch:Telegram");
        cpu.setReferenceCounted(false);
    }
    static void init(Context c){
        if(live!=null)return;
        Chats.migrate(c);
        Telegram t=new Telegram(c);live=t;
        t.report("Подключение к Telegram…",false);
        t.worker=new Thread(()->{try{t.run();}finally{t.releaseCpu();}},"MayakBot");
        t.worker.start();
    }
    static void stop(){
        Telegram old=live;live=null;online=false;status="";revision++;
        if(old!=null){old.releaseCpu();old.worker.interrupt();}
        if(old!=null)new Thread(()->{HttpsURLConnection n=old.network;if(n!=null)n.disconnect();}).start();
    }
    void report(String msg,boolean ok){
        ui.post(()->{if(live==this&&(online!=ok||!msg.equals(status))){online=ok;status=msg;revision++;}});
    }
    static class Problem extends IOException {
        int code,wait;
        Problem(int code,int delay){this.code=code;wait=delay;}
    }
    JSONObject call(String method,JSONObject args)throws Exception{return request(method,args,false);}
    JSONObject request(String method,JSONObject args,boolean photo)throws Exception{
        if(live!=this)throw new InterruptedException();
        HttpsURLConnection n=(HttpsURLConnection)new URL("https://api.telegram.org/bot"+token+"/"+method).openConnection();
        if(!photo)network=n;
        boolean consumed=false;
        try{
            n.setInstanceFollowRedirects(false);n.setUseCaches(false);
            n.setConnectTimeout(12000);n.setReadTimeout(photo?12000:70000);
            n.setRequestMethod("POST");n.setRequestProperty("Content-Type","application/json");
            n.setDoOutput(true);
            try(OutputStream out=n.getOutputStream()){out.write(args.toString().getBytes("UTF-8"));}
            int code=n.getResponseCode();
            if(code!=200&&code!=429)throw new Problem(code,0);
            try(InputStream in=code==200?n.getInputStream():n.getErrorStream()){
                if(method.equals("getUpdates")){
                    JSONObject updates=new JSONObject().put("result",Updates.read(in));
                    consumed=true;return updates;
                }
                JSONObject data=new JSONObject(new String(in.readNBytes(4*1024*1024),"UTF-8"));
                if(!data.optBoolean("ok")){
                    JSONObject params=data.optJSONObject("parameters");
                    throw new Problem(data.optInt("error_code",code),params==null?0:params.optInt("retry_after"));
                }
                consumed=true;return data;
            }
        }finally{
            // Closing a completely consumed stream allows reuse of the HTTPS connection.
            if(!consumed)n.disconnect();
            if(!photo)network=null;
        }
    }
    void run(){
        try{token=new String(Vault.read(prefs.getString("botKey","")),"UTF-8");}
        catch(Exception e){report("Не удалось открыть ключ. Подключите бота заново.",false);return;}
        offset=prefs.getLong("offset",0);
        int delay=1;
        boolean checked=false;int conflicts=0;
        while(live==this){
            try{
                if(!checked){
                    JSONObject bot=call("getMe",new JSONObject()).getJSONObject("result");
                    String name="@"+bot.getString("username");
                    if(!bot.optBoolean("can_connect_to_business")){
                        report("Для "+name+" включите Secretary Mode в @BotFather.",false);
                        releaseCpu();Thread.sleep(15000);continue;
                    }
                    ui.post(()->{if(live==this){prefs.edit().putString("botName",name).apply();revision++;}});
                    checked=true;
                }
                JSONObject args=new JSONObject().put("timeout",online?(power.isInteractive()?25:50):0).put("limit",10).put("offset",offset)
                  .put("allowed_updates",new JSONArray().put("business_connection").put("business_message"));
                JSONArray list=call("getUpdates",args).getJSONArray("result");
                if(live!=this)return;
                responses++;events+=list.length();
                lastCheck=System.currentTimeMillis();
                if(!power.isInteractive()){
                    lastDark=lastCheck;
                    if(lastDark-prefs.getLong("darkCheck",0)>1800000)prefs.edit().putLong("darkCheck",lastDark).apply();
                }
                delay=1;conflicts=0;if(!online)report("Связь с Telegram установлена",true);
                for(int i=0;i<list.length()&&live==this;i++){
                    JSONObject update=list.getJSONObject(i);
                    long next=update.getLong("update_id")+1;
                    JSONObject conn=update.optJSONObject("business_connection"),m=update.optJSONObject("business_message");
                    if(m!=null){
                        String cid=m.getString("business_connection_id");
                        if(!prefs.contains("owner:"+cid)){
                            try{conn=call("getBusinessConnection",new JSONObject().put("business_connection_id",cid)).getJSONObject("result");}
                            catch(Problem e){if(e.code!=400&&e.code!=403)throw e;}
                        }
                    }
                    final JSONObject connection=conn;
                    FutureTask<Boolean> task=new FutureTask<>(()->{
                        if(live!=this)return false;
                        if(connection!=null)connection(connection);
                        if(m!=null)message(m);
                        return prefs.edit().putLong("offset",next).commit();
                    });
                    beginDelivery();
                    try{
                        ui.post(task);
                        if(!task.get())throw new IOException();
                    }finally{releaseCpu();}
                    offset=next;
                }
            }catch(InterruptedException e){return;}
            catch(Exception e){
                errors++;
                String msg="Нет связи с Bot API. Повторяю подключение…";
                if(e instanceof Problem err){
                    if(err.code==401||err.code==404){report("Telegram отклонил токен. Подключите бота заново.",false);return;}
                    if(err.code==409&&++conflicts>=4){report("Бот уже используется другим приложением. Создайте отдельного бота.",false);return;}
                    if(err.code==429){delay=Math.max(delay,err.wait);msg="Telegram просит подождать. Подключусь автоматически.";}
                }
                if(e instanceof ExecutionException)msg="Ошибка обработки события. Повторю автоматически.";
                report(msg,false);
                try{Thread.sleep(delay*1000L);}catch(InterruptedException stop){return;}
                delay=Math.min(30,delay*2);
            }
        }
    }
    static String label(JSONObject user){
        String name=(user.optString("first_name")+" "+user.optString("last_name")).trim();
        return name+(user.has("username")?"  @"+user.optString("username"):"")+"  ·  "+user.optLong("id");
    }
    void connection(JSONObject c)throws JSONException{
        String cid=c.getString("id");
        JSONObject owner=c.getJSONObject("user");
        boolean enabled=c.optBoolean("is_enabled");
        SharedPreferences.Editor edit=prefs.edit().putLong("owner:"+cid,owner.getLong("id"))
          .putBoolean("enabled:"+cid,enabled).putString("account:"+cid,label(owner));
        if(!enabled){
            edit.putString("log","Telegram отключил доступ. Проверьте автоматизацию чатов.");
        }
        edit.apply();revision++;
    }
    void message(JSONObject m)throws JSONException{
        String cid=m.getString("business_connection_id");
        if(!prefs.getBoolean("enabled:"+cid,false))return;
        JSONObject chat=m.optJSONObject("chat"),from=m.optJSONObject("from");
        if(chat==null||from==null||!"private".equals(chat.optString("type")))return;
        long owner=prefs.getLong("owner:"+cid,0),peer=chat.optLong("id"),sender=from.optLong("id");
        int direction=Rules.direction(owner,peer,sender,m.has("sender_business_bot")||m.optBoolean("is_from_offline"));
        if(direction==0||m.optLong("message_id")<=0)return;
        boolean out=direction>0;
        Chats.message(app,owner,peer,prefs.getString("account:"+cid,""),label(chat),m.getLong("date"),m.getLong("message_id"),out,chat.optString("username"));
    }
}
