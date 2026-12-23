package ru.signalwatch;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.system.ErrnoException;
import android.system.Os;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.zip.Inflater;
import java.util.zip.DataFormatException;

/** Seekable offline catalogue. Only the directory and matching blocks enter memory. */
final class CityIndex implements Closeable {
    private final AssetFileDescriptor file;
    private final DataInputStream in;
    private final String[] languages;
    private final int[] popular, lastId, rows, keys;
    private final String[] lastKey;
    private int cached=-1, length;
    private final Inflater inflater=new Inflater();
    private final byte[] block=new byte[65536];
    private final byte[] packed=new byte[65536];

    record City(int id, String zone, String country, String[] names, String[] languages) {
        // Android with tzdb older than 2025b lacks Chile's Aysén zone.
        // Its current UTC-03 rules coincide with Magallanes (IANA 2025b).
        String clockZone(){
            return zone.equals("America/Coyhaique")&&!java.time.ZoneId.getAvailableZoneIds().contains(zone)
                    ?"America/Punta_Arenas":zone;
        }
        String key(){return "@"+id;}
        String name(Locale locale){return localized(locale,0);}
        String region(Locale locale){return localized(locale,languages.length);}
        private String localized(Locale locale,int base){
            int i=0;
            for(int j=0;j<languages.length;j++)
                if(languages[j].equals(locale.getLanguage())){i=j;break;}
            if(base+i<names.length&&!names[base+i].isEmpty())return names[base+i];
            return base<names.length?names[base]:"";
        }
        String area(Locale locale){
            String region=region(locale);
            String nation=new Locale("",country).getDisplayCountry(locale);
            return region.isEmpty()||region.equals(name(locale))||region.equals(nation)?nation:region+", "+nation;
        }
    }
    CityIndex(AssetManager assets)throws IOException {
        file=assets.openFd("cities/world.cdb");
        try{
            in=new DataInputStream(new BufferedInputStream(file.createInputStream()));
            if(in.readInt()!=0x43414631)throw new IOException("Unexpected cities format");
            languages=utf(in).split(",");
            popular=new int[in.readUnsignedShort()];
            for(int i=0;i<popular.length;i++)popular[i]=in.readInt();
            lastId=new int[in.readInt()];rows=new int[lastId.length+1];
            for(int i=0;i<lastId.length;i++){lastId[i]=in.readInt();rows[i+1]=rows[i]+in.readInt();}
            lastKey=new String[in.readInt()];keys=new int[lastKey.length+1];
            for(int i=0;i<lastKey.length;i++){lastKey[i]=utf(in);keys[i+1]=keys[i]+in.readInt();}
            int start=Math.toIntExact(file.getLength())-keys[lastKey.length]-rows[lastId.length];
            for(int i=0;i<rows.length;i++)rows[i]+=start;
            for(int i=0;i<keys.length;i++)keys[i]+=rows[lastId.length];
        }catch(IOException|RuntimeException e){inflater.end();file.close();throw e;}
    }
    public void close()throws IOException{inflater.end();in.close();}
    private static String utf(DataInputStream in)throws IOException{
        byte[] b=new byte[in.readUnsignedShort()];in.readFully(b);
        return new String(b,StandardCharsets.UTF_8);
    }
    private void inflate(int[] offsets,int i)throws IOException{
        cached=-1;
        int size=offsets[i+1]-offsets[i];
        if(size<=0||size>packed.length)throw new IOException("Invalid city block");
        try{
            int n=0;
            while(n<size){
                int read=Os.pread(file.getFileDescriptor(),packed,n,size-n,file.getStartOffset()+offsets[i]+n);
                if(read<=0)throw new EOFException();
                n+=read;
            }
        }catch(ErrnoException e){throw new IOException(e);}
        inflater.reset();
        inflater.setInput(packed,0,size);
        try{
            length=inflater.inflate(block);
            if(!inflater.finished())throw new IOException("Truncated city block");
        }catch(DataFormatException error){throw new IOException(error);}
    }
    City get(int id)throws IOException{
        int i=Arrays.binarySearch(lastId,id);if(i<0)i=-i-1;
        if(i>=lastId.length)return null;
        if(cached!=i){inflate(rows,i);cached=i;}
        var in=new DataInputStream(new ByteArrayInputStream(block,0,length));
        while(in.available()>0){
            int row=in.readInt();
            if(row>id)break;
            if(row==id){
                String[] fields=utf(in).split("\t");
                return new City(id,fields[0],fields[1],Arrays.copyOfRange(fields,2,fields.length),languages);
            }
            in.skipBytes(in.readUnsignedShort());
        }
        return null;
    }
    static String normalize(String text){
        String s=Normalizer.normalize(text.toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
        StringBuilder out=new StringBuilder();
        s.codePoints().filter(Character::isLetterOrDigit).forEach(out::appendCodePoint);
        return out.toString();
    }
    private static int three(byte[] b,int p){return (b[p]&255)<<16|(b[p+1]&255)<<8|(b[p+2]&255);}
    // The key blocks are ordered by folded UTF-8 spelling. Rank exact matches first,
    // then by population. Multiple spellings point to one stable GeoNames id.
    List<City> search(String text,int limit)throws IOException{
        String query=normalize(text);
        ArrayList<City> result=new ArrayList<>();
        if(query.isEmpty()){
            for(int id:popular){if(result.size()==limit)break;result.add(get(id));}
            return result;
        }
        byte[] prefix=query.getBytes(StandardCharsets.UTF_8);
        TreeMap<Integer,Integer> matches=new TreeMap<>();
        int low=0,high=lastKey.length;
        while(low<high){
            int mid=(low+high)>>>1;
            if(lastKey[mid].compareTo(query)<0)low=mid+1;else high=mid;
        }
        outer:for(int i=low;i<lastKey.length;i++){
            if(Thread.currentThread().isInterrupted())return List.of();
            inflate(keys,i);byte[] b=block;
            for(int p=0;p<length;){
                int len=(b[p]&255)*256+(b[p+1]&255);p+=2;
                int comp=Arrays.compareUnsigned(b,p,p+Math.min(len,prefix.length),prefix,0,prefix.length);
                p+=len;
                if(comp>0)break outer;
                if(comp==0){
                    int rank=three(b,p+3),score=rank+(len==prefix.length?0:0x1000000);
                    if((matches.size()<limit||score<matches.lastKey())&&!matches.containsKey(rank)){
                        matches.put(score,three(b,p));
                        if(matches.size()>limit)matches.pollLastEntry();
                    }
                }
                p+=6;
            }
        }
        for(int id:matches.values()){
            if(Thread.currentThread().isInterrupted())break;
            City c=get(id);if(c!=null)result.add(c);
        }
        return result;
    }
}
