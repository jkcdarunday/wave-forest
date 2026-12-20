package fm.waveforest;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.*;
import androidx.media3.session.MediaSession.ControllerInfo;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.*;
import java.util.*;
import java.util.function.Supplier;

public class RadioService extends MediaLibraryService implements MediaLibraryService.MediaLibrarySession.Callback {
    Forest forest;
    MediaLibrarySession session;
    ExoPlayer player;
    StreamRecovery recovery;
    final Handler main=new Handler(Looper.getMainLooper());
    final SharedPreferencesListener changes=new SharedPreferencesListener();
    class SharedPreferencesListener implements android.content.SharedPreferences.OnSharedPreferenceChangeListener {
        public void onSharedPreferenceChanged(android.content.SharedPreferences p,String key){
            if(session==null || !forest.ready.isDone())return;
            if(key.equals("saved") || key.equals("recent") || key.equals("center")){
                String id=key.equals("center")?"globe":key;
                session.notifyChildrenChanged(id,children(id).size(),null);
            }
        }
    }
    @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
    public void onCreate(){
        super.onCreate();
        forest=(Forest)getApplication();
        var buffer=new androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMsForStreaming(30000,60000,3000,5000)
            .setPrioritizeTimeOverSizeThresholdsForStreaming(true).build();
        player=new ExoPlayer.Builder(this).setLoadControl(buffer).setAudioAttributes(AudioAttributes.DEFAULT,true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build();
        player.addListener(new Player.Listener(){
            @Override public void onMetadata(Metadata data){updateTitle(data);}
            public void onIsPlayingChanged(boolean playing){
                if(!playing || player.getCurrentMediaItem()==null)return;
                Station s=forest.stations.get(player.getCurrentMediaItem().mediaId);
                if(s!=null){
                    forest.remember("recent",s,false);
                    forest.prefs.edit().putString("center",s.id()).apply();
                }
            }
        });
        session=new MediaLibrarySession.Builder(this,player,this)
            .setSessionActivity(PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE))
            .build();
        recovery=new StreamRecovery(forest,session,main,getSystemService(android.net.ConnectivityManager.class));
        forest.prefs.registerOnSharedPreferenceChangeListener(changes);
    }
    @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
    void updateTitle(Metadata data){
        MediaItem item=player.getCurrentMediaItem();
        if(item==null)return;
        Station station=forest.stations.get(item.mediaId);
        if(station==null)return;
        MediaMetadata next=StreamTitle.read(station,data);
        if(next==null || next.equals(item.mediaMetadata))return;
        // Keep the URI and media ID unchanged so playback continues across song changes.
        player.replaceMediaItem(player.getCurrentMediaItemIndex(),item.buildUpon().setMediaMetadata(next).build());
    }
    @Override public int onPlayerCommandRequest(MediaSession s,ControllerInfo c,int command){
        if(command==Player.COMMAND_STOP){
            player.pause();
            recovery.reset();
        }
        return SessionResult.RESULT_SUCCESS;
    }
    public MediaLibrarySession onGetSession(ControllerInfo c){return session;}
    public void onDestroy(){
        forest.prefs.unregisterOnSharedPreferenceChangeListener(changes);
        recovery.close();
        session.release();
        player.release();
        super.onDestroy();
    }
    <T> ListenableFuture<T> loaded(Supplier<T> action){
        SettableFuture<T> result=SettableFuture.create();
        forest.ready.whenCompleteAsync((v,error)->{
            if(error!=null){result.setException(error);return;}
            try{result.set(action.get());}catch(Exception e){result.setException(e);}
        },main::post);
        return result;
    }
    static MediaItem folder(String id,String name,String subtitle,Station art){
        Bundle extra=new Bundle();
        if(id.equals("globe")||id.startsWith("move/")){
            extra.putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT",2);
        }
        return new MediaItem.Builder().setMediaId(id).setMediaMetadata(new MediaMetadata.Builder()
            .setTitle(name).setSubtitle(subtitle).setArtist(subtitle).setExtras(extra)
            .setArtworkUri(art==null?Art.tab(id):Art.uri(art))
            .setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS).build()).build();
    }
    static MediaItem radio(Station s){
        MediaItem.Builder b=new MediaItem.Builder().setMediaId(s.id()).setUri(s.url())
            .setMediaMetadata(new MediaMetadata.Builder().setTitle(s.name()).setArtist(s.place())
            .setSubtitle(s.place()).setArtworkUri(Art.uri(s)).setIsPlayable(true).setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION).build());
        if(s.hls())b.setMimeType(MimeTypes.APPLICATION_M3U8);
        return b.build();
    }
    private List<Station> neighbors(Station s){
        List<Station> local=forest.nearby(new Geo(s.lat(),s.lon()),24);
        local.removeIf(n->n.url().equals(s.url()));
        return local;
    }
    private void addPage(List<MediaItem> items,List<Station> all,int start,int end,String parent){
        if(end-start<=60){
            for(int i=start;i<end;i++)items.add(radio(all.get(i)));
            return;
        }
        int step=end-start>3600?3600:60;
        for(int i=start;i<end;i+=step){
            int stop=Math.min(end,i+step);
            Station first=all.get(i);
            items.add(folder("batch/"+i+"/"+stop+"/"+parent,"Stations "+(i+1)+"–"+stop,first.name(),first));
        }
    }
    List<MediaItem> children(String id){
        List<MediaItem> items=new ArrayList<>();
        Station home=forest.home();
        if(id.equals("root")){
            items.add(folder("globe","Globe",home.place(),null));
            items.add(folder("countries","Countries","Around the world",null));
            items.add(folder("saved","Saved","Phone favorites",null));
            items.add(folder("recent","Recent","Listening history",null));
        }else if(id.equals("globe")||id.startsWith("move/")){
            Station at=id.equals("globe")?home:forest.stations.get(id.substring(5));
            if(at==null)return items;
            items.add(folder("near/"+at.id(),"Tune here",at.place(),at));
            Station[] next=new Geo(at.lat(),at.lon()).directions(forest.points,5);
            String[] labels={"↑ North","→ East","↓ South","← West"};
            for(int i=0;i<4;i++){
                Station s=next[i];
                if(s!=null)items.add(folder("move/"+s.id(),labels[i]+" · "+s.country(),s.name(),s));
            }
            items.add(folder("garden/"+at.id(),"Radio Garden","Online lookup · "+at.place(),at));
        }else if(id.startsWith("near/")){
            Station s=forest.stations.get(id.substring(5));
            if(s!=null){
                items.add(radio(s));
                List<Station> local=neighbors(s);
                addPage(items,local,0,local.size(),"nearby/"+s.id());
            }
        }else if(id.equals("countries")){
            for(String range:new String[]{"A–C","D–G","H–L","M–P","Q–S","T–Z"}){
                items.add(folder("range/"+range,range,"Countries",null));
            }
        }else if(id.startsWith("range/") && id.length()==9){
            forest.countries.forEach((country,stations)->{
                char letter=java.text.Normalizer.normalize(country,java.text.Normalizer.Form.NFD).charAt(0);
                if(letter>=id.charAt(6)&&letter<=id.charAt(8))
                    items.add(folder("country/"+country,country,stations.size()+" stations",stations.get(0)));
            });
        }else if(id.startsWith("country/")){
            List<Station> all=forest.countries.getOrDefault(id.substring(8),Collections.emptyList());
            addPage(items,all,0,all.size(),id);
        }else if(id.startsWith("batch/")){
            String[] parts=id.split("/",5);
            if(parts.length==5){
                Station anchor=forest.stations.get(parts[4]);
                List<Station> all;
                if(parts[3].equals("nearby") && anchor!=null){
                    all=neighbors(anchor);
                }else all=forest.countries.getOrDefault(parts[4],Collections.emptyList());
                try{
                    int start=Integer.parseInt(parts[1]), end=Integer.parseInt(parts[2]);
                    if(start>=0 && start<end && end<=all.size())addPage(items,all,start,end,parts[3]+"/"+parts[4]);
                }catch(NumberFormatException ignored){}
            }
        }else if(id.equals("saved")||id.equals("recent")){
            for(Station s:forest.list(id))items.add(radio(s));
        }
        return items;
    }
    public ListenableFuture<LibraryResult<MediaItem>> onGetLibraryRoot(MediaLibrarySession s,ControllerInfo c,LibraryParams p){
        return Futures.immediateFuture(LibraryResult.ofItem(folder("root","Wave Forest","",null),p));
    }
    @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
    public ListenableFuture<LibraryResult<MediaItem>> onGetItem(MediaLibrarySession s,ControllerInfo c,String id){
        return loaded(()->forest.stations.containsKey(id)?LibraryResult.ofItem(radio(forest.stations.get(id)),null):
            LibraryResult.ofError(SessionError.ERROR_BAD_VALUE));
    }
    LibraryResult<ImmutableList<MediaItem>> page(List<MediaItem> items,int page,int size,LibraryParams p){
        int start=(int)Math.min(items.size(),(long)page*size);
        return LibraryResult.ofItemList(items.subList(start,(int)Math.min(items.size(),(long)start+size)),p);
    }
    public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetChildren(MediaLibrarySession s,ControllerInfo c,String id,int index,int size,LibraryParams p){
        if(id.startsWith("garden/")){
            SettableFuture<LibraryResult<ImmutableList<MediaItem>>> result=SettableFuture.create();
            forest.ready.thenComposeAsync(v->{
                Station at=forest.stations.get(id.substring(7));
                return forest.lookup(new Geo(at.lat(),at.lon()));
            },main::post).whenCompleteAsync((hits,error)->{
                List<MediaItem> items=new ArrayList<>();
                if(error==null){
                    for(Station hit:hits)items.add(radio(hit));
                }else{
                    Station at=forest.stations.get(id.substring(7));
                    if(at!=null)items.add(folder("near/"+at.id(),"Radio Garden unavailable","Browse nearby stations",at));
                }
                result.set(page(items,index,size,p));
            },main::post);
            return result;
        }
        return loaded(()->page(children(id),index,size,p));
    }
    public ListenableFuture<LibraryResult<Void>> onSearch(MediaLibrarySession s,ControllerInfo c,String q,LibraryParams p){
        return loaded(()->{
            s.notifySearchResultChanged(c,q,forest.search(q).size(),p);
            return LibraryResult.ofVoid();
        });
    }
    public ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> onGetSearchResult(MediaLibrarySession s,ControllerInfo c,String q,int index,int size,LibraryParams p){
        return loaded(()->{
            List<MediaItem> items=new ArrayList<>();
            for(Station station:forest.search(q))items.add(radio(station));
            return page(items,index,size,p);
        });
    }
    public ListenableFuture<List<MediaItem>> onAddMediaItems(MediaSession s,ControllerInfo c,List<MediaItem> requests){
        return loaded(()->{
            List<MediaItem> result=new ArrayList<>();
            for(MediaItem request:requests){
                Station station=forest.stations.get(request.mediaId);
                String q=request.requestMetadata.searchQuery;
                if(station==null && q!=null){
                    List<Station> hits=forest.search(q);
                    if(!hits.isEmpty())station=hits.get(0);
                }
                if(station!=null)result.add(radio(station));
            }
            return result;
        });
    }
}
