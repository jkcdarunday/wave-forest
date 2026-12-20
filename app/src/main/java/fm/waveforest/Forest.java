package fm.waveforest;

import android.app.Application;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class Forest extends Application {
    final Map<String,Station> stations=new LinkedHashMap<>();
    final Map<Station,Geo.Point> points=new LinkedHashMap<>();
    final Map<String,List<Station>> countries=new TreeMap<>();
    private final Map<Geo.Point,List<Station>> sites=new HashMap<>();
    private final Map<Station,String> keywords=new LinkedHashMap<>();
    Atlas atlas;
    SharedPreferences prefs;
    static final String START="823af2db-f908-48e9-8a59-1a22ae704a86";
    final ExecutorService io=Executors.newSingleThreadExecutor();
    final CompletableFuture<Void> ready=new CompletableFuture<>();

    public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("wave",MODE_PRIVATE);
        io.execute(()->{
            try {
                for(String file:new String[]{"stations.tsv","garden.tsv"})try(BufferedReader r=read(file)) {
                    String line;
                    while((line=r.readLine())!=null) add(Station.parse(line));
                }
                for(String line:prefs.getStringSet("garden",Collections.emptySet())) add(Station.parse(line));
                atlas=new Atlas(getAssets());
                ready.complete(null);
            } catch(Exception e){ready.completeExceptionally(e);}
        });
    }
    BufferedReader read(String file)throws IOException {
        return new BufferedReader(new InputStreamReader(getAssets().open(file),"UTF-8"));
    }
    void add(Station s){
        if(stations.putIfAbsent(s.id(),s)!=null) return;
        Geo.Point point=new Geo.Point(s.lat(),s.lon());
        List<Station> site=sites.computeIfAbsent(point,k->new ArrayList<>());
        if(site.isEmpty())points.put(s,point);
        site.add(s);
        keywords.put(s,(s.name()+" "+s.region()+" "+s.code()+" "+s.tags()).toLowerCase(Locale.ROOT));
        countries.computeIfAbsent(s.country(),k->new ArrayList<>()).add(s);
    }
    List<Station> nearby(Geo at,int limit){
        List<Station> out=new ArrayList<>();
        Set<String> urls=new HashSet<>();
        for(Station first:at.nearest(points,limit)){
            for(Station s:sites.get(points.get(first)))if(urls.add(s.url()))out.add(s);
            if(out.size()>=limit)break;
        }
        return out;
    }
    private final Garden garden=new Garden();
    CompletableFuture<List<Station>> lookup(Geo location){
        CompletableFuture<List<Station>> future=new CompletableFuture<>();
        io.execute(()->{
            try{
                List<String> rows=garden.nearby(location);
                List<Station> hits=new ArrayList<>();
                for(String line:rows) hits.add(Station.parse(line));
                if(hits.isEmpty())throw new IOException("No stations returned");
                new android.os.Handler(getMainLooper()).post(()->{
                    Set<String> stored=new HashSet<>(prefs.getStringSet("garden",Collections.emptySet()));
                    stored.addAll(rows);
                    prefs.edit().putStringSet("garden",stored).apply();
                    List<Station> result=new ArrayList<>();
                    for(Station s:hits){
                        add(s);
                        result.add(stations.get(s.id()));
                    }
                    future.complete(result);
                });
            }catch(Exception e){future.completeExceptionally(e);}
        });
        return future;
    }
    Station home(){
        return stations.getOrDefault(prefs.getString("center",START),stations.getOrDefault(START,stations.get("paradise")));
    }
    List<Station> list(String key){
        List<Station> out=new ArrayList<>();
        for(String id:prefs.getString(key,"").split(",")){
            Station s=stations.get(id);
            if(s!=null) out.add(s);
        }
        return out;
    }
    void remember(String key,Station s,boolean toggle){
        List<String> ids=new ArrayList<>();
        for(Station item:list(key)) ids.add(item.id());
        if(!ids.remove(s.id()) || !toggle) ids.add(0,s.id());
        if(key.equals("recent") && ids.size()>30) ids.remove(30);
        prefs.edit().putString(key,String.join(",",ids)).apply();
    }
    List<Station> search(String query){
        List<Station> hits=new ArrayList<>();
        String term=query.trim().toLowerCase(Locale.ROOT);
        for(var entry:keywords.entrySet()){
            if(entry.getValue().contains(term)) hits.add(entry.getKey());
            if(hits.size()==100) break;
        }
        for(var group:countries.entrySet()) if(group.getKey().toLowerCase(Locale.ROOT).contains(term))
            for(Station s:group.getValue()) if(hits.size()<100 && !hits.contains(s)) hits.add(s);
        return hits;
    }
}
