package ru.signalwatch;

import android.content.*;
import android.os.*;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

import static android.view.Gravity.*;
import static ru.signalwatch.R.drawable.*;
import static ru.signalwatch.ClockDesign.store;

/** Clock tab. Tick only visible controls, with no background UI callbacks. */
abstract class ClockPage extends Editors {
    int clockMode;
    abstract void openClock(int mode);
    private boolean restoringConfig;
    // A swipe can display two different tools. Each owns its controls until
    // the gesture settles so a cancelled swipe never steals the live ticker.
    final class ClockBody extends LinearLayout {
        final int mode;
        int revision;
        long minuteStamp;
        Runnable updateDisplay,updateTimerDetails;
        ClockBar bar;
        ClockBody(int mode){
            super(ClockPage.this);
            this.mode=mode;
            setOrientation(VERTICAL);setGravity(CENTER_HORIZONTAL);
        }
    }
    // One marker for the whole row so it can travel between the tab bounds.
    final class ClockBar extends LinearLayout {
        private final Paint marker=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float position;
        ClockBar(int mode){
            super(ClockPage.this);
            position=mode;
            marker.setColor(gold);
            setGravity(CENTER);
            setPadding(0,0,0,dp(3));
        }
        void position(float value){
            if(position!=value){position=value;invalidate();}
        }
        private float centerX(int index){
            View tab=getChildAt(index);
            return (tab.getLeft()+tab.getRight())*.5f;
        }
        @Override protected void dispatchDraw(Canvas canvas){
            super.dispatchDraw(canvas);
            int start=(int)position,end=Math.min(start+1,getChildCount()-1);
            float x=centerX(start)+(centerX(end)-centerX(start))*(position-start);
            float half=dp(18)*.5f,r=getPaddingBottom()*.5f;
            canvas.drawRoundRect(x-half,getHeight()-2*r,x+half,getHeight(),r,r,marker);
        }
    }
    private ClockBody clockBody;
    private record DialKey(long seed,int mode,int slot,int pixels,boolean small){}
    private final Map<DialKey,ClockDesign> designs=new HashMap<>();
    private final Set<DialKey> visibleDials=new HashSet<>();
    private SharedPreferences cp;
    protected void onCreate(Bundle state){
        super.onCreate(state);cp=store(this);
        restoringConfig=getLastNonConfigurationInstance()!=null;
        if(state!=null)selectedCity=state.getString("city","");
        if(Lab.active(this)&&!cp.contains("recent"))cp.edit().putString("recent","190,7800,300").apply();
    }
    protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("city",selectedCity);
    }
    // Preserve the visit across configuration changes, but not a cold process restart.
    public Object onRetainNonConfigurationInstance(){return Boolean.TRUE;}
    protected void onStart(){
        super.onStart();
        ClockDesign.enter(this,restoringConfig);
        restoringConfig=false;
        int boot=android.provider.Settings.Global.getInt(getContentResolver(),"boot_count",-1);
        if(cp.getInt("bootCount",boot)!=boot&&runningWatch())
            cp.edit().remove("watchSince").apply();
        cp.edit().putInt("bootCount",boot).apply();
    }
    protected void onResume(){super.onResume();ClockEvents.checkTimer(this);handler.removeCallbacks(refreshClock);refreshClock.run();}
    protected void onPause(){handler.removeCallbacks(refreshClock);super.onPause();}
    protected void onStop(){
        if(stack.isEmpty())releaseClock();
        designs.clear();
        super.onStop();
    }
    void releaseClock(){
        handler.removeCallbacks(refreshClock);clockBody=null;
        visibleDials.clear();
    }
    private final Runnable refreshClock=new Runnable(){
        public void run(){
            if(foreground!=ClockPage.this)return;
            if(pageIndex==1&&clockBody!=null&&clockBody.isAttachedToWindow()){
                if(clockBody.revision!=ClockEvents.revision||((clockMode==0||clockMode==3)&&clockBody.minuteStamp!=System.currentTimeMillis()/60000))refreshBody();
                if(clockBody.updateDisplay!=null)clockBody.updateDisplay.run();
                handler.postDelayed(this,clockMode==2&&runningWatch()?32:clockMode==1?200:650);
            }
        }
    };
    void bindClock(ScrollView selected){
        clockBody=(ClockBody)selected.getTag();
        clockMode=clockBody.mode;
        activateClock();
    }
    void activateClock(){
        handler.removeCallbacks(refreshClock);refreshClock.run();
    }
    ClockBody clocks(LinearLayout l,int mode){
        LinearLayout header=put(l,row());
        TextView title=flex(header,serif("Caffeine",width<=360?34:39));
        title.setLetterSpacing(-.048f);title.setTranslationY(-dp(6));title.setTag("settingsTitle");
        add(header,coffee(),78,62);gap(l,7);
        ClockBody body=put(l,new ClockBody(mode));
        refreshBody(body);
        return body;
    }
    void refreshBody(){
        if(clockBody!=null)refreshBody(clockBody);
    }
    private void refreshBody(ClockBody l){
        visibleDials.clear();
        l.removeAllViews();l.updateDisplay=null;l.updateTimerDetails=null;
        l.minuteStamp=System.currentTimeMillis()/60000;l.revision=ClockEvents.revision;
        String[] labels={t("Будильник","Alarm"),t("Таймер","Timer"),t("Секундомер","Stopwatch"),t("Мир","World")};
        int[] images={ic_alarm,ic_timer,ic_stopwatch,ic_world};
        ClockBar bar=put(l,new ClockBar(l.mode));l.bar=bar;
        for(int i=0;i<4;i++){
            int index=i;boolean chosen=l.mode==i;
            LinearLayout b=flex(bar,col());int color=chosen?gold:grey;
            b.setGravity(CENTER);gap(b,4);
            add(b,pic(images[i],22,color),22,22);gap(b,5);
            TextView text=put(b,center(txt(labels[i],width<370?11.5f:13,color,chosen)));
            text.setSingleLine();text.setAutoSizeTextTypeUniformWithConfiguration(9,width<370?12:13,1,2);
            gap(b,10);
            b.setSelected(chosen);tap(b,()->openClock(index));
        }
        rule(l,divider);
        switch(l.mode){
            case 0: alarms(l);break;
            case 1: interval(l,true);break;
            case 2: interval(l,false);break;
            default: world(l);
        }
        // Drop removed rows but keep other tools' artwork for the rest of this visit.
        designs.keySet().removeIf(k->k.mode()==l.mode&&!visibleDials.contains(k));
    }
    TextView digits(String s,float size){
        TextView v=serif(s,size);v.setSingleLine();v.setLetterSpacing(-.03f);v.setFontFeatureSettings("tnum");return v;
    }
    void fit(TextView v,int max){
        v.setAutoSizeTextTypeUniformWithConfiguration(12,max,1,2);
    }
    private int intervalSize(boolean timer){
        return Math.min(timer?233:200,Math.max(132,screenH-500));
    }
    private int worldSize(){
        return Math.min(178,Math.min((int)(width*.45),Math.max(128,screenH-525)));
    }
    private ClockDesign.Dial mainDial(int mode,LinearLayout l,int size){
        // Distinct positions in the visit's shuffled cup set. World rows start at 1.
        int slot=mode==3?0:5+mode;
        return dial(mode,l,slot,size,mode==0?155:size,false);
    }
    private ClockDesign.Dial thumbnail(int mode,LinearLayout l,int slot,int size){
        return dial(mode,l,slot,size,size,true);
    }
    private ClockDesign.Dial dial(int mode,LinearLayout l,int slot,int size,int resolution,boolean small){
        DialKey key=new DialKey(cp.getLong("design",0),mode,slot,dp(resolution),small);
        visibleDials.add(key);
        ClockDesign design=designs.computeIfAbsent(key,k->new ClockDesign(k.seed(),k.slot()));
        return add(l,new ClockDesign.Dial(this,design,small,key.pixels()),size,size);
    }
    void heading(LinearLayout l,String text,String action,Runnable onAdd){
        LinearLayout row=put(l,row());row.setMinimumHeight(dp(onAdd==null?44:60));
        TextView title=flex(row,txt(text.toUpperCase(english?Locale.US:Locale.ROOT),12,gold,true));title.setLetterSpacing(.1f);
        if(onAdd!=null)icon(row,ic_plus,24,40,ink,action,onAdd).setBackground(bg(gold,20));
        rule(l,0xff624834);
    }
    // The default location follows the system time zone.
    static final String[][] cities={
        {"Europe/Moscow","Москва","Moscow"},{"Europe/London","Лондон","London"},
        {"Europe/Paris","Париж","Paris"},{"America/New_York","Нью-Йорк","New York"},
        {"Asia/Tokyo","Токио","Tokyo"},{"America/Los_Angeles","Лос-Анджелес","Los Angeles"},
        {"Asia/Dubai","Дубай","Dubai"},{"Asia/Bangkok","Бангкок","Bangkok"},
        {"Europe/Berlin","Берлин","Berlin"},{"Asia/Yekaterinburg","Екатеринбург","Yekaterinburg"},
        {"Asia/Novosibirsk","Новосибирск","Novosibirsk"},{"Asia/Vladivostok","Владивосток","Vladivostok"},
        {"Asia/Shanghai","Шанхай","Shanghai"},{"Europe/Istanbul","Стамбул","Istanbul"},
        {"Asia/Singapore","Сингапур","Singapore"},{"Asia/Kolkata","Нью-Дели","New Delhi"},
        {"Europe/Minsk","Минск","Minsk"},{"Asia/Almaty","Алматы","Almaty"},
        {"Europe/Kyiv","Киев","Kyiv"},{"Europe/Kiev","Киев","Kyiv"},{"UTC","Местное время","Local time"},
        {"Etc/UTC","Местное время","Local time"}};
    // Old installations store zone IDs. New choices use stable place IDs instead:
    // many distinct places can share one set of clock rules.
    private final Map<String,CityIndex.City> savedPlaces=new HashMap<>();
    private Locale cityLocale(){return Locale.forLanguageTag(english?"en":"ru");}
    private String zoneFor(String id){
        CityIndex.City c=savedPlaces.get(id);
        return c==null?id:c.clockZone();
    }
    String city(String zone){
        CityIndex.City c=savedPlaces.get(zone);
        if(c!=null)return c.name(cityLocale());
        for(String[] names:cities)if(names[0].equals(zone))return t(names[1],names[2]);
        String canonical=android.icu.util.TimeZone.getCanonicalID(zone);
        if(canonical!=null){
            String label=android.icu.text.TimeZoneNames.getInstance(cityLocale()).getExemplarLocationName(canonical);
            if(label!=null)return label;
        }
        return zone.substring(zone.lastIndexOf('/')+1).replace('_',' ');
    }
    String selectedCity="";
    String local(){return ZoneId.systemDefault().getId();}
    private String locationKey(String zone,String name){
        String canonical=android.icu.util.TimeZone.getCanonicalID(zone);
        return (canonical==null?zone:canonical)+"|"+CityIndex.normalize(name);
    }
    ArrayList<String> zones(){
        String defaults="Europe/London,Europe/Paris,America/New_York,Asia/Tokyo";
        if(Arrays.asList(defaults.split(",")).contains(local()))defaults+=",Europe/Moscow";
        ArrayList<String> ids=new ArrayList<>();
        Set<String> known=new HashSet<>(),available=ZoneId.getAvailableZoneIds();
        ids.add(local());known.add(locationKey(local(),city(local())));
        CityIndex db=null;
        try{
            for(String id:cp.getString("cities",defaults).split(",")){
                if(id.startsWith("@")&&!savedPlaces.containsKey(id)){
                    if(db==null)db=new CityIndex(getAssets());
                    CityIndex.City c=db.get(Integer.parseInt(id.substring(1)));
                    if(c==null)continue;
                    savedPlaces.put(id,c);
                }
                String zone=zoneFor(id);
                if(!available.contains(zone))continue;
                if(id.startsWith("@")){
                    if(!ids.contains(id))ids.add(id);
                }else if(known.add(locationKey(zone,city(id))))ids.add(id);
            }
        }catch(java.io.IOException|NumberFormatException error){
            toast(t("Не удалось открыть справочник","Could not open the city list"));
        }finally{if(db!=null)try{db.close();}catch(java.io.IOException ignored){}}
        return ids;
    }
    void saveZones(ArrayList<String> ids){
        ids.remove(local());savedPlaces.keySet().retainAll(ids);
        cp.edit().putString("cities",String.join(",",ids)).apply();refreshBody();
    }
    void addZone(){
        Panel panel=sheet(t("Добавить город","Add city"));
        EditText filter=field(panel.body,"",t("Город или часовой пояс","City or time zone"),false,80);
        LinearLayout results=put(panel.body,col());
        ArrayList<String> ids=zones();
        Set<String> selected=new HashSet<>(ids);
        Set<String> legacy=new HashSet<>();
        for(String id:ids)if(!id.startsWith("@"))legacy.add(locationKey(id,city(id)));
        Locale locale=cityLocale();
        Set<String> available=ZoneId.getAvailableZoneIds();
        class Search implements TextWatcher,Runnable {
            int version,limit=16;
            java.util.concurrent.Future<?> last;
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                limit=16;version++;
                if(last!=null)last.cancel(true);
                handler.removeCallbacks(this);
                // Keep the sheet still while typing, but never accept a stale result.
                for(int i=0;i<results.getChildCount();i++)results.getChildAt(i).setEnabled(false);
                handler.postDelayed(this,90);
            }
            public void run(){
                if(stack.peek()!=panel)return;
                String query=filter.getText().toString().trim();
                int request=++version,count=limit+1;
                last=java.util.concurrent.ForkJoinPool.commonPool().submit(()->{
                    try(CityIndex db=new CityIndex(getAssets())){
                        List<CityIndex.City> found=db.search(query,count);
                        handler.post(()->{
                            if(stack.peek()==panel&&request==version&&!isDestroyed())show(query,found);
                        });
                    }catch(java.io.IOException e){
                        handler.post(()->{
                            if(stack.peek()==panel&&request==version){
                                results.removeAllViews();
                                note(results,t("Не удалось открыть справочник","Could not open the city list"));
                            }
                        });
                    }
                });
            }
            void select(String id){
                if(stack.peek()!=panel||!selected.add(id))return;
                ids.add(id);up();saveZones(ids);
            }
            void markAdded(LinearLayout line){
                gap(line,10);
                add(line,mark(),21,21).setContentDescription(t("Уже добавлен","Already added"));
                line.setEnabled(false);
            }
            void show(String query,List<CityIndex.City> found){
                results.removeAllViews();if(limit==16)panel.area.scrollTo(0,0);
                int shown=0;
                for(CityIndex.City c:found){
                    String zone=c.clockZone(),name=c.name(locale);
                    if(!available.contains(zone))continue;
                    if(shown++==limit){
                        if(!query.isEmpty()||limit<50)btn(results,t("Показать ещё","Show more"),0,()->{limit+=16;run();});
                        break;
                    }
                    if(results.getChildCount()>0)rule(results,thin);
                    LinearLayout line=put(results,row());pad(line,0,11);
                    LinearLayout title=flex(line,col());put(title,h3(name));gap(title,2);put(title,cut(txt(c.area(locale),13,grey,false)));
                    // Only zone-based entries lack a place ID. Keep namesakes with distinct IDs selectable.
                    if(selected.contains(c.key())||legacy.contains(locationKey(zone,name)))markAdded(line);
                    else tap(line,()->{savedPlaces.put(c.key(),c);select(c.key());});
                    gap(line,10);String offset=ZoneId.of(zone).getRules().getOffset(Instant.now()).getId();
                    add(line,txt(offset.equals("Z")?"UTC":offset,14,gold,false),-2,-2);
                }
                // Retain direct IANA lookup, including zones without large towns.
                if(!query.isEmpty()&&(shown==0||query.contains("/"))){
                    String q=query.toLowerCase(Locale.ROOT).replace(' ','_');
                    Set<String> addedZones=new HashSet<>(legacy);
                    for(String id:ids)if(id.startsWith("@"))addedZones.add(locationKey(zoneFor(id),city(id)));
                    Set<String> seen=new HashSet<>();
                    for(CityIndex.City c:found)seen.add(locationKey(c.clockZone(),c.name(locale)));
                    for(String id:new TreeSet<>(available)){
                        if(!id.contains("/")||!id.toLowerCase(Locale.ROOT).contains(q))continue;
                        String label=city(id),key=locationKey(id,label);
                        if(!seen.add(key))continue;
                        if(results.getChildCount()>0)rule(results,thin);
                        LinearLayout line=put(results,row());pad(line,0,14);
                        flex(line,txt(label+"  ·  "+id,14,cream,false));
                        if(addedZones.contains(key))markAdded(line);
                        else tap(line,()->select(id));
                    }
                }
                if(results.getChildCount()==0)note(results,t("Город не найден","No matching cities"));
            }
        }
        Search search=new Search();
        filter.addTextChangedListener(search);search.run();focus(filter);
    }
    String cityTime(ZonedDateTime z){return clock(z.getHour()*60+z.getMinute());}
    private String countryFor(String id,Locale locale){
        CityIndex.City place=savedPlaces.get(id);
        // Default and older clocks store a time zone instead of a catalogue ID.
        String code;
        if(place!=null)code=place.country();
        else try{code=android.icu.util.TimeZone.getRegion(id);}
        catch(IllegalArgumentException unknown){return id;}
        if(code==null||code.isEmpty()||code.equals("001"))return id;
        return new Locale("",code).getDisplayCountry(locale);
    }
    private Map<String,String> cityDetails(List<String> ids){
        Locale locale=cityLocale();
        Map<String,List<String>> byName=new HashMap<>();
        for(String id:ids)byName.computeIfAbsent(city(id),k->new ArrayList<>()).add(id);
        Map<String,String> details=new HashMap<>();
        for(List<String> group:byName.values()){
            if(group.size()<2)continue;
            Map<String,List<String>> byCountry=new HashMap<>();
            for(String id:group)byCountry.computeIfAbsent(countryFor(id,locale),k->new ArrayList<>()).add(id);
            for(var entry:byCountry.entrySet()){
                List<String> places=entry.getValue();
                Map<String,Integer> occurrences=new HashMap<>();
                for(String id:places){
                    CityIndex.City place=savedPlaces.get(id);
                    String area=places.size()>1&&place!=null?place.area(locale):entry.getKey();
                    int n=occurrences.merge(area,1,Integer::sum);
                    details.put(id,n==1?area:area+" ("+n+")");
                }
            }
        }
        return details;
    }
    void world(ClockBody l){
        ArrayList<String> ids=zones();
        Map<String,String> detailsById=cityDetails(ids);
        if(!ids.contains(selectedCity))selectedCity=local();
        int current=ids.indexOf(selectedCity);
        ZonedDateTime now=ZonedDateTime.now(),focus=now.withZoneSameInstant(ZoneId.of(zoneFor(selectedCity)));
        int size=worldSize();
        LinearLayout hero=put(l,row());hero.setMinimumHeight(dp(size+10));
        LinearLayout details=flex(hero,col());
        LinearLayout place=put(details,row());
        if(current==0){add(place,pic(ic_pin,14,gold),14,14);gap(place,5);}
        flex(place,cut(h3(city(selectedCity))));
        if(detailsById.containsKey(selectedCity))small(details,detailsById.get(selectedCity));
        TextView time=put(details,digits(cityTime(focus),57));fit(time,has("is24")?57:39);
        gap(details,4);
        String day=focus.format(DateTimeFormatter.ofPattern(t("EEEE, d MMMM","EEE, MMM d"),english?Locale.US:Locale.forLanguageTag("ru")));
        small(details,Character.toUpperCase(day.charAt(0))+day.substring(1));
        ClockDesign.Dial main=mainDial(l.mode,hero,size);main.time(focus.getHour(),focus.getMinute());
        if(current!=0)tap(hero,()->{selectedCity=local();refreshBody();});
        heading(l,t("Мировое время","World clock"),t("Добавить город","Add city"),this::addZone);
        int count=0;
        for(int i=0;i<ids.size();i++){
            if(i==current)continue;
            String id=ids.get(i);
            ZonedDateTime z=now.withZoneSameInstant(ZoneId.of(zoneFor(id)));
            if(count++>0)rule(l,thin);
            LinearLayout line=put(l,row());line.setMinimumHeight(dp(78));
            ClockDesign.Dial thumb=thumbnail(l.mode,line,i==0?current:i,72);thumb.time(z.getHour(),z.getMinute());
            String name=city(id),area=detailsById.get(id);
            gap(line,7);LinearLayout desc=flex(line,col());put(desc,cut(h3(name)));
            if(area!=null)put(desc,txt(area,12,grey,false));
            int diff=(z.getOffset().getTotalSeconds()-now.getOffset().getTotalSeconds())/60;
            String delta=(diff<0?"−":"+")+Math.abs(diff)/60+(diff%60==0?"":":"+two(Math.abs(diff)%60))+t(" ч"," h");
            String when=z.toLocalDate().equals(now.toLocalDate())?t("Сегодня","Today"):z.toLocalDate().isBefore(now.toLocalDate())?t("Вчера","Yesterday"):t("Завтра","Tomorrow");
            small(desc,id.equals(local())?t("Местное время","Local time"):
                    diff==0?t("То же время","Same time"):when+", "+delta);
            TextView stamp=digits(cityTime(z),has("is24")?29:21);add(line,stamp,-2,-2);
            tap(line,()->{
                String title=area==null?name:name+" · "+area;
                Panel panel=sheet(title);
                option(panel.body,ic_clock,t("Показать крупно","Show large"),cityTime(z),()->{selectedCity=id;up();refreshBody();});
                if(!id.equals(local()))deleteButton(panel.body,t("Удалить город","Remove city"),()->
                    ask(t("Удалить город?","Remove city?"),title,t("Удалить","Remove"),()->{
                        ids.remove(id);saveZones(ids);
                    }));
            });
        }
    }


    String duration(long seconds){
        return (seconds>=3600?seconds/3600+":"+two(seconds/60%60):""+seconds/60)+":"+two(seconds%60);
    }
    long total(){return cp.getLong("total",300000);}
    boolean runningTimer(){return cp.getLong("elapsedDue",0)>0;}
    boolean runningWatch(){return cp.contains("watchSince");}
    long elapsed(){
        return cp.getLong("watchBase",0)+(runningWatch()?Math.max(0,SystemClock.elapsedRealtime()-cp.getLong("watchSince",0)):0);
    }
    String chrono(long ms){
        return (ms>=3600000?ms/3600000+":":"")+two(ms/60000%60)+":"+two(ms/1000%60)+t(",",".")+two(ms/10%100);
    }
    ArrayList<String> recent(){
        String value=cp.getString("recent","");
        return new ArrayList<>(value.isEmpty()?Collections.emptyList():Arrays.asList(value.split(",")));
    }
    void remember(long seconds){
        ArrayList<String> history=recent();String id=Long.toString(seconds);
        history.remove(id);history.add(0,id);
        if(history.size()>5)history.remove(5);
        cp.edit().putString("recent",String.join(",",history)).apply();
    }
    boolean allowed(){
        if(!Tick.am(this).canScheduleExactAlarms()){command("exact");return false;}
        if(!Tick.nm(this).areNotificationsEnabled()){command("notify");return false;}
        return true;
    }
    void timerState(long length,long left,boolean start){
        if(start&&!allowed())return;
        try{
            boolean sameControls=clockBody!=null&&clockBody.updateTimerDetails!=null&&clockBody.revision==ClockEvents.revision&&start==runningTimer();
            ClockEvents.timer(this,length,left,start);
            if(start)remember(length/1000);
            // Keep the controls attached during quick consecutive +1 taps.
            if(sameControls){
                clockBody.revision=ClockEvents.revision;
                clockBody.updateTimerDetails.run();clockBody.updateDisplay.run();
                return;
            }
            refreshBody();activateClock();
        }catch(SecurityException e){command("exact");}
    }
    void chooseDuration(long seconds){
        Runnable set=()->{remember(seconds);timerState(seconds*1000,seconds*1000,false);};
        if(runningTimer()||ClockEvents.left(this)<total())
            ask(t("Заменить таймер?","Replace timer?"),t("Текущий отсчёт сбросится.","The current countdown will reset."),t("Заменить","Replace"),set);
        else set.run();
    }
    void durationPicker(){
        Panel p=sheet(t("Длительность таймера","Timer duration"));
        int v=(int)(total()/1000);
        LinearLayout labels=put(p.body,row());
        String[] units={t("Часы","Hours"),t("Минуты","Minutes"),t("Секунды","Seconds")};
        for(String unit:units)flex(labels,center(txt(unit,13,gold,false)));
        gap(p.body,6);
        LinearLayout line=timeWheels(p.body,ViewGroup.LayoutParams.MATCH_PARENT);
        Wheel[] wheels={new Wheel(100,v/3600),new Wheel(60,v/60%60),new Wheel(60,v%60)};
        for(Wheel wheel:wheels)line.addView(wheel,new LinearLayout.LayoutParams(0,-1,1));
        p.action(t("Отмена","Cancel"),0,this::up);
        p.ok(t("Готово","Done"),()->{
            int seconds=wheels[0].value()*3600+wheels[1].value()*60+wheels[2].value();
            if(seconds==0){toast(t("Минимум одна секунда","Choose at least one second"));return;}
            up();chooseDuration(seconds);
        });
    }
    void watchControl(boolean reset){
        SharedPreferences.Editor edit=cp.edit();
        if(reset)edit.remove("watchBase").remove("watchSince").remove("laps");
        else if(runningWatch())edit.putLong("watchBase",elapsed()).remove("watchSince");
        else edit.putLong("watchSince",SystemClock.elapsedRealtime());
        edit.apply();refreshBody();activateClock();
    }
    void interval(ClockBody l,boolean timer){
        boolean running=timer?runningTimer():runningWatch();
        int size=intervalSize(timer);
        gap(l,18);ClockDesign.Dial face=mainDial(l.mode,l,size);gap(l,4);
        TextView display=put(l,center(digits("",timer?56:50)));
        display.setMinimumHeight(dp(67));fit(display,timer?56:50);
        gap(l,6);TextView subtitle=put(l,center(txt("",14,timer?gold:grey,false)));
        subtitle.setMinimumHeight(dp(28));
        ArrayList<Long> laps=new ArrayList<>();
        if(!timer)for(String part:cp.getString("laps","").split(","))if(!part.isEmpty())laps.add(Long.parseLong(part));
        if(timer){
            tap(display,this::durationPicker);tap(face,this::durationPicker);tap(subtitle,this::durationPicker);
        }
        l.updateDisplay=()->{
            long ms=timer?ClockEvents.left(this):elapsed();
            String value=timer?duration((ms+999)/1000):chrono(ms);
            if(!value.contentEquals(display.getText()))display.setText(value);
            if(!timer)subtitle.setText(t("Круг ","Lap ")+(laps.size()+1)+"  ·  "+chrono(ms-(laps.isEmpty()?0:laps.get(laps.size()-1))));
            face.progress(timer?ms/(float)total():(ms%60000)/60000f);
        };l.updateDisplay.run();
        gap(l,18);
        LinearLayout bar=put(l,row());bar.setGravity(CENTER);
        icon(bar,ic_reset,22,48,gold,t("Сбросить","Reset"),()->{
            if(timer)timerState(total(),total(),false);else watchControl(true);
        }).setBackground(bg(thin,24));
        gap(bar,30);
        icon(bar,running?ic_pause:ic_play,26,62,ink,running?t("Пауза","Pause"):t("Старт","Start"),()->{
            if(timer){
                long left=ClockEvents.left(this);
                if(left>0)timerState(total(),left,!running);
            }else watchControl(false);
        }).setBackground(bg(gold,31));
        gap(bar,30);
        if(timer){
            TextView plus=add(bar,button("+1′",0,()->{
                if(total()<359940000)timerState(total()+60000,ClockEvents.left(this)+60000,running);
            }),48,48);pad(plus,0,0);plus.setBackground(bg(thin,24));
            gap(l,28);rule(l,divider);
            LinearLayout history=put(l,row());history.setGravity(CENTER);history.setMinimumHeight(dp(62));
            l.updateTimerDetails=()->{
                long length=total();
                String caption=running?t("Задано","Duration"):
                        ClockEvents.left(this)<length?t("На паузе · задано","Paused · duration"):t("Задать время","Set duration");
                subtitle.setText(caption+"  ·  "+duration(length/1000));
                history.removeAllViews();
                ArrayList<String> recent=recent();
                if(recent.isEmpty())put(history,center(txt(t("Здесь появятся последние таймеры","Recent timers will appear here"),13,grey,false)));
                for(String id:recent){
                    long seconds=Long.parseLong(id);
                    TextView slot=add(history,center(txt(duration(seconds),15,gold,false)),(width-(width<=360?26:40))/5,48);
                    slot.setSingleLine();slot.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,2);
                    tap(slot,()->chooseDuration(seconds));
                }
            };
            l.updateTimerDetails.run();
        }else{
            ImageView flag=icon(bar,ic_flag,22,48,gold,t("Круг","Lap"),()->{
                long now=elapsed();
                String old=cp.getString("laps","");
                cp.edit().putString("laps",old.isEmpty()?""+now:old+","+now).apply();refreshBody();
            });
            flag.setBackground(bg(thin,24));flag.setEnabled(running);flag.setAlpha(running?1:.45f);
            gap(l,12);
            for(int i=laps.size()-1;i>=0;i--){
                rule(l,thin);LinearLayout lap=put(l,row());lap.setMinimumHeight(dp(50));
                flex(lap,h3(t("Круг ","Lap ")+(i+1)));
                add(lap,txt(chrono(laps.get(i)-(i==0?0:laps.get(i-1))),16,cream,false),-2,-2);
            }
        }
    }


    String repeatLabel(int mask){
        if(mask==0)return t("Один раз","Once");
        if(mask==127)return t("Каждый день","Every day");
        if(mask==31)return t("Пн – Пт","Mon – Fri");
        if(mask==96)return t("Сб, Вс","Sat, Sun");
        ArrayList<String> list=new ArrayList<>();
        for(int i=0;i<7;i++)if((mask&(1<<i))!=0)list.add(days()[i]);
        return String.join(", ",list);
    }
    void puzzleMark(LinearLayout parent,int kind){
        if(kind==0)return;
        LinearLayout mark=put(parent,row());
        add(mark,pic(ic_puzzle,15,gold),15,15);gap(mark,5);
        TextView label=flex(mark,lines(txt(kindLabel(kind),13,gold,true),19));
        label.setContentDescription(t("Головоломка — ","Puzzle — ")+kindLabel(kind));
    }
    void alarms(ClockBody l){
        LinearLayout top=put(l,row());top.setMinimumHeight(dp(72));
        flex(top,serif(t("Будильники","Alarms"),26));
        icon(top,ic_plus,24,40,ink,t("Добавить будильник","Add alarm"),()->editAlarm(null)).setBackground(bg(gold,20));
        JSONArray data=ClockEvents.alarms(this);
        List<JSONObject> list=new ArrayList<>();
        JSONObject first=null;
        for(int i=0;i<data.length();i++){
            JSONObject a=data.optJSONObject(i);list.add(a);
            if(a.optBoolean("enabled")&&(first==null||a.optLong("next")<first.optLong("next")))first=a;
        }
        list.sort(Comparator.comparingInt(a->a.optInt("minute")));
        List<JSONObject> active=ClockSeries.active(this);
        if(active.isEmpty())nextAlarm(l,first);
        else for(JSONObject run:active)activeAlarm(l,run);
        if(list.isEmpty()){
            rule(l,divider);gap(l,16);
            put(l,center(txt(t("Нажмите +, чтобы добавить будильник","Tap + to add an alarm"),15,muted,false)));
        }else heading(l,t("Все будильники","All alarms"),"",null);
        int i=0;
        for(JSONObject a:list){
            if(i++>0)rule(l,thin);
            boolean on=a.optBoolean("enabled");
            LinearLayout row=put(l,row());row.setMinimumHeight(dp(90));
            int minute=a.optInt("minute");
            String label=a.optString("label").trim(),time=clock(minute);
            boolean full=has("is24");
            int size=full?25:19;
            TextView at=add(row,digits(time,size),full?67:79,-2);fit(at,size);
            // Keep the artwork with the alarm when the list is sorted again.
            int slot=alarmSlot(a);
            ClockDesign.Dial thumb=thumbnail(l.mode,row,slot,width<=360?60:70);
            thumb.time(minute/60,minute%60);
            gap(row,6);
            LinearLayout name=flex(row,col());
            if(!label.isEmpty())put(name,cut(h3(label)));
            String days=repeatLabel(a.optInt("days"));
            int interval=a.optInt("repeat");
            TextView schedule=small(name,days+repeatSuffix(interval));
            if(interval>0)schedule.setContentDescription(days+t(", повтор каждые ",", repeat every ")+interval+t(" мин"," min"));
            puzzleMark(name,a.optInt("puzzle"));
            gap(row,6);
            add(row,toggle(on,time,()->{
                if(!on&&!allowed())return;
                ClockEvents.set(a,"enabled",!on);saveAlarm(a,false);
            }),54,48);
            tap(row,()->editAlarm(a));if(!on)row.setAlpha(.57f);
        }
    }
    void nextAlarm(ClockBody l,JSONObject alarm){
        LinearLayout hero=put(l,row());hero.setMinimumHeight(dp(154));
        LinearLayout meta=flex(hero,col());
        boolean next=alarm!=null;
        long first=next?alarm.optLong("next"):0;
        ZonedDateTime z=next?Instant.ofEpochMilli(first).atZone(ZoneId.systemDefault()):ZonedDateTime.now();
        String day=z.toLocalDate().equals(LocalDate.now())?t("Сегодня","Today"):z.toLocalDate().equals(LocalDate.now().plusDays(1))?t("Завтра","Tomorrow"):z.format(DateTimeFormatter.ofPattern("EEEE",english?Locale.US:Locale.forLanguageTag("ru")));
        put(meta,txt(next?day:t("Сейчас","Now"),16,gold,true));
        TextView stamp=put(meta,digits(cityTime(z),48));fit(stamp,has("is24")?48:36);
        long minutes=next?Math.max(1,(first-System.currentTimeMillis()+59999)/60000):0;
        small(meta,next?t("Через ","In ")+(minutes>=60?minutes/60+t(" ч "," h "):"")+minutes%60+t(" мин"," min"):t("Нет активных будильников","No active alarms"));
        if(next)puzzleMark(meta,alarm.optInt("puzzle"));
        ClockDesign.Dial cup=mainDial(l.mode,hero,Math.min(width*2/5,155));cup.time(z.getHour(),z.getMinute());
    }
    void activeAlarm(ClockBody l,JSONObject run){
        LinearLayout hero=put(l,row());hero.setMinimumHeight(dp(148));
        LinearLayout meta=flex(hero,col());
        String title=run.optString("label").trim();
        put(meta,cut(txt(title.isEmpty()?t("Повторы включены","Repeats active"):title,17,gold,true)));
        int minute=run.optInt("minute");
        TextView stamp=put(meta,digits(clock(minute),38));fit(stamp,has("is24")?38:30);
        ZonedDateTime next=Instant.ofEpochMilli(run.optLong("due")).atZone(ZoneId.systemDefault());
        small(meta,t("Следующий сигнал в ","Next ring at ")+cityTime(next));
        puzzleMark(meta,run.optInt("puzzle"));
        gap(meta,9);
        TextView stop=put(meta,button(t("Остановить повторы","Stop repeats"),1,()->{
            ClockSeries.stop(this,ClockSeries.token(run));
            refreshBody();
            toast(t("Повторы остановлены","Repeats stopped"));
        }));
        pad(stop,6,9);stop.setTextSize(2,14);
        int size=Math.min(width/3,126);
        mainDial(l.mode,hero,size).time(minute/60,minute%60);
    }
    int alarmSlot(JSONObject a){return 8+(a.optString("id").hashCode()&0x3fffffff);}
    class AlarmOptions {
        String tone;
        int puzzle;
        boolean repeat;
        final EditText every;
        final LinearLayout details,sound,interval,choices;
        AlarmOptions(LinearLayout body,JSONObject alarm){
            tone=alarm.optString("tone");
            puzzle=alarm.optInt("puzzle");
            int minutes=alarm.optInt("repeat");
            repeat=minutes>0;
            gap(body,16);rule(body,divider);
            sound=put(body,col());soundRow();
            details=put(body,col());
            interval=col();
            LinearLayout row=put(interval,row());
            flex(row,h3(t("Каждые","Every")));
            every=field(add(row,col(),68,-2),""+(repeat?minutes:5),"",true,4);
            gap(row,8);add(row,txt(t("мин","min"),15,cream,false),-2,-2);
            note(interval,t("Остановить всю серию можно только в разделе «Будильники».",
                    "Stop the entire series only in Caffeine’s Alarm tab."));
            gap(interval,14);
            choices=put(body,col());drawRepeat();drawPuzzle();
        }
        void soundRow(){
            sound.removeAllViews();
            option(sound,ic_music,t("Мелодия","Sound"),Tones.title(ClockPage.this,tone),()->
                tonePicker(true,tone,100,id->{tone=id;soundRow();},id->{if(tone.equals(id)){tone="";soundRow();}}));
        }
        void drawRepeat(){
            details.removeAllViews();
            String title=t("Повторять сигнал","Repeat alarm");
            item(details,ic_reset,title,"",toggle(repeat,title,()->{
                repeat=!repeat;
                if(!repeat){hide();every.clearFocus();}
                drawRepeat();
            }),null);
            if(repeat)put(details,interval);
            rule(details,divider);
        }
        void drawPuzzle(){
            choices.removeAllViews();
            String title=t("Головоломка","Puzzle");
            item(choices,ic_puzzle,title,puzzle==0?"":t("После каждого свайпа","After each swipe"),
                toggle(puzzle>0,title,()->{puzzle=puzzle>0?0:n("def");drawPuzzle();}),null);
            if(puzzle>0)tabs(choices,kindLabel(1),kindLabel(2),puzzle-1,i->{puzzle=i+1;drawPuzzle();});
        }
        boolean valid(){
            if(!repeat||num(every)>=1&&num(every)<=1440)return true;
            every.setError(t("От 1 до 1440 минут","Enter 1 to 1440 minutes"));
            focus(every);return false;
        }
        void saveTo(JSONObject alarm){
            ClockEvents.set(alarm,"tone",tone);
            ClockEvents.set(alarm,"puzzle",puzzle);
            ClockEvents.set(alarm,"repeat",repeat?num(every):0);
        }
    }
    void saveAlarm(JSONObject a,boolean remove){
        try{ClockEvents.save(this,ClockEvents.alarms(this),a,remove);close();refreshBody();}
        catch(SecurityException e){command("exact");}
    }
    void editAlarm(JSONObject old){
        boolean fresh=old==null;
        JSONObject a=fresh?new JSONObject():old;
        int[] minutes={a.optInt("minute",450)},mask={a.optInt("days")};
        Panel p=sheet(fresh?t("Новый будильник","New alarm"):t("Будильник","Alarm"));
        TextView when=put(p.body,center(digits(clock(minutes[0]),46)));pad(when,0,12);when.setTextColor(gold);
        tap(when,()->time(2,minutes[0],m->{minutes[0]=m;when.setText(clock(m));}));
        EditText label=field(p.body,a.optString("label"),t("Название","Label"),false,48);
        gap(p.body,14);TextView repeat=small(p.body,repeatLabel(mask[0]));gap(p.body,10);
        weekdays(p.body,mask[0],true,value->{mask[0]=value;repeat.setText(repeatLabel(value));});
        AlarmOptions options=new AlarmOptions(p.body,a);
        if(!fresh)p.action(t("Удалить","Delete"),2,()->{
            String name=a.optString("label").trim();
            String summary=(name.isEmpty()?"":name+"  ·  ")+clock(a.optInt("minute"));
            ask(t("Удалить будильник?","Delete alarm?"),summary,t("Удалить","Delete"),()->saveAlarm(a,true));
        });
        p.ok(save(),()->{
            if(!options.valid()||!allowed())return;
            options.saveTo(a);
            if(fresh)ClockEvents.set(a,"id",UUID.randomUUID().toString());
            ClockEvents.set(a,"minute",minutes[0]);ClockEvents.set(a,"days",mask[0]);
            ClockEvents.set(a,"label",label.getText().toString().trim());ClockEvents.set(a,"enabled",true);
            saveAlarm(a,false);
        });
    }
}
