package ru.signalwatch;

import android.content.*;
import android.database.Cursor;
import android.media.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;
import java.io.*;
import java.security.*;
import java.util.*;

final class Tones {
    private static final String LOCAL="local:";
    private static final String ALIAS="alias:";
    static boolean local(String tone){return tone.startsWith(LOCAL)&&tone.matches("local:[a-zA-Z0-9_-]{43}");}
    // Persist stable names in plans. Android can renumber raw resources on update.
    record BuiltIn(String id,int raw,String ru,String en){
        String title(Context c){return Texts.pick(c,ru,en);}
    }
    private static final List<BuiltIn> NOTIFICATIONS=List.of(
            new BuiltIn("caffeine:velvet",R.raw.n_velvet,"Бархат","Velvet"),
            new BuiltIn("caffeine:drop",R.raw.n_drop,"Капля","Drop"),
            new BuiltIn("caffeine:porcelain",R.raw.n_porcelain,"Фарфор","Porcelain"),
            new BuiltIn("caffeine:beans",R.raw.n_beans,"Кофейные зёрна","Coffee beans"),
            new BuiltIn("caffeine:caramel",R.raw.n_caramel,"Карамель","Caramel"),
            new BuiltIn("caffeine:double_shot",R.raw.n_double_shot,"Двойной шот","Double shot"),
            new BuiltIn("caffeine:static",R.raw.n_static,"Помехи","Static"),
            new BuiltIn("caffeine:timer",R.raw.n_timer,"Таймер","Timer"),
            new BuiltIn("caffeine:zap",R.raw.n_zap,"Разряд","Zap"));
    private static final List<BuiltIn> ALARMS=List.of(
            new BuiltIn("caffeine:twin_bell",R.raw.a_twin_bell,"Механический будильник","Twin bell"),
            new BuiltIn("caffeine:grinder",R.raw.a_grinder,"Кофемолка","Grinder"),
            new BuiltIn("caffeine:whistle",R.raw.a_whistle,"Свист чайника","Kettle whistle"),
            new BuiltIn("caffeine:redline",R.raw.a_redline,"Красная зона","Redline"),
            new BuiltIn("caffeine:buzzer",R.raw.a_buzzer,"Зуммер","Buzzer"),
            new BuiltIn("caffeine:countdown",R.raw.a_countdown,"Обратный отсчёт","Countdown"),
            new BuiltIn("caffeine:overload",R.raw.a_overload,"Перегрузка","Overload"),
            new BuiltIn("caffeine:jackhammer",R.raw.a_jackhammer,"Отбойный молоток","Jackhammer"),
            new BuiltIn("caffeine:panic",R.raw.a_panic,"Паника","Panic"));
    static List<BuiltIn> builtIns(boolean alarm){return alarm?ALARMS:NOTIFICATIONS;}
    private static BuiltIn find(String tone){
        if(!tone.startsWith("caffeine:"))return null;
        for(BuiltIn item:NOTIFICATIONS)if(item.id().equals(tone))return item;
        for(BuiltIn item:ALARMS)if(item.id().equals(tone))return item;
        return null;
    }
    private static SharedPreferences library(Context c){return c.getSharedPreferences("tones",0);}
    // Keep the provider's original name in storage, including for old imports.
    // Only the last audio suffix is hidden, so e.g. "Mix.v2.WAV" stays "Mix.v2".
    static String displayTitle(String name){
        int dot=name.lastIndexOf('.');
        if(dot<=0)return name;
        String ext=name.substring(dot+1).toLowerCase(Locale.ROOT);
        String type=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        if(type==null||!type.startsWith("audio/"))return name;
        String stem=name.substring(0,dot).trim();
        return stem.isEmpty()?name:stem;
    }
    static String title(Context c,String tone){
        if(tone.isEmpty())return Texts.pick(c,"Caffeine · по умолчанию","Caffeine · default");
        BuiltIn item=find(tone);
        if(item!=null)return item.title(c);
        String name=library(c).getString(tone,Texts.pick(c,"Мелодия недоступна","Sound unavailable"));
        return tone.startsWith(LOCAL)?library(c).getString(ALIAS+tone,displayTitle(name)):name;
    }
    static void remember(Context c,String tone,String name){
        if(!tone.isEmpty())library(c).edit().putString(tone,name).apply();
    }
    static Map<String,String> imported(Context c){
        Map<String,String> result=new LinkedHashMap<>();
        for(var entry:library(c).getAll().entrySet()){
            if(local(entry.getKey()))result.put(entry.getKey(),title(c,entry.getKey()));
        }
        return result;
    }
    static boolean rename(Context c,String tone,String name){
        if(!local(tone)||!library(c).contains(tone)||name.isBlank())return false;
        library(c).edit().putString(ALIAS+tone,name.strip()).apply();
        return true;
    }
    static boolean delete(Context c,String tone){
        if(!local(tone)||!library(c).contains(tone))return false;
        File copy=new File(directory(c),tone.substring(LOCAL.length()));
        if(copy.exists()&&!copy.delete())return false;
        library(c).edit().remove(tone).remove(ALIAS+tone).apply();
        ClockSeries.toneUse(c,tone,true);
        Chats.ToneUse use=Chats.toneUse(c,tone,true);
        if(use.active)Sound.changed();
        return true;
    }
    static Map<String,String> system(Context c,boolean alarm){
        Map<String,String> result=new LinkedHashMap<>();
        RingtoneManager manager=new RingtoneManager(c);
        manager.setType(alarm?RingtoneManager.TYPE_ALARM:RingtoneManager.TYPE_NOTIFICATION);
        try(Cursor rows=manager.getCursor()){
            if(rows!=null)for(int i=0;i<rows.getCount();i++){
                if(!rows.moveToPosition(i))continue;
                String name=rows.getString(RingtoneManager.TITLE_COLUMN_INDEX);
                Uri uri=manager.getRingtoneUri(i);
                if(uri!=null&&name!=null&&"media".equals(uri.getAuthority()))
                    result.put(uri.toString().replace("|","%7C"),name);
            }
        }catch(RuntimeException ignored){} // System sounds may be unavailable in this profile.
        return result;
    }
    private static String displayName(Context c,Uri uri){
        try(Cursor rows=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(rows!=null&&rows.moveToFirst()){
                String label=rows.getString(0);
                if(label!=null&&!label.trim().isEmpty())return label.trim();
            }
        }catch(RuntimeException ignored){}
        return Texts.pick(c,"Моя мелодия","My sound");
    }
    private static File directory(Context c){return new File(c.getFilesDir(),"tones");}
    // Stream only the selected document. The provider's name is for display,
    // never a path. Identical audio picked more than once shares one copy.
    static String importFile(Context c,Uri uri)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException();
        File dir=directory(c);
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        File temp=File.createTempFile("incoming-",null,dir);
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            try(InputStream in=c.getContentResolver().openInputStream(uri);
                OutputStream out=new DigestOutputStream(new FileOutputStream(temp),digest)){
                if(in==null)throw new IOException();
                byte[] buffer=new byte[32768];int n;
                while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            }
            MediaPlayer check=open(c,Uri.fromFile(temp));
            if(check==null)throw new IOException();
            try{
                boolean audio=false;
                for(MediaPlayer.TrackInfo track:check.getTrackInfo())
                    if(track.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO)audio=true;
                if(!audio)throw new IOException();
            }finally{check.release();}
            String id=Base64.encodeToString(digest.digest(),Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
            File target=new File(dir,id);
            if(!target.exists()&&!temp.renameTo(target))throw new IOException();
            remember(c,LOCAL+id,displayName(c,uri));
            return LOCAL+id;
        }catch(NoSuchAlgorithmException e){throw new IOException(e);}
        finally{temp.delete();}
    }
    private static MediaPlayer open(Context c,Uri uri){
        return MediaPlayer.create(c,uri,null,Tick.alarmAudio,AudioManager.AUDIO_SESSION_ID_GENERATE);
    }
    private static MediaPlayer open(Context c,int raw){
        return MediaPlayer.create(c,raw,Tick.alarmAudio,AudioManager.AUDIO_SESSION_ID_GENERATE);
    }
    // Previews report unavailable audio. Live alerts fall back to the built-in
    // sound if the media database changed or a file became unreadable.
    static MediaPlayer player(Context c,boolean alarm,String tone,boolean fallback){
        if(!tone.isEmpty()){
            try{
                BuiltIn item=find(tone);
                MediaPlayer custom=null;
                if(item!=null)custom=open(c,item.raw());
                else if(local(tone)){
                    String id=tone.substring(LOCAL.length());
                    custom=open(c,Uri.fromFile(new File(directory(c),id)));
                }else if(tone.startsWith("content://media/"))custom=open(c,Uri.parse(tone));
                if(custom!=null)return custom;
            }catch(RuntimeException ignored){}
            if(!fallback)return null;
        }
        return open(c,alarm?R.raw.siren:R.raw.bell);
    }
}
