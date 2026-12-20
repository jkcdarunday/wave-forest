package fm.waveforest;

import androidx.media3.common.*;
import androidx.media3.extractor.metadata.icy.IcyInfo;
import androidx.media3.extractor.metadata.id3.TextInformationFrame;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class StreamTitleTest {
    final Station station=new Station("one","FM One","US","City",0,0,"https://example.org/live",false,"");
    private MediaMetadata icy(String title){
        return StreamTitle.read(station,new Metadata(new IcyInfo(new byte[]{1},title,null)));
    }
    @Test public void icyTitles(){
        assertEquals("Song - Remix",icy(" Artist - Song - Remix ").title);
        assertEquals("Artist · FM One",icy("Artist - Song").subtitle);
        assertEquals("One Song",icy("One\nSong").title);
        assertEquals("FM One",icy("One Song").artist);
        assertEquals(RadioService.radio(station).mediaMetadata,icy(" "));
        assertNull(icy(null));
    }
    @Test public void timedId3(){
        var artist=new TextInformationFrame("TPE1",null,Collections.singletonList("Björk"));
        var title=new TextInformationFrame("TIT2",null,Collections.singletonList("Jóga"));
        assertNull(StreamTitle.read(station,new Metadata(artist)));
        var song=StreamTitle.read(station,new Metadata(artist,title));
        assertEquals("Jóga",song.title);
        assertEquals("Björk",song.artist);
    }
}
