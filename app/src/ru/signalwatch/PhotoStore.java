package ru.signalwatch;

import android.content.*;
import android.util.*;
import java.io.*;

// JPEG data stays in private files. The UI model carries only a versioned filename.
final class PhotoStore {
    static File file(Context c,String key){
        return new File(c.getFilesDir(),"portrait-"+key+".jpg");
    }
    static void remove(Context c,String key){
        new AtomicFile(file(c,key)).delete();
    }
    static boolean save(Context c,String key,byte[] jpeg,SharedPreferences.Editor e){
        if(jpeg.length==0){
            remove(c,key);e.remove("portrait").remove("photo");return true;
        }
        AtomicFile f=new AtomicFile(file(c,key));
        FileOutputStream out=null;
        try{
            out=f.startWrite();out.write(jpeg);f.finishWrite(out);
            e.remove("photo").putString("portrait",key+".jpg?v="+System.currentTimeMillis());
            return true;
        }catch(IOException error){f.failWrite(out);return false;}
    }
    static String image(Context c,String key,SharedPreferences d){
        if(d.contains("photo")){
            String legacy=d.getString("photo","");
            SharedPreferences.Editor e=d.edit();
            try{
                if(save(c,key,Base64.decode(legacy,Base64.DEFAULT),e))e.apply();
                else return "data:image/jpeg;base64,"+legacy;
            }catch(IllegalArgumentException invalid){e.remove("photo").remove("photoAfter").apply();}
        }
        String path=d.getString("portrait","");
        if(!path.isEmpty()&&!file(c,key).isFile()){
            d.edit().remove("portrait").remove("photoAfter").remove("photoState").apply();
            return "";
        }
        return path.isEmpty()?"":"https://caffeine.invalid/portrait/"+path;
    }
}
