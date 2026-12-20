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
            Chats.get(c,k).edit().remove("photo").remove("portrait").remove("photoAfter").apply();
        }
    }
    static void load(Context c,String key){
        Telegram tg=Telegram.live;
        SharedPreferences d=Chats.get(c,key);
        long now=System.currentTimeMillis(),peer=d.getLong("peer",0);
        if(tg==null||tg.token==null||!Telegram.online||peer<=0||!enabled(c)||d.getBoolean("manualCup",false)
           ||now<d.getLong("photoAfter",0)||blocked>now||!queued.add(key))return;
        Context app=c.getApplicationContext();
        worker.execute(()->{
            byte[] result=null;long delay=900000;
            try{
                if(tg!=Telegram.live||!enabled(app)||blocked>System.currentTimeMillis()||d.getLong("peer",0)!=peer)return;
                result=download(tg,peer);
                delay=86400000;
            }catch(Telegram.Problem ex){
                if(ex.code==429)blocked=System.currentTimeMillis()+1000L*Math.max(60,ex.wait);
            }catch(Exception ignored){}
            finally{
                byte[] jpg=result;long after=System.currentTimeMillis()+delay;
                Telegram.ui.post(()->{
                    queued.remove(key);
                    if(Telegram.live!=tg||!enabled(app)||d.getLong("peer",0)!=peer)return;
                    SharedPreferences.Editor e=d.edit().putLong("photoAfter",after);
                    if(jpg!=null&&!PhotoStore.save(app,key,jpg,e))e.putLong("photoAfter",System.currentTimeMillis()+900000);
                    e.apply();Chats.version++;
                });
            }
        });
    }
    static byte[] download(Telegram t,long peer)throws Exception{
        JSONArray list=t.request("getUserProfilePhotos",new JSONObject().put("user_id",peer).put("limit",1),true)
            .getJSONObject("result").getJSONArray("photos");
        if(list.length()==0)return new byte[0];
        String fid=list.getJSONArray(0).getJSONObject(0).getString("file_id");
        String path=t.request("getFile",new JSONObject().put("file_id",fid),true).getJSONObject("result").getString("file_path");
        if(!path.matches("[a-zA-Z0-9_./-]+")||path.contains("..")||t!=Telegram.live||!enabled(t.app))return new byte[0];
        HttpsURLConnection n=(HttpsURLConnection)new URL("https://api.telegram.org/file/bot"+t.token+"/"+path).openConnection();
        try{
            n.setInstanceFollowRedirects(false);n.setConnectTimeout(10000);n.setReadTimeout(12000);n.setUseCaches(false);
            if(n.getResponseCode()!=200)throw new IOException();
            try(InputStream in=n.getInputStream()){
                byte[] bytes=in.readNBytes(1048577);
                if(bytes.length>1048576)return new byte[0];
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                if(opt.outWidth<=0||opt.outHeight<=0||Math.max(opt.outWidth,opt.outHeight)>2048)return new byte[0];
                opt.inJustDecodeBounds=false;opt.inSampleSize=1;
                while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>384)opt.inSampleSize*=2;
                Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);
                if(b==null)return new byte[0];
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
