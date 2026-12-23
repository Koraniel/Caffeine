package ru.signalwatch;

import android.content.*;
import android.content.res.ColorStateList;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;
import static android.view.Gravity.*;
import static ru.signalwatch.R.drawable.*;

abstract class SoundEditor extends Pages {
    private static final int PICK_AUDIO=410;
    private MediaPlayer sample;
    private View playingButton;
    private Runnable resetButton;
    private Consumer<Uri> picked;

    private void stopSample(){
        if(sample!=null){sample.release();sample=null;}
        if(resetButton!=null){resetButton.run();resetButton=null;}
        playingButton=null;
    }
    @Override protected void onPause(){stopSample();super.onPause();}
    @Override void up(){stopSample();super.up();}
    @Override void close(){stopSample();super.close();}

    private void toggleSample(View button,boolean alarm,String tone,int level,Consumer<Boolean> state){
        boolean stopping=button==playingButton;
        stopSample();
        if(stopping||level==0)return;
        try{
            sample=Tones.player(this,alarm,tone,false);
            if(sample==null)throw new IllegalStateException();
            playingButton=button;
            resetButton=()->state.accept(false);
            sample.setOnCompletionListener(player->{if(sample==player)stopSample();});
            sample.setOnErrorListener((player,what,extra)->{
                if(sample==player){stopSample();playError();}
                return true;
            });
            Tick.setLevel(sample,level);
            sample.start();state.accept(true);
        }catch(RuntimeException e){stopSample();playError();}
    }
    private void playError(){toast(t("Не удалось воспроизвести звук","Could not play sound"));}

