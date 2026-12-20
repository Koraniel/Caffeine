package ru.signalwatch;

import android.util.JsonReader;
import android.util.JsonToken;
import org.json.*;
import java.io.*;

// Telegram may include the full message, media metadata and nested replies.
// Only routing, names and timestamps are used. Do not materialize message bodies.
final class Updates {
    static JSONArray read(InputStream source)throws Exception{
        InputStream bounded=new FilterInputStream(source){
            int left=4*1024*1024;
            public int read(byte[] b,int offset,int len)throws IOException{
                if(left<=0)throw new IOException("Oversized update batch");
                int n=super.read(b,offset,Math.min(len,left));
                if(n>0)left-=n;
                return n;
            }
            public int read()throws IOException{
                if(left--<=0)throw new IOException("Oversized update batch");
                return super.read();
            }
        };
        try(JsonReader reader=new JsonReader(new InputStreamReader(bounded,"UTF-8"))){
            boolean ok=false;
            int code=0,wait=0;
            JSONArray result=null;
            reader.beginObject();
            while(reader.hasNext()){
                switch(reader.nextName()){
                    case "ok" -> ok=reader.nextBoolean();
                    case "error_code" -> code=reader.nextInt();
                    case "parameters" -> {
                        reader.beginObject();
                        while(reader.hasNext()){
                            if(reader.nextName().equals("retry_after"))wait=reader.nextInt();
                            else reader.skipValue();
                        }
                        reader.endObject();
                    }
                    case "result" -> {
                        reader.beginArray();
                        result=new JSONArray();
                        while(reader.hasNext())result.put(fields(reader,0));
                        reader.endArray();
                    }
                    default -> reader.skipValue();
                }
            }
            reader.endObject();
            if(reader.peek()!=JsonToken.END_DOCUMENT)throw new IOException("Trailing data");
            if(!ok)throw new Telegram.Problem(code,wait);
            if(result==null)throw new IOException("Missing update array");
            return result;
        }
    }
    private static JSONObject fields(JsonReader reader,int depth)throws Exception{
        JSONObject item=new JSONObject();
        reader.beginObject();
        while(reader.hasNext()){
            String key=reader.nextName();
            if(reader.peek()==JsonToken.NULL){reader.skipValue();continue;}
            switch(key){
                case "business_message","business_connection","chat","from","user" -> {
                    if(depth<2)item.put(key,fields(reader,depth+1));else reader.skipValue();
                }
                case "id","business_connection_id","type","username","first_name","last_name" -> item.put(key,reader.nextString());
                case "update_id","message_id","date" -> item.put(key,reader.nextLong());
                case "is_enabled","is_from_offline" -> item.put(key,reader.nextBoolean());
                case "sender_business_bot" -> {reader.skipValue();item.put(key,true);}
                default -> reader.skipValue();
            }
        }
        reader.endObject();
        return item;
    }
}
