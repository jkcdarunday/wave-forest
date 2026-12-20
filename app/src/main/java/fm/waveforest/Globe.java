package fm.waveforest;

import android.graphics.*;
import java.util.*;
import static java.lang.Math.*;

final class Globe {
    float opening;
    Bitmap marble;
    Satellite satellite;
    private final Paint photo=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final Forest forest;
    private final Atlas atlas;
    private final float dp;
    private final Rect clip=new Rect();
    final Rect labelArea=new Rect();
    private final List<RectF> occupied=new ArrayList<>();
    private float[] dots=new float[0];
    private final float[] mesh=new float[181*91*2];
    private final int[] visibility=new int[181*91];
    private static final Geo.Point[] sphere=new Geo.Point[181*91];
    private static final Paint terrain=new Paint(Paint.FILTER_BITMAP_FLAG);
    static {
        for(int j=0;j<=90;j++)for(int i=0;i<=180;i++)
            sphere[j*181+i]=new Geo.Point(90-2*j,2*i-180);
        // The Natural Earth raster uses gray 206 for flat areas. Only shade slopes.
        // Scale the offset by source alpha so hidden back-facing triangles stay transparent.
        terrain.setColorFilter(new ColorMatrixColorFilter(new float[]{
            0,0,0,0,0, 0,0,0,0,42, 0,0,0,0,52, -2,0,0,412f/255f,0}));
    }
    Globe(Forest f){this(f,f.getResources().getDisplayMetrics().density);}
    Globe(Forest f,float density){
        forest=f;atlas=f.atlas;
        dp=density;

    }
    void draw(Canvas c, Geo g, float r, boolean dark, boolean pins,float zoom){
        Paint p=paint;
        p.setStyle(Paint.Style.FILL);
        c.getClipBounds(clip);
        float unit=pins?dp:1f;
        double span=hypot(max(abs(clip.left),abs(clip.right)),max(abs(clip.top),abs(clip.bottom)))/r;
        // Tile centers are at most 7.1 degrees from any vertex.
        double threshold=cos(asin(min(1,span))+.13);
        p.setShader(new RadialGradient(-r*.28f,-r*.38f,r*1.45f,
                dark?0xff22536a:0xffc5eefb,dark?0xff051729:0xff4c93c3,Shader.TileMode.CLAMP));
        c.drawCircle(0,0,r,p);
        p.setShader(null);
        c.save();
        path.rewind();
        path.addCircle(0,0,r,Path.Direction.CW);
        c.clipPath(path);
        boolean imagery=pins && marble!=null;
        if(!imagery){
            project(g,r,zoom>=4?atlas.detailed:atlas.land,threshold);
            p.setShader(new LinearGradient(-r,-r,r,r,dark?0xff438b78:0xffb0dcae,
                    dark?0xff164d4f:0xff52ae91,Shader.TileMode.CLAMP));
            c.drawPath(path,p);
            p.setShader(null);
        }
        if(pins && (imagery || zoom<18)){
            for(int i=0;i<sphere.length;i++){
                Geo.Point v=sphere[i];
                double z=g.front.dot(v);
                visibility[i]=z<-.05?Color.TRANSPARENT:Color.WHITE;
                // Push the far hemisphere outside the disk, avoiding a folded texture.
                double k=z>=0?r:r*(1-z)/max(.00001,sqrt(1-z*z));
                mesh[i*2]=(float)(k*g.east.dot(v));
                mesh[i*2+1]=(float)(-k*g.north.dot(v));
            }
            c.drawBitmapMesh(imagery?marble:atlas.relief,180,90,mesh,0,visibility,0,imagery?photo:terrain);
            if(imagery && satellite!=null)satellite.draw(c,g,r,clip);
        }
        if(!imagery){
            project(g,r,atlas.lakes,threshold);
            p.setColor(dark?0xff173b51:0xff84c5e3);
            c.drawPath(path,p);
        }else dark=true;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(.65f*unit);
        p.setColor(dark?0x997bd2c1:0x99507b6a);
        path.rewind();
        for(float[] line:atlas.borders){
            boolean start=true;
            for(int i=0;i<line.length;i+=3){
                if(dot(g.front,line,i)<0){start=true;continue;}
                float x=r*dot(g.east,line,i),y=-r*dot(g.north,line,i);
                if(start)path.moveTo(x,y);else path.lineTo(x,y);
                start=false;
            }
        }
        c.drawPath(path,p);
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(0,0,r,new int[]{0,0,0x40002040,0x55b2f5ff},
            new float[]{0,.74f,.975f,1},Shader.TileMode.CLAMP));
        c.drawCircle(0,0,r,p);
        p.setShader(null);
        c.restore();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(unit);
        p.setColor(dark?0xff61b5be:0xff539eb2);
        c.drawCircle(0,0,r,p);
        if(pins){
            drawDots(c,g,r,zoom,dark);
            drawLabels(c,g,r,zoom,dark);
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xfffeac31);
        c.drawCircle(0,0,4*unit*(1-opening),p);
        p.setStyle(Paint.Style.STROKE);
        float ring=12+6*opening;
        for(int pass=0;pass<2;pass++){
            p.setStrokeWidth((pass==0?3.8f:2)*unit);
            p.setColor(pass==0?0x990e3542:0xffffbc48);
            c.drawCircle(0,0,ring*unit,p);
            for(int i=0;i<4;i++){c.drawLine((ring+3)*unit,0,(ring+8)*unit,0,p);c.rotate(90);}
        }
    }
    private static float dot(Geo.Point v,float[] xyz,int i){
        return (float)(v.x()*xyz[i]+v.y()*xyz[i+1]+v.z()*xyz[i+2]);
    }
    private void project(Geo g,float r,Atlas.Tile[] tiles,double threshold){
        path.rewind();
        path.setFillType(Path.FillType.EVEN_ODD);
        for(Atlas.Tile tile:tiles){
            if(g.front.dot(tile.center())<threshold)continue;
            for(float[] ring:tile.rings()){
                for(int i=0;i<ring.length;i+=3){
                    float z=dot(g.front,ring,i);
                    float scale=z<0?r*(1-z):r;
                    float x=scale*dot(g.east,ring,i),y=-scale*dot(g.north,ring,i);
                    if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
                }
                path.close();
            }
        }
    }
    private void drawLabels(Canvas c,Geo g,float r,float zoom,boolean dark){
        Paint p=paint;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        float level=1.75f+(float)(log(zoom)/log(2))*1.5f;
        occupied.clear();
        occupied.add(new RectF(-19*dp,-19*dp,19*dp,19*dp));
        RectF rect=new RectF();
        for(Atlas.Label label:atlas.labels){
            if(label.level()>level+1)break;
            if(label.country()?label.level()>level:label.level()>level+1 || zoom<3)continue;
            if(label.country()&&zoom>9)continue;
            Geo.Point v=label.position();
            if(g.front.dot(v)<.45)continue;
            float x=r*(float)g.east.dot(v),y=-r*(float)g.north.dot(v);
            if(!clip.contains((int)x,(int)y))continue;
            p.setTextSize((label.country()?10:11)*dp);
            float half=p.measureText(label.name())/2+4*dp;
            if(hypot(abs(x)+half,abs(y)+12*dp)>r)continue;
            if(!label.country()){
                y-=13*dp;
                // Keep the central city visible even with the reticle over its station.
                if(abs(x)<half+20*dp && abs(y)<30*dp)y=y<0?-32*dp:32*dp;
            }
            rect.set(x-half,y-9*dp,x+half,y+9*dp);
            if(rect.left<labelArea.left||rect.right>labelArea.right||rect.top<labelArea.top||rect.bottom>labelArea.bottom)continue;
            boolean overlap=false;
            for(RectF other:occupied)if(RectF.intersects(rect,other)){overlap=true;break;}
            if(overlap)continue;
            occupied.add(new RectF(rect));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f*dp);
            p.setColor(dark?0xb815343c:0xcce5f8ea);
            c.drawText(label.name(),x,y+3.5f*dp,p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(dark?0xffedfffa:0xff183b43);
            c.drawText(label.name(),x,y+3.5f*dp,p);
        }
    }
    static float dotRadius(float zoom){
        // Keep dense regions legible at world scale and grow smoothly to full size.
        float levels=(float)(log(max(1f,zoom))/log(2));
        return min(5.5f,1.05f+.68f*levels+.8f*min(1f,levels/2));
    }
    private void drawDots(Canvas c,Geo g,float r,float zoom,boolean dark){
        float size=dotRadius(zoom)*dp;
        int n=projectDots(g,r,clip,size+dp);
        paintDots(c,n,size,dark);
    }
    // Only geographic coordinates determine which stations share a marker.
    int projectDots(Geo g,float r,Rect bounds,float margin){
        if(dots.length<forest.points.size()*2)dots=new float[forest.points.size()*2];
        int n=0;
        for(Geo.Point point:forest.points.values()){
            if(g.front.dot(point)<=0)continue;
            float x=r*(float)g.east.dot(point),y=-r*(float)g.north.dot(point);
            if(x<bounds.left-margin||x>bounds.right+margin||y<bounds.top-margin||y>bounds.bottom+margin)continue;
            dots[n++]=x;dots[n++]=y;
        }
        return n;
    }
    private void paintDots(Canvas c,int n,float size,boolean dark){
        Paint p=paint;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2*size+1.4f*dp);
        p.setColor(dark?0xaa032029:0xdceeffed);
        c.drawPoints(dots,0,n,p);
        p.setStrokeWidth(2*size);
        p.setColor(dark?0xff71ffbc:0xff006454);
        c.drawPoints(dots,0,n,p);
    }
}