    private void pickFile(Consumer<Uri> callback){
        stopSample();
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*");
        picked=callback;
        try{startActivityForResult(intent,PICK_AUDIO);}
        catch(ActivityNotFoundException|SecurityException e){
            picked=null;toast(t("Не удалось открыть выбор файла","File picker unavailable"));
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK_AUDIO)return;
        Consumer<Uri> callback=picked;picked=null;
        if(result==RESULT_OK&&data!=null&&data.getData()!=null){
            if(callback!=null)callback.accept(data.getData());
            else toast(t("Откройте выбор мелодии ещё раз","Reopen the sound picker"));
        }
    }
    private void renameTone(String id,String name,Runnable saved){
        stopSample();
        Panel edit=sheet(t("Название мелодии","Sound name"));
        EditText input=field(edit.body,name,t("Название","Name"),false,Math.max(128,name.length()));
        note(edit.body,t("Название изменится только в Caffeine.","Only the name in Caffeine will change."));
        Runnable save=()->{
            if(stack.peek()!=edit)return;
            String value=input.getText().toString().strip();
            if(value.isEmpty()){input.setError(t("Введите название","Enter a name"));return;}
            if(!Tones.rename(this,id,value)){toast(t("Не удалось переименовать мелодию","Could not rename sound"));return;}
            up();saved.run();
        };
        done(input,save);edit.ok(t("Сохранить","Save"),save);
        focus(input);input.selectAll();
    }
    private void deleteTone(String id,String name,Runnable deleted){
        stopSample();
        Panel confirm=sheet(t("Удалить мелодию?","Delete sound?"));
        copy(confirm.body,t("«"+name+"» исчезнет из Caffeine. Исходный файл останется на устройстве.",
                "“"+name+"” will be removed from Caffeine. The original file will be kept."));
        Chats.ToneUse use=Chats.toneUse(this,id,false);
        ArrayList<String> places=new ArrayList<>();
        if(ClockSeries.toneUse(this,id,false)>0)places.add(t("Будильники","Alarms"));
        if(use.defaults)places.add(t("Режим по умолчанию","Default alerts"));
        if(use.chats>0)places.add(t("Чаты","Chats")+" · "+use.chats);
        if(use.pending>0)places.add(t("Ожидающие чаты","Pending chats")+" · "+use.pending);
        if(use.active)places.add(t("Активные напоминания","Active reminders"));
        if(!places.isEmpty()){
            note(confirm.body,t("Встроенный звук Caffeine заменит эту мелодию в следующих настройках.",
                    "The built-in Caffeine sound will take its place in these settings."));
            for(String place:places){gap(confirm.body,6);copy(confirm.body,"•  "+place);}
        }
        confirm.action(t("Отмена","Cancel"),0,this::up);
        confirm.action(t("Удалить","Delete"),2,()->{
            if(stack.peek()!=confirm)return;
            if(!Tones.delete(this,id)){toast(t("Не удалось удалить мелодию","Could not delete sound"));return;}
            up();deleted.run();sync(true);
        });
    }
    private void manageTone(String id,String name,Consumer<Boolean> updated){
        stopSample();
        Panel menu=sheet(t("Моя мелодия","My sound"));
        put(menu.body,h3(name));
        menu.action(t("Переименовать","Rename"),0,()->renameTone(id,name,()->{up();updated.accept(false);}));
        menu.action(t("Удалить","Delete"),2,()->deleteTone(id,name,()->{up();updated.accept(true);}));
    }
    void tonePicker(boolean alarm,String current,int level,Consumer<String> select,Consumer<String> forget){
        stopSample();
        Panel p=sheet(t("Мелодия","Sound"));
        TextView load=p.action(t("Добавить","Add sound"),0,null);
        LinearLayout personal=put(p.body,col());
        class Choices {
            String selected=current;
            String original=current;
            Map<String,String> systemSounds=Collections.emptyMap();
            Runnable uncheck;
            void update(String id,boolean deleted){
                if(deleted)forget.accept(id);
                if(original.equals(id)){
                    if(deleted)original="";
                    select.accept(original);
                }
                if(deleted&&selected.equals(id))selected="";
                redraw();
            }
            void redraw(){
                personal.removeAllViews();
                section(personal,t("Звуки Caffeine","Caffeine sounds"));
                rowFor(personal,"",Tones.title(SoundEditor.this,""));
                for(Tones.BuiltIn item:Tones.builtIns(alarm))
                    rowFor(personal,item.id(),item.title(SoundEditor.this));
                Map<String,String> own=Tones.imported(SoundEditor.this);
                if(!own.isEmpty()){
                    section(personal,t("Мои мелодии","My sounds"));
                    own.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER))
                            .forEach(row->rowFor(personal,row.getKey(),row.getValue()));
                }
            }
            void choose(String tone){
                if(stack.peek()!=p)return;
                if(systemSounds.containsKey(tone))Tones.remember(SoundEditor.this,tone,systemSounds.get(tone));
                up();select.accept(tone);
            }
            void rowFor(LinearLayout parent,String id,String name){
                LinearLayout line=put(parent,row());line.setMinimumHeight(dp(51));
                boolean local=Tones.local(id);
                TextView label=flex(line,cut(txt(name,15,cream,false)));
                label.setContentDescription(name);
                gap(line,6);
                ImageView check=add(line,mark(),20,20);
                check.setVisibility(View.GONE);
                Runnable selectRow=()->{
                    if(uncheck!=null)uncheck.run();
                    selected=id;
                    label.setTextColor(gold);
                    label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    check.setVisibility(View.VISIBLE);line.setSelected(true);
                    uncheck=()->{
                        label.setTextColor(cream);
                        label.setTypeface(android.graphics.Typeface.DEFAULT);
                        check.setVisibility(View.GONE);line.setSelected(false);
                    };
                };
                if(selected.equals(id))selectRow.run();
                if(local){
                    icon(line,ic_edit,19,46,gold,t("Переименовать","Rename")+" · "+name,
                            ()->renameTone(id,name,()->update(id,false)));
                    icon(line,ic_trash,19,46,red,t("Удалить","Delete")+" · "+name,
                            ()->deleteTone(id,name,()->update(id,true)));
                    line.setOnLongClickListener(v->{
                        manageTone(id,name,deleted->update(id,deleted));
                        return true;
                    });
                }
                ImageView play=level>0?icon(line,ic_play,20,46,gold,t("Прослушать","Preview")+" · "+name,null):null;
                // Keep the list open while auditioning. The name and play icon
                // share one playback identity, so either can stop the other.
                Runnable audition=()->{
                    if(!selected.equals(id))selectRow.run();
                    if(play!=null)toggleSample(line,alarm,id,level,on->{
                        play.setImageResource(on?ic_stop:ic_play);
                        play.setContentDescription((on?t("Остановить","Stop"):t("Прослушать","Preview"))+" · "+name);
                    });
                };
                tap(line,audition);
                if(play!=null){
                    tap(play,audition);
                    if(local)play.setOnLongClickListener(v->line.performLongClick());
                }
                rule(parent,thin);
            }
            void importTone(Uri uri){
                load.setEnabled(false);load.setText(t("Импорт…","Importing…"));
                Context app=getApplicationContext();
                new Thread(()->{
                    try{
                        String tone=Tones.importFile(app,uri);
                        handler.post(()->{if(!isDestroyed())choose(tone);});
                    }catch(Exception e){
                        handler.post(()->{
                            if(isDestroyed()||stack.peek()!=p)return;
                            load.setEnabled(true);load.setText(t("Добавить","Add sound"));
                            toast(t("Не удалось открыть файл. Выберите другой аудиофайл.","Cannot open this file. Choose another audio file."));
                        });
                    }
                },"ImportTone").start();
            }
        }
        Choices options=new Choices();
        tap(load,()->pickFile(options::importTone));
        p.ok(t("Готово","Done"),()->options.choose(options.selected));
        options.redraw();
        section(p.body,t("Звуки Android","Android sounds"));
        TextView loading=note(p.body,t("Загрузка…","Loading…"));
        Context app=getApplicationContext();
        new Thread(()->{
            Map<String,String> sounds=Tones.system(app,alarm);
            handler.post(()->{
                if(isDestroyed()||!stack.contains(p))return;
                if(sounds.isEmpty())loading.setText(t("Системные звуки недоступны","No system sounds available"));
                else{
                    p.body.removeView(loading);
                    options.systemSounds=sounds;
                    sounds.forEach((id,name)->options.rowFor(p.body,id,name));
                }
            });
        },"ListTones").start();
    }
    private String soundTitle(boolean alarm){
        return alarm?t("Звук будильника","Alarm sound"):t("Звук уведомления","Notification sound");
    }
    private void volumePanel(boolean alarm,int initial,String initialTone,BiConsumer<Integer,String> accept,Consumer<String> forget){
        Panel panel=sheet(soundTitle(alarm));
        String[] tone={initialTone};
        LinearLayout choice=put(panel.body,col());
        TextView value=put(panel.body,center(serif(initial+"%",36)));
        value.setTextColor(gold);value.setLetterSpacing(0);
        SeekBar slider=new SeekBar(this){
            // A diagonal drag on the slider must not dismiss the sheet.
            public boolean dispatchTouchEvent(MotionEvent e){
                getParent().requestDisallowInterceptTouchEvent(e.getActionMasked()!=MotionEvent.ACTION_UP&&e.getActionMasked()!=MotionEvent.ACTION_CANCEL);
                return super.dispatchTouchEvent(e);
            }
        };
        slider.setContentDescription(alarm?t("Громкость будильника","Alarm volume"):t("Громкость уведомления","Notification volume"));
        slider.setMax(100);slider.setProgress(initial);slider.setSplitTrack(false);
        slider.setProgressTintList(ColorStateList.valueOf(gold));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(line));
        slider.setThumbTintList(ColorStateList.valueOf(gold));
        add(panel.body,slider,-1,52);
        TextView hint=center(small(panel.body,t("100% — громкость будильника на телефоне.\n0% — без звука.","100% matches your phone’s alarm volume.\n0% is silent.")));
        pad(hint,12,0);
        LinearLayout selector=put(choice,row());selector.setMinimumHeight(dp(60));
        add(selector,pic(ic_music,22,gold),22,22);gap(selector,12);
        LinearLayout labels=flex(selector,col());put(labels,h3(t("Мелодия","Sound")));gap(labels,3);
        TextView name=put(labels,cut(txt(Tones.title(this,tone[0]),14,muted,false)));
        gap(selector,8);add(selector,pic(ic_right,18,gold),18,18);
        tap(selector,()->tonePicker(alarm,tone[0],slider.getProgress(),id->{
            tone[0]=id;name.setText(Tones.title(this,id));
        },forget));
        gap(choice,5);rule(choice,divider);gap(choice,16);
        String listen=t("Прослушать","Preview"),stop=t("Остановить","Stop");
        TextView preview=panel.action(listen,0,null);
        tap(preview,()->toggleSample(preview,alarm,tone[0],slider.getProgress(),playing->{
            preview.setText(playing?stop:listen);
            preview.setTextColor(playing?red:gold);
        }));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int level,boolean user){
                value.setText(level+"%");
                preview.setEnabled(level>0);preview.setAlpha(level>0?1f:.4f);
                if(level==0)stopSample();
                else if(sample!=null)Tick.setLevel(sample,level);
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        preview.setEnabled(initial>0);preview.setAlpha(initial>0?1f:.4f);
        panel.ok(t("Готово","Done"),()->{up();accept.accept(slider.getProgress(),tone[0]);});
    }
    LinearLayout soundControls(boolean alarm,boolean enabled,String label,int percent,String tone,Runnable flip,
                               BiConsumer<Integer,String> accept,Consumer<String> forget){
        LinearLayout controls=row();
        LinearLayout volume=add(controls,col(),48,44);
        volume.setGravity(CENTER);
        volume.setVisibility(enabled?View.VISIBLE:View.GONE);
        volume.setContentDescription(soundTitle(alarm));volume.setStateDescription(percent+"%");
        add(volume,pic(percent==0?ic_muted:ic_volume,21,gold),21,21);
        gap(volume,4);
        FrameLayout meter=add(volume,new FrameLayout(this),28,3);
        meter.setBackground(bg(0xff785d49,2));
        View fill=new View(this);fill.setBackground(bg(gold,2));
        meter.addView(fill,Math.round(dp(28)*percent/100f),-1);
        tap(volume,()->volumePanel(alarm,percent,tone,accept,forget));
        add(controls,toggle(enabled,label,flip),54,44);
        return controls;
    }
}
