package fm.waveforest;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

// Optional, unofficial Radio Garden API. Fail closed if a challenge or a new schema appears.
final class Garden {
    static final String BASE="https://radio.garden/api/ara/content/";
    static JSONObject fetch(String path)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(BASE+path).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setRequestProperty("User-Agent","WaveForest/0.1");
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
            StringBuilder text=new StringBuilder();
            String line;
            while((line=r.readLine())!=null){
                text.append(line);
                if(text.length()>12000000)throw new IOException();
            }
            return new JSONObject(text.toString()).getJSONObject("data");
        }finally{c.disconnect();}
    }
    private JSONArray places;
    List<String> nearby(Geo geo)throws Exception{
        if(places==null)places=fetch("places").getJSONArray("list");
        JSONObject place=null;
        double best=-2;
        for(int i=0;i<places.length();i++){
            JSONObject p=places.getJSONObject(i);
            JSONArray xy=p.getJSONArray("geo");
            double score=geo.front.dot(new Geo.Point(xy.getDouble(1),xy.getDouble(0)));
            if(score>best){best=score;place=p;}
        }
        if(place==null || !place.getString("id").matches("[a-zA-Z0-9_-]+")) throw new IOException();
        return channels(place,fetch("page/"+place.getString("id")+"/channels"));
    }
    static List<String> channels(JSONObject place,JSONObject page)throws JSONException {
        JSONArray groups=page.getJSONArray("content");
        JSONArray xy=place.getJSONArray("geo");
        List<String> lines=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(int k=0;k<groups.length();k++){
            JSONObject group=groups.optJSONObject(k);
            if(group==null || !"channel".equals(group.optString("itemsType","channel")))continue;
            JSONArray items=group.optJSONArray("items");
            if(items==null)continue;
            for(int i=0;i<items.length();i++){
                JSONObject row=items.optJSONObject(i);
                if(row==null)continue;
                JSONObject station=row.optJSONObject("page");
                if(station==null)station=row;
                JSONObject city=station.optJSONObject("place");
                if(city!=null && !city.optString("id",place.optString("id")).equals(place.optString("id")))continue;
                String title=clean(station.optString("title"));
                if(title.isEmpty())continue;
                String href=station.optString("url");
                if(!href.startsWith("/listen/"))continue;
                String id=href.substring(href.lastIndexOf('/')+1);
                if(!id.matches("[a-zA-Z0-9_-]+") || !seen.add(id))continue;
                lines.add(String.join("\t","rg-"+id,title,
                    clean(place.getString("country")),clean(place.getString("title")),
                    xy.getString(1),xy.getString(0),BASE+"listen/"+id+"/channel.mp3","0","radio garden"));
            }
        }
        return lines;
    }
    static String clean(String s){return s.replaceAll("\\s+"," ").trim();}
}
