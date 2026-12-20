package fm.waveforest;

import android.content.res.AssetManager;
import android.graphics.*;
import java.io.*;

final class Atlas {
    record Tile(Geo.Point center, float[][] rings){}
    record Label(Geo.Point position, float level, boolean country, String name){}
    final Tile[] land, detailed, lakes;
    final float[][] borders;
    final Label[] labels;
    final Bitmap relief;

    Atlas(AssetManager assets) throws IOException {
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(assets.open("atlas.bin"),65536))){
            land=layer(in);
            detailed=layer(in);
            lakes=layer(in);
            borders=layer(in)[0].rings();
            labels=new Label[in.readInt()];
            for(int i=0;i<labels.length;i++)
                labels[i]=new Label(point(in),in.readFloat(),in.readBoolean(),in.readUTF());
        }
        try(InputStream in=assets.open("relief.jpg")){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.RGB_565;
            relief=BitmapFactory.decodeStream(in,null,options);
        }
    }
    private static Geo.Point point(DataInputStream in)throws IOException{
        return new Geo.Point(in.readShort()/32767d,in.readShort()/32767d,in.readShort()/32767d);
    }
    private static Tile[] layer(DataInputStream in)throws IOException{
        Tile[] tiles=new Tile[in.readInt()];
        for(int i=0;i<tiles.length;i++){
            Geo.Point center=point(in);
            float[][] rings=new float[in.readInt()][];
            for(int j=0;j<rings.length;j++){
                float[] xyz=new float[in.readInt()*3];
                for(int k=0;k<xyz.length;k++)xyz[k]=in.readShort()/32767f;
                rings[j]=xyz;
            }
            tiles[i]=new Tile(center,rings);
        }
        return tiles;
    }
}
