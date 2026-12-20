package fm.waveforest;
import android.graphics.*;
import android.view.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PhoneTest {
    @Test public void terrainVisibleAtOverviewAndDoubleScale() throws Exception {
        Forest f=(Forest)RuntimeEnvironment.getApplication();
        f.ready.get(20,TimeUnit.SECONDS);
        Globe globe=new Globe(f);
        Bitmap frame=Bitmap.createBitmap(600,600,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(frame);
        canvas.translate(300,300);
        for(boolean dark:new boolean[]{true,false})for(int scale:new int[]{1,2}){
            frame.eraseColor(Color.TRANSPARENT);
            globe.draw(canvas,new Geo(12.86,120.94),290*scale,dark,true,scale);
            // The hidden hemisphere used to paint a solid #002a34 over the map.
            int obscured=0;
            for(int y=160;y<440;y+=4)for(int x=160;x<440;x+=4)
                if(frame.getPixel(x,y)==0xff002a34)obscured++;
            assertTrue("Hidden hemisphere obscures terrain",obscured<50);
        }
    }
    @Test public void satelliteTilePlacement(){
        var tile=new Satellite.Tile(2,3,1);
        assertTrue(tile.url().endsWith("/tile/2/1/3"));
        assertEquals(90,tile.lon(0),.001);
        assertEquals(0,tile.lat(1),.001);
        Satellite layer=new Satellite(new View(RuntimeEnvironment.getApplication()));
        Bitmap source=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.MAGENTA);
        layer.images.put(tile,source);
        Bitmap frame=Bitmap.createBitmap(240,240,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(frame);
        c.translate(120,120);
        Rect bounds=new Rect(-120,-120,120,120);
        layer.draw(c,new Geo(22,118),100,bounds);
        assertEquals(Color.MAGENTA,frame.getPixel(120,120));
        frame.eraseColor(Color.TRANSPARENT);
        layer.draw(c,new Geo(-22,-62),100,bounds);
        assertEquals(Color.TRANSPARENT,frame.getPixel(120,120));
        layer.stop();
        assertEquals(0,layer.images.size());
    }
    private RadioService service;
    @After public void releaseService(){ if(service!=null)service.onDestroy(); }
    @Test @Config(sdk=35,qualifiers="w1024dp-h428dp-land-mdpi")
    public void parkedGlobe() throws Exception {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
        Forest f=(Forest)RuntimeEnvironment.getApplication();
        f.ready.get(20,TimeUnit.SECONDS);
        Shadows.shadowOf(f.getPackageManager()).setSystemFeature(
                android.content.pm.PackageManager.FEATURE_AUTOMOTIVE,true);
        service=Robolectric.buildService(RadioService.class).create().get();
        Shadows.shadowOf(f).setComponentNameAndServiceForBindService(new android.content.ComponentName(f,RadioService.class),service.onBind(new android.content.Intent("androidx.media3.session.MediaLibraryService")));
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(64,TimeUnit.MILLISECONDS);
            assertTrue(a.earth.overview);
            assertTrue(a.earth.radius()>150);
            assertEquals(MainActivity.TERRAIN,a.earth.style);
            a.driverSide=MainActivity.LEFT;
            a.positionControls();
            assertEquals(0,a.columns.indexOfChild(a.controlPanel));
            assertTrue(a.earth.cx>a.earth.getWidth()/2f);
            float initialRadius=a.earth.radius();
            Station initialStation=a.selected;
            a.driverSide=MainActivity.RIGHT;
            a.positionControls();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(64,TimeUnit.MILLISECONDS);
            assertEquals(1,a.columns.indexOfChild(a.controlPanel));
            assertTrue(a.earth.cx<a.earth.getWidth()/2f);
            assertEquals(initialRadius,a.earth.radius(),.01);
            assertSame(initialStation,a.selected);
            f.prefs.edit().putInt("controlsSide",MainActivity.LEFT).apply();
            a.positionControls();
            assertEquals(0,a.columns.indexOfChild(a.controlPanel));
            f.prefs.edit().remove("controlsSide").apply();
            a.positionControls();
            for(int key:new int[]{19,20,21,22}){
                a.earth.center(f.home());
                assertTrue(a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key)));
                for(int frame=0;frame<12;frame++)Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(16,TimeUnit.MILLISECONDS);
                assertNull(a.earth.slide);
                if(key==19)assertTrue(a.earth.lat>f.home().lat());
                if(key==20)assertTrue(a.earth.lat<f.home().lat());
                if(key==21)assertTrue(a.earth.lon<f.home().lon());
                if(key==22)assertTrue(a.earth.lon>f.home().lon());
                a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,key));
                for(int frame=0;frame<20;frame++)Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(16,TimeUnit.MILLISECONDS);
                if(a.earth.slide!=null)a.earth.slide.end();
                assertNull(a.player.getCurrentMediaItem());
                assertEquals(a.selected.lat(),a.earth.lat,0);
            }
            float radius=a.earth.radius();
            a.earth.rotateZoom(1);
            assertNotNull(a.earth.zoomMotion);
            a.earth.zoomMotion.setCurrentPlayTime(65);
            assertTrue(a.earth.radius()>radius && a.earth.radius()<radius*1.16);
            a.earth.zoomMotion.end();
            assertEquals(radius*1.16,a.earth.radius(),.01);
            a.earth.rotateZoom(-1);
            a.earth.zoomMotion.end();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(64,TimeUnit.MILLISECONDS);
            assertTrue(a.earth.overview);
            a.earth.changeZoom(2);
            assertFalse(a.earth.overview);
            a.earth.changeZoom(.5f);
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(64,TimeUnit.MILLISECONDS);
            assertTrue(a.earth.overview);
        }
    }
    @Test public void phone() throws Exception {
        Forest f=(Forest)RuntimeEnvironment.getApplication();
        f.ready.get(20,TimeUnit.SECONDS);
        service=Robolectric.buildService(RadioService.class).create().get();
        Shadows.shadowOf(f).setComponentNameAndServiceForBindService(new android.content.ComponentName(f,RadioService.class),service.onBind(new android.content.Intent("androidx.media3.session.MediaLibraryService")));
        for(boolean dark:new boolean[]{true,false}){
            f.prefs.edit().putBoolean("dark",dark).apply();
            try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
                MainActivity a=controller.get();
                assertEquals(dark,a.dark);
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                assertNotNull(a.player);
                a.player.setMediaItem(new androidx.media3.common.MediaItem.Builder().setMediaId(f.home().id()).build());
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                assertEquals(f.home().url(),service.player.getCurrentMediaItem().localConfiguration.uri.toString());
                a.player.clearMediaItems();
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                View root=a.findViewById(android.R.id.content);
                root.measure(View.MeasureSpec.makeMeasureSpec(780,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1688,View.MeasureSpec.EXACTLY));
                root.layout(0,0,780,1688);
                Bitmap image=Bitmap.createBitmap(780,1688,Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(image));
                File folder=new File("build/reports/globe");
                folder.mkdirs();
                try(var out=new FileOutputStream(new File(folder,dark?"dark.png":"light.png"))){
                    image.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                assertEquals(root.getWidth(),a.earth.getWidth());
                assertEquals(root.getHeight(),a.earth.getHeight());
                assertTrue(a.earth.cy>0 && a.earth.cy<root.getHeight()/2f);
                for(int x:new int[]{0,root.getWidth()})for(int y:new int[]{0,root.getHeight()})
                    assertTrue(Math.hypot(x-a.earth.cx,y-a.earth.cy)<a.earth.radius());
                a.earth.overview=true;
                assertTrue(a.earth.radius()*2<a.earth.target.width());
                a.earth.changeZoom(2);
                assertFalse(a.earth.overview);
                a.earth.zoom=1;
                a.earth.changeZoom(8);
                assertEquals(8,a.earth.zoom,0);
                assertTrue(Globe.dotRadius(8)>Globe.dotRadius(1));
                root.draw(new Canvas(image));
                try(var out=new FileOutputStream(new File(folder,dark?"zoom-dark.png":"zoom-light.png"))){
                    image.compress(Bitmap.CompressFormat.PNG,100,out);
                }
                a.earth.changeZoom(.125f);
                for(int key:new int[]{19,20,21,22}){
                    a.earth.center(f.home());
                    assertTrue(a.earth.onKeyDown(key,new KeyEvent(0,key)));
                    assertNotEquals(f.home(),a.selected);
                }
                a.earth.center(f.home());
                long t=android.os.SystemClock.uptimeMillis();
                float x=a.earth.getWidth()/2f,y=a.earth.getHeight()/2f;
                a.earth.onTouchEvent(MotionEvent.obtain(t,t,0,x,y,0));
                a.earth.onTouchEvent(MotionEvent.obtain(t,t+50,2,x-100,y,0));
                a.earth.onTouchEvent(MotionEvent.obtain(t,t+100,1,x-100,y,0));
                assertTrue(a.earth.lon>f.home().lon());
                Station target=a.selected;
                if(a.earth.slide!=null)a.earth.slide.end();
                assertEquals(target.lat(),a.earth.lat,0);
                assertEquals(target.lon(),a.earth.lon,0);
                assertNull(a.player.getCurrentMediaItem());
                // The second tap zooms without selecting the station under the finger.
                a.earth.center(f.home());
                float gx=a.earth.cx+140,gy=a.earth.cy-120;
                for(int i=0;i<2;i++){
                    long down=t+250+i*120;
                    a.earth.onTouchEvent(MotionEvent.obtain(down,down,0,gx,gy,0));
                    a.earth.onTouchEvent(MotionEvent.obtain(down,down+45,1,gx,gy,0));
                }
                assertNotNull(a.earth.zoomMotion);
                a.earth.zoomMotion.end();
                assertEquals(2,a.earth.zoom,.01);
                assertSame(f.home(),a.selected);
                assertNull(a.earth.slide);
                long d=t+1000;
                a.earth.onTouchEvent(MotionEvent.obtain(d,d,0,gx,gy,0));
                a.earth.onTouchEvent(MotionEvent.obtain(d,d+45,1,gx,gy,0));
                d+=120;
                a.earth.onTouchEvent(MotionEvent.obtain(d,d,0,gx,gy,0));
                a.earth.onTouchEvent(MotionEvent.obtain(d,d+30,2,gx,gy+240,0));
                assertEquals(4,a.earth.zoom,.01);
                a.earth.onTouchEvent(MotionEvent.obtain(d,d+70,2,gx,gy-240,0));
                a.earth.onTouchEvent(MotionEvent.obtain(d,d+90,1,gx,gy-240,0));
                assertEquals(1,a.earth.zoom,.01);
                assertNull(a.earth.zoomMotion);
                assertSame(f.home(),a.selected);
                assertNull(a.earth.slide);
                t+=1500;
                // A tap must choose a destination without teleporting the camera.
                a.earth.center(f.home());
                float tx=a.earth.cx+140,ty=a.earth.cy-120;
                a.earth.onTouchEvent(MotionEvent.obtain(t+800,t+800,0,tx,ty,0));
                a.earth.onTouchEvent(MotionEvent.obtain(t+800,t+860,1,tx,ty,0));
                assertNull(a.earth.slide);
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(ViewConfiguration.getDoubleTapTimeout(),TimeUnit.MILLISECONDS);
                assertNotEquals(f.home(),a.selected);
                // The paused looper may complete the animation while dispatching the tap.
                // Exercise the glide separately so we can inspect and interrupt it mid-frame.
                Station tapped=a.selected;
                a.earth.center(f.home());
                a.earth.glide(tapped,false);
                assertNotNull(a.earth.slide);
                double initial=a.earth.lon;
                assertEquals(f.home().lon(),initial,.001);
                a.earth.slide.setCurrentPlayTime(100);
                assertTrue(a.earth.lon>initial);
                assertTrue(a.earth.lon<a.selected.lon());
                var interrupted=a.earth.slide;
                a.earth.onTouchEvent(MotionEvent.obtain(t+1100,t+1100,0,x,y,0));
                assertNull(a.earth.slide);
                assertFalse(interrupted.isRunning());
                a.earth.onTouchEvent(MotionEvent.obtain(t+1100,t+1140,3,x,y,0));
                a.earth.lon+=365;
                a.earth.moved();
                assertTrue(a.earth.lon<180);
                assertNotNull(a.selected);
                a.earth.changeZoom(6.5f);
                double lat=a.earth.lat, lon=a.earth.lon;
                String id=a.selected.id();
                f.prefs.edit().putBoolean("dark",!dark).apply();
                controller.recreate();
                MainActivity restored=controller.get();
                assertEquals(!dark,restored.dark);
                assertEquals(6.5f,restored.earth.zoom,0);
                assertEquals(lat,restored.earth.lat,0);
                assertEquals(lon,restored.earth.lon,0);
                assertEquals(id,restored.selected.id());
            }
        }
    }
}
