package ru.signalwatch;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageManager;
import java.time.ZonedDateTime;


public final class LauncherIcon extends BroadcastReceiver {
    public void onReceive(Context context, Intent intent) { refresh(context); }

    static String mode(Context c) {
        return c.getSharedPreferences("interface",0).getString("iconMode","auto");
    }

    static synchronized void refresh(Context c) {
        ZonedDateTime now=ZonedDateTime.now();
        String choice=mode(c);
        boolean auto="auto".equals(choice);
        int selected=auto ? Foam.at(now.getHour()) : switch(choice){
            case "moon" -> 0;
            case "sun" -> 1;
            default -> 2;
        };
        PackageManager pm=c.getPackageManager();
        String[] aliases={".Moon",".Sun",".Cat"};
        var updates=new java.util.ArrayList<PackageManager.ComponentEnabledSetting>();
        for(int i=0;i<aliases.length;i++){
            ComponentName name=new ComponentName(c,c.getPackageName()+aliases[i]);
            int state=i==selected?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            if(pm.getComponentEnabledSetting(name)!=state)
                updates.add(new PackageManager.ComponentEnabledSetting(name,state,PackageManager.DONT_KILL_APP));
        }
        if(!updates.isEmpty())pm.setComponentEnabledSettings(updates);
        AlarmManager alarm=c.getSystemService(AlarmManager.class);
        PendingIntent next=PendingIntent.getBroadcast(c,0,new Intent(c,LauncherIcon.class),PendingIntent.FLAG_IMMUTABLE);
        if(!auto){alarm.cancel(next);return;}
        long at=Foam.nextIcon(now).toInstant().toEpochMilli();
        try {
            if(alarm.canScheduleExactAlarms()){
                alarm.setExact(AlarmManager.RTC,at,next);
                return;
            }
        } catch(SecurityException revoked) { /* Permission changed while scheduling. */ }
        alarm.set(AlarmManager.RTC,at,next);
    }
}
