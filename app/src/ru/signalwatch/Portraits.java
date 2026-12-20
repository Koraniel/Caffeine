package ru.signalwatch;

import android.content.*;
import android.graphics.*;

import org.json.*;
import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import static ru.signalwatch.Tick.*;

final class Portraits {
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final Set<String> queued=new HashSet<>();
    private static volatile long blocked;
    static int cup(Context c,String key){
        SharedPreferences d=Chats.get(c,key);
        if(!d.contains("cup")){
            List<Integer> free=new ArrayList<>();
            for(int i=0;i<10;i++)free.add(i);
            for(String k:Chats.keys(c))free.remove(Integer.valueOf(Chats.get(c,k).getInt("cup",-1)));
            Random r=new Random();
            d.edit().putInt("cup",free.isEmpty()?r.nextInt(10):free.get(r.nextInt(free.size()))).apply();
        }
        return d.getInt("cup",0);
    }
    static boolean enabled(Context c){return p(c).getBoolean("importPhotos",true);}
    static void toggle(Context c,boolean value){
        p(c).edit().putBoolean("importPhotos",value).apply();
        if(!value)for(String k:Chats.keys(c)){
            PhotoStore.remove(c,k);
            Chats.get(c,k).edit().remove("photo").remove("portrait").remove("photoAfter").remove("photoState").apply();
        }
    }
    static long load(Context c,String key){
        Telegram tg=Telegram.live;
        SharedPreferences d=Chats.get(c,key);
        long now=System.currentTimeMillis(),peer=d.getLong("peer",0);
        if(tg==null||tg.token==null||!Telegram.online||peer<=0||!enabled(c)||d.getBoolean("manualCup",false)
           ||queued.contains(key))return Long.MAX_VALUE;
        // Do not inherit a day of negative caching from 1.0.
        long retry=d.contains("portrait")||d.contains("photoState")?d.getLong("photoAfter",0):0;
        long at=Math.max(retry,blocked);
        if(now<at)return at;
        queued.add(key);
        Context app=c.getApplicationContext();
        worker.execute(()->{
            byte[] result=null;
            try{
                if(tg!=Telegram.live||!enabled(app)||blocked>System.currentTimeMillis()||d.getLong("peer",0)!=peer)return;
                result=download(tg,peer);
            }catch(Telegram.Problem ex){
                if(ex.code==429)blocked=System.currentTimeMillis()+1000L*Math.max(60,ex.wait);
            }catch(Exception ignored){}
            finally{
                byte[] jpg=result;
                Telegram.ui.post(()->{
                    queued.remove(key);
                    if(Telegram.live!=tg||!enabled(app)||d.getLong("peer",0)!=peer||d.getBoolean("manualCup",false)){
                        Chats.version++;return;
                    }
                    SharedPreferences.Editor e=d.edit();
                    boolean saved=jpg!=null&&PhotoStore.save(app,key,jpg,e);
                    String state=!saved?"error":jpg.length==0?"empty":"ok";
                    long delay=!saved?900000:jpg.length==0?3600000:86400000;
                    e.putString("photoState",state).putLong("photoAfter",System.currentTimeMillis()+delay).apply();
                    Chats.version++;
                });
            }
        });
        return Long.MAX_VALUE;
    }
    static String state(String key,SharedPreferences d){
        if(queued.contains(key))return "loading";
        if(blocked>System.currentTimeMillis())return "limited";
        return d.getString("photoState","");
    }
    // Only try variants of the current photo, never a previous profile photo.
    static byte[] download(Telegram t,long peer)throws Exception{
        Set<String> tried=new HashSet<>();
        boolean denied=false;
        try{
            JSONArray list=t.request("getUserProfilePhotos",new JSONObject().put("user_id",peer).put("limit",1),true)
                .getJSONObject("result").getJSONArray("photos");
            JSONArray sizes=list.optJSONArray(0);
            if(sizes!=null)for(int i=0;i<sizes.length()&&i<4;i++){
                JSONObject size=sizes.optJSONObject(i);
                if(size==null||size.optLong("file_size")>1048576)continue;
                byte[] result=variant(t,tried,size.optString("file_id"));
                if(result!=null)return result;
            }
        }catch(Telegram.Problem e){
            if(e.code!=400&&e.code!=403)throw e;
            denied=true;
        }
        try{
            JSONObject chat=t.request("getChat",new JSONObject().put("chat_id",peer),true).getJSONObject("result");
            if(chat.getLong("id")!=peer||!"private".equals(chat.optString("type")))throw new IOException();
            JSONObject photo=chat.optJSONObject("photo");
            if(photo!=null)for(String field:new String[]{"small_file_id","big_file_id"}){
                byte[] result=variant(t,tried,photo.optString(field));
                if(result!=null)return result;
            }
        }catch(Telegram.Problem e){
            if(e.code!=400&&e.code!=403)throw e;
            if(denied)throw e;
        }
        if(!tried.isEmpty())throw new IOException();
        return new byte[0];
    }
    static byte[] variant(Telegram t,Set<String> tried,String fid)throws Exception{
        if(fid.isEmpty()||!tried.add(fid))return null;
        try{
            String path=t.request("getFile",new JSONObject().put("file_id",fid),true).getJSONObject("result").optString("file_path");
            if(!path.matches("[a-zA-Z0-9_./-]+")||path.contains(".."))return null;
            if(t!=Telegram.live||!enabled(t.app))throw new InterruptedException();
            return thumbnail(t,path);
        }catch(Telegram.Problem ex){
            if(ex.code!=400&&ex.code!=403&&ex.code!=404)throw ex;
            return null;
        }
    }
    static byte[] thumbnail(Telegram t,String path)throws Exception{
        HttpsURLConnection n=(HttpsURLConnection)new URL("https://api.telegram.org/file/bot"+t.token+"/"+path).openConnection();
        try{
            n.setInstanceFollowRedirects(false);n.setConnectTimeout(10000);n.setReadTimeout(12000);n.setUseCaches(false);
            int code=n.getResponseCode();
            if(code!=200)throw new Telegram.Problem(code,0);
            try(InputStream in=n.getInputStream()){
                byte[] bytes=in.readNBytes(1048577);
                if(bytes.length>1048576)return null;
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                if(opt.outWidth<=0||opt.outHeight<=0||Math.max(opt.outWidth,opt.outHeight)>2048)return null;
                opt.inJustDecodeBounds=false;opt.inSampleSize=1;
                while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>384)opt.inSampleSize*=2;
                Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                if(b==null)return null;
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                Bitmap thumb=Bitmap.createScaledBitmap(b,128,128,true);
                if(thumb!=b)b.recycle();
                try{
                    if(!thumb.compress(Bitmap.CompressFormat.JPEG,82,out))throw new IOException();
                    return out.toByteArray();
                }finally{thumb.recycle();}
            }
        }finally{n.disconnect();}
    }
}
