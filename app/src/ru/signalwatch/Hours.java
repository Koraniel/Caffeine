package ru.signalwatch;
import java.time.*;

final class Hours {
    static final String DEFAULT="31,540,1080";
    final int days,start,end;
    Hours(String value){
        String[] fields=value.split(",",-1);
        if(fields.length!=3)throw new IllegalArgumentException();
        days=Integer.parseInt(fields[0]);start=Integer.parseInt(fields[1]);end=Integer.parseInt(fields[2]);
        if(days<1||days>127||start<0||start>=1440||end<0||end>=1440)throw new IllegalArgumentException();
    }
    boolean includes(long seconds,ZoneId zone){
        ZonedDateTime local=Instant.ofEpochSecond(seconds).atZone(zone);
        int day=local.getDayOfWeek().getValue()-1,minute=local.getHour()*60+local.getMinute();
        if(start<end){
            if(minute<start||minute>=end)return false;
        }else if(start>end){
            if(minute<end)day=(day+6)%7;
            else if(minute<start)return false;
        }
        return (days&(1<<day))!=0;
    }
}
