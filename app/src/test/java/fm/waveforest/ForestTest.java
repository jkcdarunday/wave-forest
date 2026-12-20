package fm.waveforest;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import java.util.*;
import java.util.concurrent.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class ForestTest {
    @Test public void gardenPage() throws Exception {
        var place=new org.json.JSONObject("{title:'City',country:'Country',geo:[121,14.6]}");
        var page=new org.json.JSONObject("{content:[{items:[{page:{title:'Station',url:'/listen/station/abc123'}}]}]}");
        Station s=Station.parse(Garden.channels(place,page).get(0));
        assertEquals(14.6,s.lat(),.001);
        assertEquals(121,s.lon(),.001);
        assertEquals("Radio Garden",s.source());
        assertTrue(s.url().endsWith("listen/abc123/channel.mp3"));
    }
    @Test public void gardenCollectsAllLocalGroups() throws Exception {
        var city=new org.json.JSONObject("{id:'M',title:'City',country:'Country',geo:[121,14.6]}");
        var channels=new org.json.JSONObject("{content:[{itemsType:'channel',items:["+
            "{page:{title:'One',url:'/listen/one/abc',place:{id:'M'}}},{page:{title:'See all',url:'/visit/city/M'}}]},"+
            "{items:[{page:{title:'One',url:'/listen/one/abc'}},{page:{title:'Two',url:'/listen/two/xyz'}},"+
            "{page:{title:'Nearby',url:'/listen/other/def',place:{id:'N'}}}]}]}");
        var found=Garden.channels(city,channels);
        assertEquals(2,found.size());
        assertEquals("rg-xyz",Station.parse(found.get(1)).id());
    }
    @Test public void acrossDateLine(){
        Geo g=new Geo(0,179);
        Station east=new Station("e","East","FJ","",0,-179,"",false,"");
        assertEquals(east,g.directions(Collections.singletonMap(east,new Geo.Point(0,-179)))[1]);
        assertEquals(-179,Geo.wrap(181),.001);
    }
    @Test public void closeDotsStayVisibleDuringDrag() throws Exception {
        Forest f=(Forest)RuntimeEnvironment.getApplication();
        f.ready.get(20,TimeUnit.SECONDS);
        Globe globe=new Globe(f);
        android.graphics.Rect bounds=new android.graphics.Rect(-120, -120,120,120);
        f.points.clear();
        f.points.put(f.home(),new Geo.Point(0,0));
        f.points.put(f.stations.get("paradise"),new Geo.Point(0,.2));
        for(int i=-20;i<=20;i++)
            assertEquals(4,globe.projectDots(new Geo(0,i*.2),100,bounds,3));
    }
    private int countStations(RadioService service,String id){
        var list=service.children(id);
        assertTrue(list.size()<=60);
        int count=0;
        for(var item:list)count+=item.mediaId.startsWith("batch/")?countStations(service,item.mediaId):1;
        return count;
    }
    @Test public void car() throws Exception {
        Forest f=(Forest)RuntimeEnvironment.getApplication();
        f.ready.get(20,TimeUnit.SECONDS);
        assertTrue(f.stations.size()>40000);
        assertTrue(f.points.size()>16000);
        Station madrid=f.stations.get("rg-Zsrfj-4H");
        assertTrue(f.nearby(new Geo(madrid.lat(),madrid.lon()),1).size()>5);
        assertTrue(f.atlas.land.length>120);
        RadioService service=new RadioService();
        service.forest=f;
        assertEquals(4,service.children("root").size());
        int count=0;
        for(var range:service.children("countries"))
            for(var country:service.children(range.mediaId)){
                count+=countStations(service,country.mediaId);
            }
        assertEquals(f.stations.size(),count);
        assertEquals(6,service.children("globe").size());
        assertEquals(f.home().id(),service.children(service.children("globe").get(0).mediaId).get(0).mediaId);
        assertEquals(6,service.children(service.children("globe").get(1).mediaId).size());
        assertTrue(f.search(f.home().name()).contains(f.home()));
        f.remember("saved",f.home(),true);
        assertEquals(1,service.children("saved").size());
        f.remember("saved",f.home(),true);
        assertTrue(service.children("saved").isEmpty());
    }
}
