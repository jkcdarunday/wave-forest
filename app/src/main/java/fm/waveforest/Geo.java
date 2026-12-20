package fm.waveforest;

import java.util.*;
import static java.lang.Math.*;

final class Geo {
    // Unit sphere in Earth-fixed coordinates. A dot product orders great-circle distances.
    record Point(double x,double y,double z) {
        Point(double lat,double lon) {
            this(cos(toRadians(lat))*cos(toRadians(lon)), cos(toRadians(lat))*sin(toRadians(lon)), sin(toRadians(lat)));
        }
        double dot(Point b) { return x*b.x+y*b.y+z*b.z; }
    }
    final Point front,east,north;
    Geo(double lat,double lon) {
        front=new Point(lat,lon);
        east=new Point(0,lon+90);
        north=new Point(lat+90,lon);
    }
    static double wrap(double lon) { return lon-360*floor((lon+180)/360); }

    // North, east, south, west. Favor nearby stations close to the intended bearing.
    Station[] directions(Map<Station,Point> points) {
        return directions(points,0);
    }
    Station[] directions(Map<Station,Point> points,double minDegrees) {
        double minDistance=max(1e-7,1-cos(toRadians(minDegrees)));
        double[] best={10,10,10,10};
        Station[] result=new Station[4];
        points.forEach((s,p)->{
            double distance=1-front.dot(p);
            if(distance<minDistance) return;
            double x=east.dot(p), y=north.dot(p);
            int i=abs(x)>abs(y) ? (x>0?1:3) : (y>0?0:2);
            double score=distance*(2-max(abs(x),abs(y))/hypot(x,y));
            if(score<best[i]) { best[i]=score; result[i]=s; }
        });
        return result;
    }
    // The drag preview only needs the closest signal. Avoid sorting and allocating a heap per frame.
    Station closest(Map<Station,Point> points){
        Station closest=null;
        double best=-Double.MAX_VALUE;
        for(var entry:points.entrySet()){
            double score=front.dot(entry.getValue());
            if(score>best){
                best=score;
                closest=entry.getKey();
            }
        }
        return closest;
    }

    List<Station> nearest(Map<Station,Point> points,int limit) {
        Comparator<Map.Entry<Station,Point>> byDistance=Comparator.comparingDouble(e->-front.dot(e.getValue()));
        PriorityQueue<Map.Entry<Station,Point>> heap=new PriorityQueue<>(byDistance.reversed());
        for(var entry:points.entrySet()){
            if(heap.size()<limit)heap.add(entry);
            else if(byDistance.compare(entry,heap.peek())<0){heap.poll();heap.add(entry);}
        }
        List<Station> out=new ArrayList<>();
        while(!heap.isEmpty())out.add(heap.remove().getKey());
        Collections.reverse(out);
        return out;
    }
}
