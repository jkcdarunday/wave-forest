package fm.waveforest;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

// Local artwork for the car host. Only known tab icons and numeric coordinates are accepted.
public class Art extends ContentProvider {
    static Uri uri(Station s){
        return Uri.parse("content://"+BuildConfig.APPLICATION_ID+".globe/"+s.lat()+"/"+s.lon());
    }
    static Uri tab(String id){
        return switch(id){
            case "globe","countries","saved","recent" -> Uri.parse("content://"+BuildConfig.APPLICATION_ID+".globe/tab/"+id);
            default -> null;
        };
    }
    static void drawTab(Canvas c,String id){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(15);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        switch(id){
            case "globe" -> {
                c.drawCircle(128,128,100,p);
                c.drawOval(82,28,174,228,p);
                c.drawLine(28,128,228,128,p);
            }
            case "countries" -> {
                Path flag=new Path();
                flag.moveTo(53,225);flag.lineTo(53,35);flag.cubicTo(107,9,152,79,210,42);
                flag.lineTo(210,147);flag.cubicTo(152,184,107,114,53,140);
                c.drawPath(flag,p);
            }
            case "saved" -> {
                Path star=new Path();
                for(int i=0;i<10;i++){
                    double a=i*Math.PI/5;
                    int r=i%2==0?106:51;
                    float x=128+(float)Math.sin(a)*r,y=134-(float)Math.cos(a)*r;
                    if(i==0)star.moveTo(x,y);else star.lineTo(x,y);
                }
                star.close();c.drawPath(star,p);
            }
            case "recent" -> {
                c.drawCircle(128,128,100,p);
                c.drawLine(128,65,128,128,p);c.drawLine(128,128,175,155,p);
            }
        }
    }
    public boolean onCreate(){return true;}
    public String getType(Uri uri){return "image/png";}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!mode.equals("r") || uri.getPathSegments().size()!=2) throw new FileNotFoundException();
        if(uri.getPathSegments().get(0).equals("tab") && tab(uri.getLastPathSegment())!=null){
            return openPipeHelper(uri,getType(uri),null,uri.getLastPathSegment(),(fd,u,m,b,id)->{
                Bitmap icon=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
                drawTab(new Canvas(icon),id);
                icon.compress(Bitmap.CompressFormat.PNG,100,new FileOutputStream(fd.getFileDescriptor()));
            });
        }
        double lat,lon;
        try {
            lat=Double.parseDouble(uri.getPathSegments().get(0));
            lon=Double.parseDouble(uri.getPathSegments().get(1));
        } catch(NumberFormatException e){throw new FileNotFoundException();}
        if(!(Math.abs(lat)<=90 && Math.abs(lon)<=180)) throw new FileNotFoundException();
        return openPipeHelper(uri,getType(uri),null,new Geo(lat,lon),(fd,u,m,b,g)->{
            Forest f=(Forest)getContext().getApplicationContext();
            f.ready.join();
            Bitmap bitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(bitmap);
            c.drawColor(0xff091b20);
            c.translate(128,128);
            new Globe(f).draw(c,g,119,true,false,1);
            try(OutputStream out=new FileOutputStream(fd.getFileDescriptor())){
                bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
            }catch(IOException ignored){}
        });
    }
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
