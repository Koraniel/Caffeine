package ru.signalwatch;

import android.app.AlarmManager;
import android.content.*;
import android.os.UserManager;
import static ru.signalwatch.Tick.*;

public final class Resume extends BroadcastReceiver {
    public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        boolean boot=Intent.ACTION_BOOT_COMPLETED.equals(action);
        boolean update=Intent.ACTION_MY_PACKAGE_REPLACED.equals(action);
        if(!boot&&!update&&!AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action))return;
        boolean unlocked=c.getSystemService(UserManager.class).isUserUnlocked();
        if(!unlocked)return;
        SharedPreferences s=p(c);
        if((boot||update)&&Rules.resume(unlocked,s.getBoolean("poll",false),s.contains("botKey"))){
            try{
                c.startForegroundService(new Intent(c,Watch.class).putExtra("source",boot?"boot":"update"));
            }catch(RuntimeException e){
                s.edit().putString("resumeError","Android не разрешил автозапуск. Проверьте ограничения батареи.").apply();
            }
        }
        channels(c);
        Chats.migrate(c);
        restore(c,!boot);
    }
}
