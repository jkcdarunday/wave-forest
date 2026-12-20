package fm.waveforest;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import java.util.function.Consumer;
import static java.lang.Math.*;

// Coordinates and gestures are in the head unit's surface pixels, independent of the phone.
final class BroadcastMap implements SurfaceCallback {
    private final Forest forest;
    private final Consumer<Station> select;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable settle=this::settleNow;
    private final Paint credit=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable redraw=this::draw;
    private float density=1;
    private int style;
    private boolean decoding,closed,dragging;
    private final Runnable centerPress;
    private Station target;
    private final Rect visible=new Rect();
    private final Rect stable=new Rect();
    private final Rect area=new Rect();
    private Surface surface;
    private Globe globe;
    private ValueAnimator glide, scaling;
    private float goal=1;
    private boolean fillRequested;
    float zoom=1,cx,cy,radius;
    double lat,lon;
    boolean dark,panning;
    String playback="";
    private final android.text.TextPaint label=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);

    BroadcastMap(Forest f,Station start,boolean night,Consumer<Station> listener,Runnable centerPress){
        forest=f;select=listener;dark=night;
        this.centerPress=centerPress;
        target=start;
        zoom=max(1,min(100,f.prefs.getFloat("autoZoom",1)));
        lat=start.lat();lon=start.lon();
        globe=new Globe(f,1);
    }
    void activate(){
        closed=false;
        style(forest.prefs.getInt("mapStyle",0));
    }
    void style(int next){
        style=next;
        if(globe.satellite!=null && next!=2){
            globe.satellite.stop();
            globe.satellite=null;
        }
        if(next==2 && globe.satellite==null){
            globe.satellite=new Satellite(()->!closed && surface!=null && surface.isValid(),()->{
                main.removeCallbacks(redraw);
                main.postDelayed(redraw,16);
            });
        }
        if(next==0)globe.marble=null;
        if(next!=0 && !decoding && globe.marble==null){
            decoding=true;
            Satellite.pool.execute(()->{
                Bitmap result=Satellite.offline(forest);
                main.post(()->{
                    decoding=false;
                    if(!closed && style!=0){globe.marble=result;draw();}
                });
            });
        }
        draw();
    }
    Geo center(){return new Geo(lat,lon);}
    @Override public void onSurfaceAvailable(SurfaceContainer container){
        Surface next=container.getSurface();
        if(closed){if(next!=null)next.release();return;}
        if(surface!=null && surface!=next)surface.release();
        surface=next;
        float dpi=max(1,container.getDpi()/160f);
        if(dpi!=density){
            density=dpi;
            Globe previous=globe;
            globe=new Globe(forest,density);
            globe.marble=previous.marble;
            globe.satellite=previous.satellite;
        }
        draw();
    }
    @Override public void onSurfaceDestroyed(SurfaceContainer container){
        if(surface!=null)surface.release();
        surface=null;
    }
    @Override public void onVisibleAreaChanged(Rect rect){visible.set(rect);draw();}
    @Override public void onStableAreaChanged(Rect rect){stable.set(rect);draw();}
    void close(){
        if(closed)return;
        closed=true;
        // Android Auto retains Pan mode when the launcher temporarily covers this screen.
        main.removeCallbacks(redraw);
        if(globe.satellite!=null)globe.satellite.stop();
        globe.satellite=null;
        globe.marble=null;
        dragging=false;
        visible.setEmpty();
        stable.setEmpty();
        lat=target.lat();lon=target.lon();
        if(scaling!=null && scaling.isStarted())zoom=goal;
        forest.prefs.edit().putFloat("autoZoom",zoom).putString("autoSelection",target.id()).apply();
        main.removeCallbacks(settle);
        if(glide!=null)glide.cancel();
        if(scaling!=null)scaling.cancel();
        globe.opening=0;
        if(surface!=null)surface.release();
        surface=null;
    }
    void draw(){
        if(closed||surface==null||!surface.isValid())return;
        Canvas canvas;
        try{canvas=surface.lockCanvas(null);}
        catch(Surface.OutOfResourcesException|IllegalArgumentException|IllegalStateException e){return;}
        try{render(canvas);}
        finally{surface.unlockCanvasAndPost(canvas);}
    }
    void render(Canvas c){
        c.drawColor(dark?0xff091b20:0xffeff6f4);
        // Transient action strips must not recenter or resize the globe.
        area.set(stable.isEmpty()?visible:stable);
        if(!area.intersect(0,0,c.getWidth(),c.getHeight()))area.set(0,0,c.getWidth(),c.getHeight());
        // In Pan mode the host removes the top actions and vertically centers its arrows.
        if(panning){area.top=0;area.bottom=c.getHeight();}
        cx=area.exactCenterX();cy=area.exactCenterY();
        float base=max(1,.46f*min(area.width(),area.height()));
        if(fillRequested && (!stable.isEmpty() || !visible.isEmpty())){
            float diagonal=(float)hypot(max(cx,c.getWidth()-cx),max(cy,c.getHeight()-cy));
            zoom=goal=min(100,diagonal/base+.02f);
            forest.prefs.edit().putFloat("autoZoom",zoom).apply();
            fillRequested=false;
        }
        radius=base*zoom;
        globe.labelArea.set(area);
        globe.labelArea.offset(-round(cx),-round(cy));
        c.save();
        c.translate(cx,cy);
        globe.draw(c,center(),radius,dark,true,zoom);
        c.restore();
        if(panning && !dragging)drawStation(c);
        if(globe.marble!=null)Satellite.attribution(c,credit,area,style,density,cx>=c.getWidth()/2f);
    }
    // The host hides the station pane in Pan mode. Keep the selected feature labelled.
    private void drawStation(Canvas canvas){
        float x=area.exactCenterX(),y=area.top+12*density;
        float width=Math.min(340*density,area.width()*.8f);
        if(width<80*density || area.height()<200*density)return;
        label.setColor(0xe6192a2d);
        canvas.drawRoundRect(x-width/2,y,x+width/2,y+54*density,12*density,12*density,label);
        label.setTextAlign(Paint.Align.CENTER);
        label.setColor(Color.WHITE);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextSize(17*density);
        canvas.drawText(shorten(target.name(),width),x,y+22*density,label);
        label.setTypeface(Typeface.DEFAULT);
        label.setTextSize(14*density);
        label.setColor(0xffb7eddb);
        canvas.drawText(shorten(playback.isEmpty()?target.place():playback+" · "+target.place(),width),x,y+43*density,label);
    }
    private String shorten(String text,float width){
        return android.text.TextUtils.ellipsize(text,label,width-20*density,android.text.TextUtils.TruncateAt.END).toString();
    }
    @Override public void onScroll(float dx,float dy){
        if(closed || radius<=0 || !Float.isFinite(dx) || !Float.isFinite(dy))return;
        dragging=true;
        if(glide!=null)glide.cancel();
        main.removeCallbacks(settle);
        lon=Geo.wrap(lon+toDegrees(dx/radius)/max(.15,cos(toRadians(lat))));
        lat=max(-89.99,min(89.99,lat-toDegrees(dy/radius)));
        globe.opening=1;
        draw();
        main.postDelayed(settle,300);
    }
    @Override public void onClick(float x,float y){
        if(closed || radius<=0)return;
        if(hypot(x-cx,y-cy)<20*density){centerPress.run();return;}
        double u=(x-cx)/radius,v=(cy-y)/radius;
        if(u*u+v*v>1)return;
        double z=sqrt(max(0,1-u*u-v*v));
        Geo g=center();
        double a=toDegrees(asin(max(-1,min(1,v*g.north.z()+z*g.front.z()))));
        double b=toDegrees(atan2(u*g.east.y()+v*g.north.y()+z*g.front.y(),
                u*g.east.x()+v*g.north.x()+z*g.front.x()));
        lock(new Geo(a,b));
    }
    void settleNow(){
        if(dragging)lock(center());
    }
    void move(int direction){
        // Fallback for hosts that show zoom but hide the standard Pan action.
        double step=max(.02,14/zoom);
        Station next=center().directions(forest.points,step)[direction];
        if(next==null)next=center().directions(forest.points)[direction];
        if(next!=null)focus(next);
    }
    private void lock(Geo point){
        focus(point.closest(forest.points));
    }
    void focus(Station station){
        target=station;
        dragging=false;
        main.removeCallbacks(settle);
        if(glide!=null)glide.cancel();
        select.accept(station);
        if(closed){
            lat=station.lat();lon=station.lon();
            return;
        }
        double fromLat=lat,fromLon=lon, delta=Geo.wrap(station.lon()-lon);
        glide=ValueAnimator.ofFloat(0,1);
        glide.setDuration(270);
        glide.addUpdateListener(a->{
            float t=(float)a.getAnimatedValue();
            globe.opening=1-t;
            lat=fromLat+t*(station.lat()-fromLat);
            lon=Geo.wrap(fromLon+t*delta);
            draw();
        });
        glide.start();
    }
    @Override public void onScale(float x,float y,float factor){
        if(closed || !Float.isFinite(factor) || factor<=0)return;
        if(scaling!=null)scaling.cancel();
        zoom=max(1,min(100,zoom*factor));
        draw();
    }
    void fit(boolean fill){
        if(scaling!=null)scaling.cancel();
        fillRequested=fill;
        if(!fill){
            zoom=goal=1;
            forest.prefs.edit().putFloat("autoZoom",zoom).apply();
        }
        draw();
    }
    void step(float factor){
        if(closed || !Float.isFinite(factor) || factor<=0)return;
        // Count each press even if the previous animation has not drawn its first frame.
        float base=scaling!=null && scaling.isStarted()?goal:zoom;
        if(scaling!=null)scaling.cancel();
        goal=max(1,min(100,base*factor));
        scaling=ValueAnimator.ofFloat(zoom,goal);
        scaling.setDuration(240);
        scaling.setInterpolator(new android.view.animation.DecelerateInterpolator());
        scaling.addUpdateListener(a->{zoom=(float)a.getAnimatedValue();draw();});
        scaling.start();
    }
}
