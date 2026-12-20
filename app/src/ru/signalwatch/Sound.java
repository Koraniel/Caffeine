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
        startForeground(2,notice(this,plan(d).kind(d.getInt("phase",1))==0?1:2,d.getLong("id",0)));
        String token=key+"@"+d.getLong("id",0)+":"+d.getInt("phase",0);
        if(!visible.equals(token)){
            visible=token;
            if(Dashboard.visible()||android.provider.Settings.canDrawOverlays(this)){
                try{
                    Intent face=new Intent(this,Ring.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    if(Dashboard.visible())Dashboard.foreground.open(face);else startActivity(face);
                }catch(RuntimeException ignored){}
            }
        }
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
