package ru.signalwatch;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import static ru.signalwatch.Tick.*;

public class Sound extends Service {
    static Sound live;
    MediaPlayer player;
    String visible="";
    Handler handler=new Handler(Looper.getMainLooper());
    static void changed(){if(live!=null)live.sync();}
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent i,int flags,int seq){
        live=this;sync();return START_NOT_STICKY;
    }
    void sync(){
        handler.removeCallbacksAndMessages(null);
        String key=Chats.sounding(this);
        if(key==null){
            if(player!=null){player.release();player=null;}
            stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return;
        }
        SharedPreferences d=Chats.get(this,key);
        int kind=plan(d).kind(d.getInt("phase",1))==0?1:2;
        // Ring also turns the screen on. Avoid racing it with a second, system launch.
        boolean direct=Ring.showing||Dashboard.visible()||android.provider.Settings.canDrawOverlays(this);
        startForeground(2,notice(this,kind,direct));
        String token=key+"@"+d.getLong("id",0)+":"+d.getInt("phase",0);
        if(!visible.equals(token)){
            visible=token;
            if(direct&&!Ring.showing){
                try{
                    Intent face=new Intent(this,Ring.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    if(Dashboard.visible())Dashboard.foreground.startActivity(face);else startActivity(face);
                }catch(RuntimeException ignored){}
            }
        }
        // Android can silently reject a background activity launch. Only then
        // promote the quiet service notification to a heads-up alarm.
        if(direct&&!Ring.showing)handler.postDelayed(()->{
            if(!Ring.showing&&key.equals(Chats.sounding(this)))startForeground(2,notice(this,kind,false));
        },1200);
        handler.postDelayed(this::sync,Math.max(1,d.getLong("until",0)-System.currentTimeMillis()));
        if(player==null){
            try{
                player=MediaPlayer.create(this,R.raw.siren,alarmAudio,AudioManager.AUDIO_SESSION_ID_GENERATE);
                player.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
                player.setLooping(true);player.start();
            }catch(RuntimeException e){p(this).edit().putString("log","Ошибка воспроизведения").apply();}
        }
    }
    public void onDestroy(){if(live==this)live=null;handler.removeCallbacksAndMessages(null);if(player!=null)player.release();super.onDestroy();}
}
