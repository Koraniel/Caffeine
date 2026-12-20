package ru.signalwatch;
import android.app.*;
import android.os.*;
import android.content.*;
import android.provider.Settings;
import static ru.signalwatch.Tick.*;

public class Watch extends Service {
    static final String CHANNEL="watch";
    static void channel(Context c){
        NotificationChannel background=new NotificationChannel(CHANNEL,Texts.pick(c,"Работа в фоне","Background activity"),NotificationManager.IMPORTANCE_LOW);
        background.setShowBadge(false);
        background.setDescription(Texts.pick(c,"Только статус фонового подключения. Можно скрыть без отключения будильников и сообщений.","Background connection status only. Hiding this will not disable alarms or messages."));
        nm(c).createNotificationChannel(background);
    }
    static Intent settingsIntent(Context c){
        return new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,CHANNEL);
    }
    // Passive diagnostics for adb dumpsys. No periodic sampler or network data.
    @Override protected void dump(java.io.FileDescriptor fd,java.io.PrintWriter out,String[] args){
        Telegram t=Telegram.live;
        out.println("caffeine pid="+android.os.Process.myPid()
            +" elapsed_ms="+SystemClock.elapsedRealtime()
            +" cpu_ms="+android.os.Process.getElapsedCpuTime()
            +" interactive="+getSystemService(PowerManager.class).isInteractive()
            +" online="+Telegram.online
            +" polls="+Telegram.responses
            +" updates="+Telegram.events
            +" errors="+Telegram.errors
            +" locks="+Telegram.acquisitions
            +" held="+(t!=null&&t.cpu.isHeld()));
    }
    public void onDestroy(){Telegram.stop();super.onDestroy();}
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent i,int flags,int seq){
        if(!p(this).getBoolean("poll",false)){stopSelf();return START_NOT_STICKY;}
        channel(this);
        PendingIntent settings=PendingIntent.getActivity(this,94,settingsIntent(this),PendingIntent.FLAG_IMMUTABLE);
        startForeground(9,new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.icon)
            .setOngoing(false).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_SECRET).setContentTitle(Texts.pick(this,"Фоновая работа","Running in the background"))
            .setContentIntent(open(this,Main.class))
            .addAction(new Notification.Action.Builder(null,Texts.pick(this,"Скрыть в настройках","Hide in settings"),settings).build()).build());
        String reason=i==null?"sticky":i.getStringExtra("source");
        if(reason!=null){
            p(this).edit().putLong("autoTime",System.currentTimeMillis()).putString("autoReason",reason).remove("resumeError").apply();
            Telegram.revision++;
        }
        Telegram.init(this);
        return START_STICKY;
    }
}
