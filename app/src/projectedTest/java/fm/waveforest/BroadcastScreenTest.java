package fm.waveforest;

import android.graphics.*;
import android.os.Looper;
import androidx.car.app.AppManager;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.navigation.model.MapWithContentTemplate;
import androidx.car.app.testing.*;
import androidx.lifecycle.Lifecycle;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BroadcastScreenTest {
    private void advance(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);}
    @Test public void projectionHost() throws Exception {
        Forest f=(Forest)RuntimeEnvironment.getApplication();
        f.ready.get(25,TimeUnit.SECONDS);
        RadioService radio=Robolectric.buildService(RadioService.class).create().get();
        try{
        Shadows.shadowOf(f).setComponentNameAndServiceForBindService(new android.content.ComponentName(f,RadioService.class),
            radio.onBind(new android.content.Intent("androidx.media3.session.MediaLibraryService")));
        TestCarContext car=TestCarContext.createCarContext(f);
        BroadcastScreen screen=new BroadcastScreen(car);
        ScreenController controller=new ScreenController(screen);
        controller.moveToState(Lifecycle.State.RESUMED);
        advance(200);
        TestAppManager manager=(TestAppManager)car.getCarService(AppManager.class);
        BroadcastMap map=(BroadcastMap)manager.getSurfaceCallback();
        assertNotNull(map);
        var template=(MapWithContentTemplate)screen.onGetTemplate();
        assertTrue(template.getContentTemplate() instanceof PaneTemplate);
        assertEquals(4,template.getMapController().getMapActionStrip().getActions().size());
        Bitmap frame=Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(frame);
        map.onVisibleAreaChanged(new Rect(440,0,1280,720));
        map.render(canvas);
        assertEquals(860,map.cx,.01);
        float radius=map.radius;
        map.onStableAreaChanged(new Rect(440,0,1280,720));
        map.onVisibleAreaChanged(new Rect(0,0,1280,720));
        map.render(canvas);
        assertEquals(860,map.cx,.01);
        assertEquals(radius,map.radius,.01);
        assertNotEquals(frame.getPixel(10,10),frame.getPixel(860,360));
        try(var stream=new FileOutputStream("build/projection-surface.png")){
            frame.compress(Bitmap.CompressFormat.PNG,100,stream);
        }
        Station initial=screen.selected;
        map.onScroll(240,10);
        assertSame(initial,screen.selected);
        advance(750);
        assertNotSame(initial,screen.selected);
        assertEquals(screen.selected.lon(),map.lon,.001);
        var callback=new androidx.car.app.OnDoneCallback(){};
        template.getMapController().getMapActionStrip().getActions().get(1).getOnClickDelegate().sendClick(callback);
        advance(400);
        assertEquals(1.55,map.zoom,.01);
        template.getMapController().getMapActionStrip().getActions().get(2).getOnClickDelegate().sendClick(callback);
        advance(400);
        assertEquals(1,map.zoom,.01);
        map.onScale(0,0,2);
        map.render(canvas);
        assertEquals(2,map.zoom,.01);
        map.onClick(map.cx+120,map.cy-30);
        advance(500);
        assertEquals(screen.selected.lat(),map.lat,.001);
        template.getMapController().getMapActionStrip().getActions().get(3).getOnClickDelegate().sendClick(callback);
        advance(60);
        var arrows=((MapWithContentTemplate)screen.onGetTemplate()).getActionStrip().getActions();
        assertEquals(4,arrows.size());
        for(int i=0;i<4;i++){
            double lat=map.lat,lon=map.lon;
            arrows.get(i).getOnClickDelegate().sendClick(callback);
            advance(450);
            if(i==0)assertTrue(map.lat>lat);
            if(i==1)assertTrue(Geo.wrap(map.lon-lon)>0);
            if(i==2)assertTrue(map.lat<lat);
            if(i==3)assertTrue(Geo.wrap(map.lon-lon)<0);
        }
        template.getMapController().getMapActionStrip().getActions().get(3).getOnClickDelegate().sendClick(callback);
        advance(60);
        template.getActionStrip().getActions().get(2).getOnClickDelegate().sendClick(callback);
        advance(50);
        assertTrue(f.list("saved").contains(screen.selected));
        screen.explore();
        advance(50);
        assertEquals("geo",car.getStartCarAppIntents().get(0).getData().getScheme());
        var pane=((PaneTemplate)template.getContentTemplate()).getPane();
        pane.getActions().get(0).getOnClickDelegate().sendClick(callback);
        advance(50);
        assertEquals(screen.selected.id(),radio.player.getCurrentMediaItem().mediaId);
        assertTrue(radio.player.getPlayWhenReady());
        map.onClick(map.cx,map.cy);
        advance(50);
        assertFalse(radio.player.getPlayWhenReady());
        var pan=template.getMapController().getPanModeDelegate();
        pan.sendPanModeChanged(true,callback);
        advance(100);
        assertTrue(map.panning);
        map.onStableAreaChanged(new Rect(0,110,1150,720));
        map.render(canvas);
        assertEquals(360,map.cy,.01);
        var panning=(MapWithContentTemplate)screen.onGetTemplate();
        panning.getMapController().getMapActionStrip().getActions().get(3).getOnClickDelegate().sendClick(callback);
        advance(100);
        assertTrue(radio.player.getPlayWhenReady());
        map.onClick(map.cx,map.cy);
        advance(100);
        assertFalse(radio.player.getPlayWhenReady());
        pan.sendPanModeChanged(false,callback);
        advance(100);
        assertFalse(map.panning);
        map.onStableAreaChanged(new Rect(440,0,1280,720));
        var selected=screen.selected;
        map.fit(true);
        map.render(canvas);
        assertTrue(map.radius>=Math.hypot(map.cx,map.cy));
        float fill=map.zoom;
        f.prefs.edit().putInt("autoTheme",1).apply();
        screen.configurationChanged();
        assertFalse(map.dark);
        f.prefs.edit().putInt("autoTheme",2).apply();
        screen.configurationChanged();
        assertTrue(map.dark);
        assertSame(selected,screen.selected);
        assertEquals(fill,map.zoom,.01);
        map.fit(false);
        assertEquals(1,map.zoom,.01);
        float zoom=map.zoom;
        pane.getActions().get(1).getOnClickDelegate().sendClick(callback);
        advance(100);
        var nearby=(androidx.car.app.model.ListTemplate)screen.getScreenManager().getTop().onGetTemplate();
        assertTrue(nearby.getSingleList().getItems().size()>0);
        screen.getScreenManager().popToRoot();
        advance(100);
        assertSame(selected,screen.selected);
        assertEquals(zoom,map.zoom,.01);
        template.getActionStrip().getActions().get(1).getOnClickDelegate().sendClick(callback);
        advance(100);
        var search=screen.getScreenManager().getTop();
        var form=(androidx.car.app.model.SearchTemplate)search.onGetTemplate();
        form.getSearchCallbackDelegate().sendSearchSubmitted("Radio Paradise",callback);
        advance(100);
        var results=((androidx.car.app.model.SearchTemplate)search.onGetTemplate()).getItemList();
        var row=(androidx.car.app.model.Row)results.getItems().get(0);
        assertTrue(row.getTitle().toString().contains("Radio Paradise"));
        row.getOnClickDelegate().sendClick(callback);
        advance(500);
        assertTrue(screen.selected.name().contains("Radio Paradise"));
        assertEquals(screen.selected.lon(),map.lon,.001);
        assertFalse(radio.player.getPlayWhenReady());
        controller.moveToState(Lifecycle.State.DESTROYED);
        assertNull(manager.getSurfaceCallback());
        }finally{radio.onDestroy();}
    }
}
