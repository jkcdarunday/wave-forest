package fm.waveforest;

import android.net.*;
import android.os.*;
import androidx.media3.common.*;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.session.MediaSession;
import java.util.Objects;

/** Reopen a live stream at its current broadcast position after an interruption. */
final class StreamRecovery implements Player.Listener {
    static final String STATUS="fm.waveforest.streamStatus";
    static final String OFFLINE="Waiting for signal";
    static final String RETRY="Reconnecting";
    static final String FAILED="Stream unavailable";
    private final Player player;
    private final Handler main;
    private final ConnectivityManager networks;
    private final MediaSession session;
    private String station, status="";
    private boolean closed,online=true,scheduled;
    private int attempts;
    private static final int MAX_RETRIES=8;
    private final Runnable retry=this::reopen;
    private final Runnable stable=()->attempts=0;
    private final ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
        @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps){
            if(network.equals(networks.getActiveNetwork()))networkChanged(usable(caps));
        }
        @Override public void onLost(Network network){networkChanged(connected());}
    };

    private final Forest forest;
    StreamRecovery(Forest forest,MediaSession session,Handler main,ConnectivityManager networks){
        this.forest=forest;
        this.session=session;
        this.player=session.getPlayer();
        this.main=main;
        this.networks=networks;
        player.addListener(this);
        networks.registerDefaultNetworkCallback(callback,main);
        online=connected();
    }
    private static boolean usable(NetworkCapabilities caps){
        return caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }
    private boolean connected(){return usable(networks.getNetworkCapabilities(networks.getActiveNetwork()));}
    private String id(){
        MediaItem item=player.getCurrentMediaItem();
        return item==null?null:item.mediaId;
    }
    private boolean wanted(){
        return !closed && player.getPlayWhenReady() && station!=null && station.equals(id());
    }
    private void networkChanged(boolean available){
        if(closed || online==available)return;
        online=available;
        if(!wanted())return;
        if(!available){
            cancelTimer();
            publish(player.isPlaying()?"Playing from buffer":OFFLINE);
        }else{
            attempts=0;
            // Let a healthy buffered connection keep playing across a handoff.
            if(player.getPlaybackState()==Player.STATE_READY)publish("");
            else schedule(350);
        }
    }
    private void publish(String value){
        if(status.equals(value))return;
        status=value;
        Bundle extras=new Bundle(session.getSessionExtras());
        extras.putString(STATUS,value);
        session.setSessionExtras(extras);
    }
    private void cancelTimer(){
        main.removeCallbacks(retry);
        scheduled=false;
    }
    private void schedule(long ms){
        cancelTimer();
        scheduled=true;
        main.postDelayed(retry,ms);
        publish(RETRY);
    }
    private void reopen(){
        scheduled=false;
        if(!wanted() || !online || player.getPlaybackState()==Player.STATE_READY)return;
        if(attempts>=MAX_RETRIES){
            publish(FAILED);
            player.stop();
            return;
        }
        attempts++;
        MediaItem item=player.getCurrentMediaItem();
        // Progressive radio URLs may reject seeks or byte offsets after reconnecting.
        Station source=forest.stations.get(item.mediaId);
        player.setMediaItem(source==null?item:RadioService.radio(source));
        player.prepare();
    }
    static long delay(int failures){return Math.min(30000L,1000L<<Math.min(5,failures));}
    @androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
    static boolean transientError(PlaybackException error){
        if(error==null)return true;
        if(error.getCause() instanceof HttpDataSource.InvalidResponseCodeException http){
            int code=http.responseCode;
            return code==408 || code==429 || code>=500;
        }
        return switch(error.errorCode){
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                 PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                 PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                 PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                 PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                 PlaybackException.ERROR_CODE_TIMEOUT -> true;
            default -> false;
        };
    }
    @Override public void onEvents(Player p,Player.Events events){
        if(closed)return;
        if(!Objects.equals(station,id())){
            station=id();
            reset();
        }
        if(!wanted()){
            reset();
            return;
        }
        if(!p.isPlaying())main.removeCallbacks(stable);
        int state=p.getPlaybackState();
        if(state==Player.STATE_READY){
            cancelTimer();
            if(p.isPlaying() && events.contains(Player.EVENT_IS_PLAYING_CHANGED))main.postDelayed(stable,15000);
            publish(online?"":"Playing from buffer");
        }else if(state==Player.STATE_IDLE && p.getPlayerError()==null){
            if(!FAILED.equals(status))reset();
        }else if(!online){
            cancelTimer();
            publish(OFFLINE);
        }else if(state==Player.STATE_BUFFERING){
            // A socket can hang on the old mobile network without returning an error.
            if(!scheduled){
                if(FAILED.equals(status))attempts=0;
                main.postDelayed(retry,25000);
                scheduled=true;
                publish(attempts==0?"":RETRY);
            }
        }else if(state==Player.STATE_ENDED || p.getPlayerError()!=null){
            if(attempts>=MAX_RETRIES || !transientError(p.getPlayerError())){
                cancelTimer();
                publish(FAILED);
            }else if(events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)
                    || events.contains(Player.EVENT_PLAYER_ERROR) || !scheduled){
                schedule(delay(attempts));
            }
        }
    }
    void reset(){
        cancelTimer();
        main.removeCallbacks(stable);
        attempts=0;
        publish("");
    }
    void close(){
        closed=true;
        networks.unregisterNetworkCallback(callback);
        player.removeListener(this);
        cancelTimer();
        main.removeCallbacks(stable);
    }
}
