package fm.waveforest;

import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.*;
import androidx.lifecycle.Lifecycle;
import java.util.*;
import java.util.function.Supplier;

final class BroadcastLibrary {
    private BroadcastLibrary(){}
    private static Row row(String label,OnClickListener action){
        return new Row.Builder().setTitle(label).setOnClickListener(action).build();
    }
    private static int limit(BroadcastScreen root){
        ConstraintManager manager=root.getCarContext().getCarService(ConstraintManager.class);
        return Math.max(2,manager.getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST));
    }
    private static Template list(String title,ItemList items){
        return new ListTemplate.Builder().setTitle(title).setHeaderAction(Action.BACK).setSingleList(items).build();
    }
    static void push(BroadcastScreen root,Supplier<Template> template){
        root.getScreenManager().push(new Screen(root.getCarContext()){
            @Override public Template onGetTemplate(){return template.get();}
        });
    }
    static void open(BroadcastScreen root){
        Forest f=root.forest;
        push(root,()->{
            ItemList.Builder items=new ItemList.Builder();
            items.addItem(row("Saved",()->stations(root,"Saved",f.list("saved"))));
            items.addItem(row("Recently played",()->stations(root,"Recently played",f.list("recent"))));
            if(root.current()!=null)items.addItem(row("Now playing · "+root.current().name(),()->{
                if(root.current()!=null)root.choose(root.current());
            }));
            items.addItem(row("Map & display",()->display(root)));
            items.addItem(row("Radio Garden near crosshair",()->garden(root)));
            items.addItem(row("Find broadcast area in Maps",root::explore));
            return list("Browse",items.build());
        });
    }
    static void display(BroadcastScreen root){
        Forest f=root.forest;
        push(root,()->{
            ItemList.Builder items=new ItemList.Builder();
            for(int i=0;i<MainActivity.MAPS.length;i++){
                int index=i;
                String name=MainActivity.MAPS[i];
                items.addItem(row((f.prefs.getInt("mapStyle",0)==i?"✓ ":"")+name,()->{
                    f.prefs.edit().putInt("mapStyle",index).apply();
                    root.getScreenManager().popToRoot();
                }));
            }
            items.addItem(row("Appearance",()->appearance(root)));
            items.addItem(row("Fill screen",()->{
                root.map.fit(true);
                root.getScreenManager().popToRoot();
            }));
            items.addItem(row("Whole globe",()->{
                root.map.fit(false);
                root.getScreenManager().popToRoot();
            }));
            return list("Map & display",items.build());
        });
    }
    static void appearance(BroadcastScreen root){
        Forest f=root.forest;
        push(root,()->{
            ItemList.Builder items=new ItemList.Builder();
            String[] themes={"Follow car","Light","Dark"};
            for(int i=0;i<themes.length;i++){
                int index=i;
                items.addItem(row((f.prefs.getInt("autoTheme",0)==i?"✓ ":"")+themes[i],()->{
                    f.prefs.edit().putInt("autoTheme",index).apply();
                    root.getScreenManager().popToRoot();
                }));
            }
            return list("Appearance",items.build());
        });
    }
    static void nearby(BroadcastScreen root){
        Station here=root.selected;
        stations(root,"Nearby",root.forest.nearby(new Geo(here.lat(),here.lon()),60));
    }
    static Row station(BroadcastScreen root,Station s){
        return new Row.Builder().setTitle(s.name()).addText(s.place())
                .setOnClickListener(()->root.choose(s)).build();
    }
    static void stations(BroadcastScreen root,String title,List<Station> stations){
        root.getScreenManager().push(new Results(root,title,stations));
    }
    static final class Results extends Screen {
        private final BroadcastScreen root;
        private String title;
        private List<Station> stations;
        private int page;
        Results(BroadcastScreen root,String title,List<Station> stations){
            super(root.getCarContext());
            this.root=root;this.title=title;this.stations=stations;
        }
        @Override public Template onGetTemplate(){
            if(stations==null)return new ListTemplate.Builder().setTitle(title)
                    .setHeaderAction(Action.BACK).setLoading(true).build();
            int size=limit(root), start=page*size, end=Math.min(stations.size(),start+size);
            ItemList.Builder rows=new ItemList.Builder().setNoItemsMessage("No stations yet");
            for(int i=start;i<end;i++)rows.addItem(station(root,stations.get(i)));
            ListTemplate.Builder result=new ListTemplate.Builder().setTitle(title).setHeaderAction(Action.BACK)
                    .setSingleList(rows.build());
            if(stations.size()>size){
                ActionStrip.Builder actions=new ActionStrip.Builder();
                if(page>0)actions.addAction(root.mapAction(R.drawable.west,()->{page--;invalidate();}));
                if(end<stations.size())actions.addAction(root.mapAction(R.drawable.east,()->{page++;invalidate();}));
                result.setActionStrip(actions.build());
            }
            return result.build();
        }
    }
    static void garden(BroadcastScreen root){
        Geo point=new Geo(root.selected.lat(),root.selected.lon());
        Results results=new Results(root,"Radio Garden",null);
        root.getScreenManager().push(results);
        root.forest.lookup(point).whenCompleteAsync((hits,error)->{
            if(results.getLifecycle().getCurrentState()==Lifecycle.State.DESTROYED)return;
            if(error!=null){
                results.title="Nearby · offline directory";
                hits=root.forest.nearby(point,60);
            }
            results.stations=hits;
            results.invalidate();
        },androidx.core.content.ContextCompat.getMainExecutor(root.getCarContext()));
    }
    static void search(BroadcastScreen root){
        root.getScreenManager().push(new Screen(root.getCarContext()){
            String query="";
            final SearchTemplate.SearchCallback callback=new SearchTemplate.SearchCallback(){
                @Override public void onSearchTextChanged(String text){query=text.trim();invalidate();}
                @Override public void onSearchSubmitted(String text){onSearchTextChanged(text);}
            };
            @Override public Template onGetTemplate(){
                var found=query.isEmpty()?root.forest.list("recent"):root.forest.search(query);
                ItemList.Builder items=new ItemList.Builder().setNoItemsMessage(query.isEmpty()?"Search stations or places":"No matching stations");
                int max=Math.min(found.size(),limit(root));
                for(int i=0;i<max;i++)items.addItem(station(root,found.get(i)));
                return new SearchTemplate.Builder(callback).setHeaderAction(Action.BACK)
                        .setSearchHint("Station, place or genre").setItemList(items.build()).build();
            }
        });
    }
}
