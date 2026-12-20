package fm.waveforest;

import androidx.media3.common.*;
import androidx.media3.extractor.metadata.icy.IcyInfo;
import androidx.media3.extractor.metadata.id3.TextInformationFrame;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class StreamTitle {
    private StreamTitle(){}
    private static String clean(String value){
        if(value==null)return "";
        return value.replaceAll("[\\p{Cntrl}\\s]+"," ").trim();
    }
    // Ignore unrelated metadata (particularly HLS timestamps). Empty titles clear the song.
    static MediaMetadata read(Station station,Metadata data){
        String title=null,artist="";
        for(int i=0;i<data.length();i++){
            var entry=data.get(i);
            if(entry instanceof IcyInfo icy && icy.title!=null){
                title=clean(icy.title);
                artist="";
                for(String separator:new String[]{" - "," – "," — "}){
                    int split=title.indexOf(separator);
                    if(split>0){
                        artist=title.substring(0,split).trim();
                        title=title.substring(split+separator.length()).trim();
                        break;
                    }
                }
            }else if(entry instanceof TextInformationFrame frame && !frame.values.isEmpty()){
                switch(frame.id){
                    case "TIT2","TT2" -> title=clean(frame.values.get(0));
                    case "TPE1","TP1" -> artist=clean(frame.values.get(0));
                }
            }
        }
        if(title==null)return null;
        MediaMetadata base=RadioService.radio(station).mediaMetadata;
        if(title.isEmpty() || title.equalsIgnoreCase(station.name()) || title.equals("-")
                || title.length()>256 || artist.length()>256)return base;
        if(artist.equalsIgnoreCase(station.name()))artist="";
        String subtitle=artist.isEmpty()?station.name():artist+" · "+station.name();
        return base.buildUpon().setTitle(title).setDisplayTitle(title)
            .setArtist(artist.isEmpty()?station.name():artist)
            .setAlbumTitle(station.name()).setSubtitle(subtitle).build();
    }
    static String line(Player player,Station station){
        MediaItem item=player==null?null:player.getCurrentMediaItem();
        if(item==null || station==null || !item.mediaId.equals(station.id()))return "";
        MediaMetadata m=item.mediaMetadata;
        if(m.displayTitle==null)return "";
        return m.artist==null || station.name().contentEquals(m.artist)
            ?m.displayTitle.toString():m.displayTitle+" · "+m.artist;
    }
}
