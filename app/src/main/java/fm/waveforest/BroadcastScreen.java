package fm.waveforest;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import androidx.car.app.*;
import androidx.car.app.model.*;
import androidx.car.app.navigation.model.MapController;
import androidx.car.app.navigation.model.MapWithContentTemplate;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.*;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;

final class BroadcastScreen extends Screen implements DefaultLifecycleObserver {
    final Forest forest;
    private ListenableFuture<MediaController> pending;
    private MediaController player;
    private boolean failed,started,closed,directions;
    BroadcastMap map;
    Station selected;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(prefs,key)->{
        if(!started || map==null)return;
        if("mapStyle".equals(key))map.style(prefs.getInt(key,0));
        if("saved".equals(key)||"autoTheme".equals(key))invalidate();
    };

    BroadcastScreen(CarContext car){
        super(car);
        forest=(Forest)car.getApplicationContext();
        getLifecycle().addObserver(this);
    }
    @Override public void onCreate(LifecycleOwner owner){
        CarContext car=getCarContext();
        forest.ready.whenCompleteAsync((v,error)->{
            if(closed)return;
            failed=error!=null;
            if(!failed){
                selected=forest.stations.getOrDefault(forest.prefs.getString("autoSelection",""),forest.home());
                map=new BroadcastMap(forest,selected,night(),station->{
                    selected=station;
                    if(started)invalidate();
                },this::play);
                if(started)attach();
            }
            invalidate();
        },androidx.core.content.ContextCompat.getMainExecutor(car));
        connect();
    }
    private void connect(){
        if(pending!=null||closed)return;
        CarContext car=getCarContext();
        pending=new MediaController.Builder(car,new SessionToken(car,new ComponentName(car,RadioService.class)))
            .setListener(new MediaController.Listener(){
                @Override public void onExtrasChanged(MediaController source,Bundle extras){
                    if(started && source==player)invalidate();
                }
                @Override public void onDisconnected(MediaController source){
                    if(source==player){
                        player=null;
                        pending=null;
                        if(started)invalidate();
                    }
                }
            }).buildAsync();
        var connection=pending;
        connection.addListener(()->{
            if(closed || pending!=connection)return;
            try{
                player=connection.get();
                player.addListener(new Player.Listener(){
                    @Override public void onEvents(Player p,Player.Events events){
                        if(started)invalidate();
                    }
                });
            }catch(Exception e){pending=null;message("Player unavailable");}
            if(started)invalidate();
        },androidx.core.content.ContextCompat.getMainExecutor(car));
    }
    private boolean night(){
        return switch(forest.prefs.getInt("autoTheme",0)){
            case 1 -> false;
            case 2 -> true;
            default -> getCarContext().isDarkMode();
        };
    }
    void configurationChanged(){
        if(map!=null && started){map.dark=night();map.draw();invalidate();}
    }
    private void attach(){
        map.dark=night();
        map.activate();
        getCarContext().getCarService(AppManager.class).setSurfaceCallback(map);
    }
    @Override public void onStart(LifecycleOwner owner){
        started=true;
        forest.prefs.registerOnSharedPreferenceChangeListener(changes);
        if(map!=null){attach();invalidate();}
    }
    @Override public void onStop(LifecycleOwner owner){
        started=false;
        forest.prefs.unregisterOnSharedPreferenceChangeListener(changes);
        if(map!=null){
            getCarContext().getCarService(AppManager.class).setSurfaceCallback(null);
            map.close();
        }
    }
    @Override public void onDestroy(LifecycleOwner owner){
        closed=true;
        if(map!=null)map.close();
        if(pending!=null)MediaController.releaseFuture(pending);
    }
    void message(String text){CarToast.makeText(getCarContext(),text,CarToast.LENGTH_SHORT).show();}
    Station current(){
        return player==null||player.getCurrentMediaItem()==null?null:forest.stations.get(player.getCurrentMediaItem().mediaId);
    }
    private String recovery(){
        return player==null?"":player.getSessionExtras().getString(StreamRecovery.STATUS,"");
    }
    private boolean active(){
        return player!=null && player.getPlayWhenReady() && !StreamRecovery.FAILED.equals(recovery())
                && (player.getPlaybackState()!=Player.STATE_IDLE || !recovery().isEmpty());
    }
    String status(){
        if(player==null)return pending==null?"Player unavailable":"Connecting";
        if(current()==null)return "";
        if(!recovery().isEmpty())return recovery();
        if(player.isPlaying())return "Live";
        if(player.getPlayWhenReady() && player.getPlaybackState()==Player.STATE_BUFFERING)return "Buffering";
        return "Paused";
    }
    void play(){
        map.settleNow();
        if(player==null){connect();message("Player connecting");return;}
        if(current()==selected && active()){player.pause();return;}
        player.setMediaItem(RadioService.radio(selected));
        player.prepare();player.play();
    }
    void choose(Station s){
        map.focus(s);
        getScreenManager().popToRoot();
    }
    private Action icon(int resource,String label,OnClickListener click){
        return new Action.Builder().setIcon(new CarIcon.Builder(IconCompat.createWithResource(getCarContext(),resource)).build())
                .setTitle(label).setOnClickListener(click).build();
    }
    Action mapAction(int resource,OnClickListener click){
        return new Action.Builder().setIcon(new CarIcon.Builder(IconCompat.createWithResource(getCarContext(),resource)).build())
                .setOnClickListener(click).build();
    }
    void explore(){
        // Directory coordinates represent an area, not a street address or transmitter.
        Uri place=Uri.parse("geo:0,0?q="+Uri.encode(selected.place()));
        try{getCarContext().startCarApp(new Intent(CarContext.ACTION_NAVIGATE,place));}
        catch(RuntimeException e){message("No maps app available");}
    }
    private void toggleDirections(){directions=!directions;invalidate();}
    private ActionStrip actions(){
        ActionStrip.Builder strip=new ActionStrip.Builder();
        if(directions){
            int[] arrows={R.drawable.north,R.drawable.east,R.drawable.south,R.drawable.west};
            for(int i=0;i<4;i++){
                int index=i;
                strip.addAction(mapAction(arrows[i],()->map.move(index)));
            }
        }else{
            boolean saved=forest.list("saved").contains(selected);
            strip.addAction(new Action.Builder().setTitle("Browse").setOnClickListener(()->BroadcastLibrary.open(this)).build());
            strip.addAction(icon(R.drawable.search_places,"Search",()->BroadcastLibrary.search(this)));
            strip.addAction(icon(saved?R.drawable.star_filled:R.drawable.star_outline,saved?"Unsave":"Save",()->{
                forest.remember("saved",selected,true);
                message(forest.list("saved").contains(selected)?"Station saved":"Removed from saved");
            }));
        }
        return strip.build();
    }
    @Override public Template onGetTemplate(){
        if(map==null)return new MessageTemplate.Builder(failed?"Station directory unavailable":"Loading stations…")
                .setLoading(!failed).setHeaderAction(Action.APP_ICON).build();
        if(night()!=map.dark){map.dark=night();map.draw();}
        Station playing=current();
        boolean tuned=playing==selected;
        String song=StreamTitle.line(player,selected);
        String playback=tuned?status():"";
        if(!song.isEmpty())playback+=" · "+song;
        if(!playback.equals(map.playback)){
            map.playback=playback;
            if(map.panning)map.draw();
        }
        Action contextual=map.panning
            ?mapAction(tuned && active()?R.drawable.pause_station:R.drawable.play_station,this::play)
            :mapAction(directions?R.drawable.close_move:R.drawable.move_map,this::toggleDirections);
        // Rotary hosts can preserve the focused slot when entering Pan mode.
        // Put Play in Pan's slot, between zoom out and zoom in.
        ActionStrip tools=new ActionStrip.Builder()
            .addAction(mapAction(R.drawable.zoom_minus,()->map.step(1/1.55f)))
            .addAction(map.panning?contextual:Action.PAN)
            .addAction(mapAction(R.drawable.zoom_plus,()->map.step(1.55f)))
            .addAction(map.panning?Action.PAN:contextual).build();
        MapController controls=new MapController.Builder().setMapActionStrip(tools)
                .setPanModeListener(pan->{
                    if(map.panning==pan)return;
                    map.panning=pan;
                    if(!pan)map.settleNow();
                    map.draw();
                    invalidate();
                }).build();
        String detail=tuned && !status().isEmpty()?status()+" · "+selected.name():selected.name();
        Row.Builder stationRow=new Row.Builder().setTitle("Station").addText(detail);
        if(!song.isEmpty())stationRow.addText(song);
        String caption=playing!=null && !tuned && active()?status()+" · "+playing.name():"Wave Forest";
        String action=tuned && active()?"Pause":tuned && StreamRecovery.FAILED.equals(recovery())?"Retry":"Play";
        Pane pane=new Pane.Builder()
            .addRow(new Row.Builder().setTitle("Broadcast area").addText(selected.place()).build())
            .addRow(stationRow.build())
            .addAction(new Action.Builder().setTitle(action).setOnClickListener(this::play).build())
            .addAction(new Action.Builder().setTitle(directions?"Done":"Nearby").setOnClickListener(()->{
                if(directions)toggleDirections();else BroadcastLibrary.nearby(this);
            }).build()).build();
        PaneTemplate panel=new PaneTemplate.Builder(pane).setTitle(caption).setHeaderAction(Action.APP_ICON).build();
        return new MapWithContentTemplate.Builder().setContentTemplate(panel).setMapController(controls)
            .setActionStrip(actions()).build();
    }
}
