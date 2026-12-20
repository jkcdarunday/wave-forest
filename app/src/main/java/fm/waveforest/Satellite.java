package fm.waveforest;

import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static java.lang.Math.*;

/** Orthographic rendering of Web Mercator tiles over the offline Blue Marble. */
final class Satellite {
    static final String ENDPOINT="https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/";
    static final ExecutorService pool=Executors.newFixedThreadPool(3);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final BooleanSupplier visible;
    private final Runnable redraw;
    final LruCache<Tile,Bitmap> images=new LruCache<>(128);
    private final Set<Tile> loading=new HashSet<>();
    private final List<Tile> wanted=new ArrayList<>();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float[] vertices=new float[2*33*33];
    private long retryAt;
    private boolean scheduled;
    private final Runnable fetch=this::request;
    private double lastX,lastY,lastZ;
    private float lastRadius;
    boolean active;

    Satellite(View view){this(view::isShown,view::postInvalidateOnAnimation);}
    Satellite(BooleanSupplier visible,Runnable redraw){
        this.visible=visible;
        this.redraw=redraw;
    }
    record Tile(int z,int x,int y) {
        String url(){return ENDPOINT+z+"/"+y+"/"+x;}
        double lon(double u){return (x+u)*360/(1<<z)-180;}
        double lat(double v){return toDegrees(atan(sinh(PI*(1-2*(y+v)/(1<<z)))));}
    }
    void stop(){
        active=false;
        main.removeCallbacks(fetch); scheduled=false;
        wanted.clear();
        images.evictAll();
    }
    void draw(Canvas c,Geo g,float radius,Rect bounds){
        active=true;
        wanted.clear();
        for(int x=0;x<4;x++)for(int y=0;y<4;y++)
            visit(c,g,radius,bounds,new Tile(2,x,y));
        // Wait until the user stops moving before spending mobile data.
        if(lastX!=g.front.x()||lastY!=g.front.y()||lastZ!=g.front.z()||lastRadius!=radius){
            main.removeCallbacks(fetch); scheduled=false;
            lastX=g.front.x();lastY=g.front.y();lastZ=g.front.z();lastRadius=radius;
        }
        if(!wanted.isEmpty() && loading.size()<3 && !scheduled){
            scheduled=true;
            main.postDelayed(fetch,max(220,retryAt-android.os.SystemClock.elapsedRealtime()));
        }
    }
    private void visit(Canvas c,Geo g,float r,Rect b,Tile tile){
        double lat=tile.lat(.5),width=2*PI/(1<<tile.z);
        Geo.Point mid=new Geo.Point(lat,tile.lon(.5));
        double extent=width*max(.01,cos(toRadians(max(0,abs(lat)-toDegrees(width/2)))));
        double x=g.east.dot(mid)*r,y=-g.north.dot(mid)*r;
        if(g.front.dot(mid)<-extent||x+r*extent<b.left||x-r*extent>b.right||
                y+r*extent<b.top||y-r*extent>b.bottom)return;
        int steps=1<<max(1,7-tile.z);
        boolean finer=r*width*cos(toRadians(lat))>350 && tile.z<13;
        Bitmap bitmap=images.get(tile);
        if(bitmap!=null || !finer){
            boolean visible=false;
            int n=0;
            for(int j=0;j<=steps;j++){
                double phi=tile.lat((double)j/steps);
                for(int i=0;i<=steps;i++){
                    Geo.Point point=new Geo.Point(phi,tile.lon((double)i/steps));
                    double z=g.front.dot(point);
                    double k=z>=0?r:r*(1-z)/max(.00001,sqrt(1-z*z));
                    float px=(float)(k*g.east.dot(point)),py=(float)(-k*g.north.dot(point));
                    vertices[n++]=px;vertices[n++]=py;
                    double pad=r*extent/steps;
                    if(z>=0 && px>=b.left-pad && px<=b.right+pad && py>=b.top-pad && py<=b.bottom+pad)visible=true;
                }
            }
            if(visible && bitmap!=null)c.drawBitmapMesh(bitmap,steps,steps,vertices,0,null,0,paint);
            else if(visible && !loading.contains(tile))wanted.add(tile);
        }
        if(finer)for(int i=0;i<2;i++)for(int j=0;j<2;j++)
            visit(c,g,r,b,new Tile(tile.z+1,tile.x*2+i,tile.y*2+j));
    }
    private void request(){
        scheduled=false;
        if(!active||!visible.getAsBoolean())return;
        for(Tile tile:wanted){
            if(loading.size()>=3)break;
            if(images.get(tile)!=null||!loading.add(tile))continue;
            pool.execute(()->{
                Bitmap result=download(tile);
                main.post(()->{
                    loading.remove(tile);
                    if(!active)return;
                    if(result!=null)images.put(tile,result);
                    else retryAt=android.os.SystemClock.elapsedRealtime()+20000;
                    redraw.run();
                });
            });
        }
    }
    static Bitmap download(Tile tile){
        HttpURLConnection conn=null;
        try{
            conn=(HttpURLConnection)new URL(tile.url()).openConnection();
            conn.setUseCaches(false);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("User-Agent","WaveForest/0.1 Android");
            if(conn.getResponseCode()!=200)return null;
            try(InputStream in=conn.getInputStream()){
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inPreferredConfig=Bitmap.Config.RGB_565;
                return BitmapFactory.decodeStream(in,null,options);
            }
        }catch(IOException e){return null;}
        finally{if(conn!=null)conn.disconnect();}
    }
    static Bitmap offline(Forest forest){
        try(InputStream in=forest.getAssets().open("blue-marble.jpg")){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.RGB_565;
            return BitmapFactory.decodeStream(in,null,options);
        }catch(IOException e){return null;}
    }
    static void attribution(Canvas canvas,Paint credit,Rect target,int style,float density,boolean controlsLeft){
        String[] lines=style==2?new String[]{"Powered by Esri · Esri, Vantor, Earthstar Geographics",
            "and the GIS User Community · NASA Earth Observatory"}:new String[]{"NASA Earth Observatory"};
        credit.setTextSize(Math.round(11*density));
        float width=0;
        for(String line:lines)width=Math.max(width,credit.measureText(line));
        float boxWidth=width+Math.round(12*density);
        float scale=Math.min(1f,target.width()/boxWidth);
        float x=controlsLeft?target.right-boxWidth*scale:target.left;
        float y=target.bottom-Math.round(4*density);
        canvas.save();
        canvas.translate(x,y);canvas.scale(scale,scale);
        credit.setColor(0xce06161b);
        canvas.drawRoundRect(0,-Math.round(15*density)*lines.length-Math.round(5*density),boxWidth,0,Math.round(5*density),Math.round(5*density),credit);
        credit.setColor(Color.WHITE);
        for(int i=0;i<lines.length;i++)canvas.drawText(lines[i],Math.round(6*density),-Math.round(6*density)-Math.round(15*density)*(lines.length-i-1),credit);
        canvas.restore();
    }
}
