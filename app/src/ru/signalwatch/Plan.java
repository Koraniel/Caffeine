package ru.signalwatch;
import java.util.*;
final class Plan {
    static final String DEFAULT="1|1|5|15:0,20:1";
    final boolean notify,alarms;
    final int repeat,notificationVolume,alarmVolume;
    final String notificationTone,alarmTone;
    final int[] times,kinds;
    Plan(String s){
        String[] fields=s.split("\\|",-1);
        if((fields.length!=4&&fields.length!=6&&fields.length!=8)||!fields[0].matches("[01]")||!fields[1].matches("[01]"))throw new IllegalArgumentException();
        // Existing chat modes and in-flight snapshots used the full alarm stream.
        notificationVolume=fields.length==4?100:percent(fields[4]);
        alarmVolume=fields.length==4?100:percent(fields[5]);
        notificationTone=fields.length==8?fields[6]:"";
        alarmTone=fields.length==8?fields[7]:"";
        notify=fields[0].equals("1"); alarms=fields[1].equals("1");
        repeat=Integer.parseInt(fields[2]);
        String[] slots=fields[3].split(",",-1);
        if(repeat<0||repeat>1440||slots.length>1440)throw new IllegalArgumentException();
        times=new int[slots.length];kinds=new int[slots.length];
        int prev=0;
        for(int i=0;i<times.length;i++){
            String[] pair=slots[i].split(":",-1);
            if(pair.length!=2)throw new IllegalArgumentException();
            times[i]=Integer.parseInt(pair[0]);kinds[i]=Integer.parseInt(pair[1]);
            if(times[i]<=prev||times[i]>1440||kinds[i]<0||kinds[i]>2)throw new IllegalArgumentException();
            prev=times[i];
        }
    }
    private static int percent(String value){
        int n=Integer.parseInt(value);
        if(n<0||n>100)throw new IllegalArgumentException();
        return n;
    }
    static String encode(boolean notify,boolean alarms,int repeat,String slots,int notificationVolume,int alarmVolume,
                         String notificationTone,String alarmTone){
        return (notify?"1":"0")+"|"+(alarms?"1":"0")+"|"+repeat+"|"+slots+"|"+notificationVolume+"|"+alarmVolume
                +"|"+notificationTone+"|"+alarmTone;
    }
    static String withoutTone(String config,String tone){
        if(tone.isEmpty()||!config.contains(tone))return config;
        String[] fields=config.split("\\|",-1);
        if(fields.length!=8)return config;
        if(fields[6].equals(tone))fields[6]="";
        if(fields[7].equals(tone))fields[7]="";
        return String.join("|",fields);
    }
    boolean has(int step){return alarms&&step>0&&(step<=times.length||repeat>0);}
    int kind(int step){return step<=0?0:kinds[Math.min(step,times.length)-1];}
    long minute(int step){return step<=times.length?times[step-1]:times[times.length-1]+(long)(step-times.length)*repeat;}
    long at(long base,boolean test,int step){return has(step)?base+minute(step)*(test?1000L:60000L):0;}
    int due(long base,boolean test,long now,int minimum){
        int step=minimum;
        long elapsed=(now-base)/(test?1000L:60000L);
        while(step<times.length&&times[step]<=elapsed)step++;
        if(step>=times.length&&repeat>0&&elapsed>=times[times.length-1])
            step=(int)Math.max(step,times.length+(elapsed-times[times.length-1])/repeat);
        return step;
    }
    long resume(long base,boolean test,long now,int step){
        long at=at(base,test,step);
        if(at==0||at>now)return at;
        long next=at(base,test,step+1);
        return Math.min(now+(test?100:5000),next==0?Long.MAX_VALUE:next-1);
    }
    static boolean wordsMatch(String expected,String actual){
        return expected.equalsIgnoreCase(actual.trim().replaceAll("\\s+"," "));
    }
}
