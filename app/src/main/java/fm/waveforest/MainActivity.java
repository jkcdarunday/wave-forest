package fm.waveforest;

import android.app.*;
import android.animation.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.session.*;
import androidx.media3.session.MediaController;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;

public class MainActivity extends Activity {
    Forest forest;
    boolean dark,automotive;
    static final int AUTO=0, LEFT=1, RIGHT=2;
    int driverSide=AUTO;
    LinearLayout columns;
    View controlPanel;
    int bg,card,ink,muted,accent;
    Station selected;
    Earth earth;
    TextView name,place,status,save,play,coords;
    MediaController player;
    ListenableFuture<MediaController> future;

    public void onCreate(Bundle state){
        super.onCreate(state);
        forest=(Forest)getApplication();
        automotive=getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_AUTOMOTIVE);
        if(automotive){
            java.util.concurrent.CompletableFuture.supplyAsync(()->{
                try{return DriverSeat.read(forest);}
                catch(RuntimeException|LinkageError unavailable){return AUTO;}
            }).thenAcceptAsync(side->{
                if(isDestroyed())return;
                driverSide=side;
                positionControls();
            },this::runOnUiThread);
        }
        dark=forest.prefs.getBoolean("dark",automotive || (getResources().getConfiguration().uiMode&48)==32);
        if(!dark)setTheme(android.R.style.Theme_Material_Light_NoActionBar);
        bg=dark?0xff091b20:0xffeff6f4;
        card=dark?0xff163037:0xffffffff;
        ink=dark?0xfff3fcfa:0xff102f32;
        muted=dark?0xffabcbc6:0xff436768;
        accent=dark?0xff69ecc0:0xff006956;
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        int flags=View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if(!dark)flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
        TextView loading=label("Wave Forest",24,ink);
        loading.setBackgroundColor(bg);
        setContentView(loading);
        forest.ready.whenCompleteAsync((unused,error)->{
            if(isDestroyed())return;
            if(error!=null){loading.setText("Could not load station data");return;}
            layout();
            if(state!=null && state.containsKey("zoom")){
                earth.zoom=state.getFloat("zoom");
                earth.overview=state.getBoolean("overview");
                earth.lat=state.getDouble("lat");
                earth.lon=state.getDouble("lon");
                earth.moved();
                selected=forest.stations.getOrDefault(state.getString("station"),selected);
                refresh();
            }
        },this::runOnUiThread);
    }
    protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        if(earth!=null && selected!=null){
            state.putFloat("zoom",earth.zoom);
            state.putBoolean("overview",earth.overview);
            state.putDouble("lat",earth.slide==null?earth.lat:selected.lat());
            state.putDouble("lon",earth.slide==null?earth.lon:selected.lon());
            state.putString("station",selected.id());
        }
    }
    void handleVoice(){
        if(player==null||selected==null||!"android.media.action.MEDIA_PLAY_FROM_SEARCH".equals(getIntent().getAction()))return;
        String term=getIntent().getStringExtra(android.app.SearchManager.QUERY);
        getIntent().setAction(null);
        if(term!=null&&!term.trim().isEmpty()){
            List<Station> hits=forest.search(term);
            if(hits.isEmpty()){toast("No station found");return;}
            earth.center(hits.get(0));
        }
        startSelected();
    }
    public void onStart(){
        super.onStart();
        future=new MediaController.Builder(this,new SessionToken(this,new ComponentName(this,RadioService.class)))
            .setListener(new MediaController.Listener(){
                @Override public void onExtrasChanged(MediaController source,Bundle extras){
                    if(source==player)refresh();
                }
            }).buildAsync();
        var pending=future;
        pending.addListener(()->{
            if(pending!=future)return;
            try{
                player=pending.get();
                player.addListener(new Player.Listener(){
                    public void onEvents(Player p,Player.Events events){refresh();}
                });
                refresh();
                handleVoice();
            }catch(Exception e){toast("Playback service unavailable");}
        },this::runOnUiThread);
    }
    public void onStop(){
        if(earth!=null){earth.knob.cancel();earth.cancelSlide();earth.cancelZoom();}
        MediaController.releaseFuture(future);
        future=null;
        player=null;
        super.onStop();
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    LinearLayout row(boolean vertical){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        return l;
    }
    TextView label(String text,int size,int color){
        TextView t=new TextView(this);
        t.setText(text);t.setTextColor(color);t.setTextSize(size);
        t.setGravity(Gravity.CENTER);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(dp(radius));d.setColor(color);return d;
    }
    TextView button(String text,boolean primary,Runnable action){
        TextView t=label(text,15,primary?bg:ink);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setMinHeight(dp(48));t.setPadding(dp(6),0,dp(6),0);
        StateListDrawable draw=new StateListDrawable();
        GradientDrawable focus=shape(primary?accent:card,24);
        focus.setStroke(dp(3),0xffffac36);
        draw.addState(new int[]{android.R.attr.state_focused},focus);
        draw.addState(new int[]{android.R.attr.state_pressed},shape(muted,24));
        draw.addState(new int[]{},shape(primary?accent:card,24));
        t.setBackground(draw);t.setFocusable(true);t.setOnClickListener(v->action.run());
        return t;
    }
    void grow(LinearLayout l,View v,int weight){
        boolean vertical=l.getOrientation()==LinearLayout.VERTICAL;
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(vertical?MATCH_PARENT:0,vertical?0:WRAP_CONTENT,weight);
        p.setMargins(dp(3),dp(3),dp(3),dp(3));
        l.addView(v,p);
    }
    void layout(){
        boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout root=row(!wide),header=row(false),actions=row(false),panel=row(true),controls=row(false),map=row(true);
        FrameLayout screen=new FrameLayout(this);
        screen.setBackgroundColor(bg);
        earth=new Earth();
        earth.overview=automotive;
        screen.addView(earth,MATCH_PARENT,MATCH_PARENT);
        screen.addView(root,MATCH_PARENT,MATCH_PARENT);
        int surface=dark?0xed091b20:0xedf4faf8;
        int overlay=dark?0xf0163037:0xf0ffffff;
        panel.setBackground(shape(surface,26));
        panel.setPadding(dp(7),dp(5),dp(7),dp(6));
        panel.setElevation(dp(5));
        panel.setClickable(true);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(6)+i.getSystemWindowInsetTop(),
                         dp(12)+i.getSystemWindowInsetRight(),dp(10)+i.getSystemWindowInsetBottom());
            return i;
        });
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.wave);
        LinearLayout brand=row(false);
        brand.setBackground(shape(overlay,24));
        brand.setPadding(dp(5),0,dp(14),0);
        brand.addView(logo,dp(38),dp(38));
        TextView title=label("  Wave Forest",20,ink);
        title.setGravity(Gravity.CENTER_VERTICAL);title.setTypeface(Typeface.DEFAULT_BOLD);
        brand.addView(title,WRAP_CONTENT,dp(48));
        header.addView(brand,WRAP_CONTENT,dp(48));
        grow(header,new Space(this),1);
        header.addView(button(dark?"☀  Light":"☾  Dark",false,()->{
            forest.prefs.edit().putBoolean("dark",!dark).apply();recreate();
        }),dp(90),dp(48));
        LinearLayout sidebar=row(true);
        boolean carLayout=wide && automotive;
        if(carLayout)sidebar.addView(header,MATCH_PARENT,dp(58));
        else map.addView(header,MATCH_PARENT,WRAP_CONTENT);
        // Reserve a clear targeting area while the map extends under the controls.
        Space target=new Space(this);
        grow(map,target,1);
        screen.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->{
            Rect area=new Rect();
            target.getDrawingRect(area);
            screen.offsetDescendantRectToMyCoords(target,area);
            earth.setTarget(area);
        });
        coords=label("",13,muted);
        coords.setTypeface(Typeface.MONOSPACE);
        coords.setBackground(shape(overlay,20));
        coords.setMinHeight(dp(36));
        LinearLayout scaleBar=row(false);
        TextView minus=button("−",false,()->earth.smoothZoom(.5f));
        TextView plus=button("+",false,()->earth.smoothZoom(2));
        minus.setContentDescription("Zoom out");
        plus.setContentDescription("Zoom in");
        minus.setTextSize(23);plus.setTextSize(23);
        scaleBar.addView(minus,dp(48),dp(48));
        grow(scaleBar,coords,1);
        scaleBar.addView(plus,dp(48),dp(48));
        if(!carLayout)map.addView(scaleBar,MATCH_PARENT,dp(60));
        if(wide)root.addView(map,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        else grow(root,map,1);
        grow(actions,button("Search",false,()->browse("Search stations",forest.search(""),true)),1);
        grow(actions,button("Saved",false,()->browse("Saved",forest.list("saved"),false)),1);
        grow(actions,button("More",false,this::more),1);
        panel.addView(actions,MATCH_PARENT,WRAP_CONTENT);
        status=button("",false,this::current);
        status.setTextColor(accent);
        status.setTextSize(14);
        status.setBackgroundColor(Color.TRANSPARENT);
        panel.addView(status,MATCH_PARENT,dp(48));
        name=label("",23,ink);name.setTypeface(Typeface.DEFAULT_BOLD);
        panel.addView(name,MATCH_PARENT,dp(38));
        place=label("",14,muted);panel.addView(place,MATCH_PARENT,dp(32));
        save=button("",false,()->{forest.remember("saved",selected,true);refresh();});
        grow(controls,save,10);
        play=button("Play",true,this::tune);
        grow(controls,play,11);
        grow(controls,button("Nearby",false,()->browse("Nearby stations",forest.nearby(earth.geo(),60),false)),10);
        panel.addView(controls,MATCH_PARENT,WRAP_CONTENT);
        if(carLayout){
            sidebar.addView(panel,MATCH_PARENT,WRAP_CONTENT);
            sidebar.addView(scaleBar,MATCH_PARENT,dp(60));
            int width=getResources().getConfiguration().screenWidthDp;
            root.addView(sidebar,dp(Math.min(440,Math.max(318,width*42/100))),MATCH_PARENT);
        }else if(wide)grow(root,panel,1);
        else root.addView(panel,MATCH_PARENT,WRAP_CONTENT);
        if(wide){
            columns=root;
            columns.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            controlPanel=carLayout?sidebar:panel;
            positionControls();
        }
        setContentView(screen);
        earth.center(forest.home());
        earth.requestFocus();
        handleVoice();
    }
    static final int TERRAIN=0;
    static final String[] MAPS={"Terrain","Satellite · NASA offline","Satellite · Esri World Imagery"};
    void mapPicker(){
        new AlertDialog.Builder(this).setTitle("Map style").setSingleChoiceItems(MAPS,earth.style,(dialog,index)->{
            dialog.dismiss();
            earth.style(index);
        }).show();
    }
    int automaticSide(){
        if(!automotive)return RIGHT;
        return driverSide==RIGHT?RIGHT:LEFT;
    }
    void positionControls(){
        if(columns==null)return;
        int side=forest.prefs.getInt("controlsSide",AUTO);
        int index=(side==AUTO?automaticSide():side)==LEFT?0:1;
        if(columns.indexOfChild(controlPanel)==index)return;
        columns.removeView(controlPanel);
        columns.addView(controlPanel,index);
    }
    void sidePicker(){
        String auto=automotive && driverSide!=AUTO?"Driver side":"Automatic";
        String[] choices={auto+(automaticSide()==LEFT?" (left)":" (right)"),"Left","Right"};
        new AlertDialog.Builder(this).setTitle("Landscape controls")
            .setSingleChoiceItems(choices,forest.prefs.getInt("controlsSide",AUTO),(dialog,index)->{
                forest.prefs.edit().putInt("controlsSide",index).apply();
                dialog.dismiss();
                positionControls();
                earth.requestFocus();
            }).show();
    }
    void more(){
        new AlertDialog.Builder(this).setItems(new String[]{"Radio Garden near crosshair","Recently played","Globe controls & sources",earth.overview?"Fill screen":"View whole globe","Map style","Landscape controls"},(d,i)->{
            if(i==5)sidePicker();
            if(i==4)mapPicker();
            if(i==3){
                earth.cancelZoom();
                earth.overview=!earth.overview;
                earth.invalidate();
                refresh();
            }
            if(i==0)loadGarden();
            if(i==1)browse("Recent",forest.list("recent"),false);
            if(i==2)new AlertDialog.Builder(this).setTitle("Wave Forest").setMessage(
                "Drag and release to lock onto the nearest station, or tap a dot. While playing, the audio follows the globe after it settles. Pinch to zoom. Arrow keys hop between stations. Press center to play. Use Nearby to find overlapping signals.\n\nOn Android Auto, open Globe, choose a direction or Tune here.\n\nMap © Natural Earth (public domain). Directory from Radio Browser and Radio Garden. Direct stream from Radio Paradise. Radio Garden lookup is unofficial and may be unavailable. Streams use mobile data.")
                .setPositiveButton("OK",null).show();
        }).show();
    }
    void loadGarden(){
        Geo location=earth.geo();
        toast("Looking up Radio Garden…");
        forest.lookup(location).whenCompleteAsync((hits,error)->{
            if(isDestroyed())return;
            if(error==null){
                browse("Radio Garden · "+hits.get(0).region(),hits,false);
                return;
            }
            new AlertDialog.Builder(this).setTitle("Radio Garden unavailable")
                .setMessage("Try nearby stations or visit Radio Garden in your browser.")
                .setPositiveButton("Nearby",(d,i)->browse("Nearby",forest.nearby(location,60),false))
                .setNeutralButton("Website",(d,i)->{
                    try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://radio.garden/")));}
                    catch(ActivityNotFoundException e){toast("No browser installed");}
                }).show();
        },this::runOnUiThread);
    }
    void browse(String title,List<Station> initial,boolean search){
        if(initial.isEmpty()&&!search){toast(title.equals("Saved")?"Use ☆ Save to keep a station here":"No stations yet");return;}
        LinearLayout box=row(true);
        EditText field=new EditText(this);
        field.setHint("Name, country or genre");field.setSingleLine();
        if(search)box.addView(field,MATCH_PARENT,WRAP_CONTENT);
        ListView list=new ListView(this);
        List<Station> hits=new ArrayList<>(initial);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return hits.size();}
            public Station getItem(int i){return hits.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View v,ViewGroup parent){
                Station s=hits.get(i);
                TextView t=new TextView(MainActivity.this);
                t.setPadding(dp(20),dp(10),dp(20),dp(10));t.setTextSize(16);
                t.setText(s.name()+"\n"+s.place());return t;
            }
        };
        list.setAdapter(adapter);
        box.addView(list,MATCH_PARENT,WRAP_CONTENT);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Close",null).create();
        list.setOnItemClickListener((v,item,i,id)->{
            earth.glide(hits.get(i),false);dialog.dismiss();startSelected();
        });
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){
                hits.clear();hits.addAll(forest.search(e.toString()));adapter.notifyDataSetChanged();list.setSelection(0);
            }
        });
        dialog.show();
    }
    Station playing(){
        return player==null||player.getCurrentMediaItem()==null?null:forest.stations.get(player.getCurrentMediaItem().mediaId);
    }
    void current(){if(playing()!=null)earth.glide(playing(),false);else more();}
    String recoveryStatus(){
        return player==null?"":player.getSessionExtras().getString(StreamRecovery.STATUS,"");
    }
    boolean listening(){
        return player!=null && player.getPlayWhenReady() && !StreamRecovery.FAILED.equals(recoveryStatus())
                && (player.getPlaybackState()!=Player.STATE_IDLE || !recoveryStatus().isEmpty());
    }
    void refresh(){
        if(selected==null)return;
        Station now=playing();
        boolean active=listening();
        String song=StreamTitle.line(player,selected);
        name.setText(selected.name());
        place.setText(song.isEmpty()?selected.place()+"  ·  "+selected.source():song);
        save.setText(forest.list("saved").contains(selected)?"★ Saved":"☆ Save");
        play.setText(now==selected && active?"Pause":"Play");
        status.setText(automotive?"Tilt to move  ·  Turn to zoom  ·  Press to play":"Drag to explore  ·  Pinch to zoom");
        if(now!=null){
            String state=recoveryStatus();
            if(state.isEmpty()){
                if(player.getPlayerError()!=null)state="Stream unavailable";
                else if(!active)state="Paused";
                else if(player.isPlaying())state="●  LIVE";
                else if(player.getPlaybackSuppressionReason()!=Player.PLAYBACK_SUPPRESSION_REASON_NONE)state="Interrupted";
                else state="Buffering…";
            }
            status.setText(now==selected?state:state+"  ·  "+now.name());
        }
        updateCoordinates();
    }
    void updateCoordinates(){
        coords.setText(String.format(Locale.US,"%.2f°%s   %.2f°%s    ×%.1f",Math.abs(earth.lat),earth.lat>=0?"N":"S",Math.abs(earth.lon),earth.lon>=0?"E":"W",earth.overview?earth.wholeRadius()/Math.max(1,earth.baseRadius()):earth.zoom));
    }
    void pauseLive(){
        player.pause();
    }
    void tune(){
        if(playing()==selected && listening())pauseLive();
        else startSelected();
    }
    void startSelected(){startStation(selected);}
    void startStation(Station station){
        if(player==null){toast("Player connecting");return;}
        player.setMediaItem(RadioService.radio(station));player.prepare();player.play();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(automotive && earth!=null && selected!=null && earth.hasFocus() && earth.knob.key(event))return true;
        return super.dispatchKeyEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event){
        if(earth!=null && selected!=null && (earth.hasFocus()||event.isFromSource(InputDevice.SOURCE_MOUSE))
                && earth.knob.scroll(event))return true;
        return super.dispatchGenericMotionEvent(event);
    }

    final class Earth extends View {
        double lat,lon;
        float zoom=1;
        boolean overview;
        final Globe globe=new Globe(forest);
        final GlobeKnob knob=new GlobeKnob(this);
        void lockNearest(){glide(geo().closest(forest.points),false);}
        @Override public void onWindowFocusChanged(boolean focused){
            super.onWindowFocusChanged(focused);
            if(automotive){
                if(!focused)knob.cancel();
                knob.direct(focused);
            }
        }
        @Override protected void onFocusChanged(boolean focused,int direction,Rect old){
            super.onFocusChanged(focused,direction,old);
            if(automotive)knob.direct(focused);
        }
        final ScaleGestureDetector scale;
        final GestureDetector gestures;
        Geo geo(){return new Geo(lat,lon);}
        float cx,cy;
        final Rect target=new Rect();
        void setTarget(Rect area){
            target.set(area);
            cx=area.exactCenterX();
            cy=area.exactCenterY();
            if(overview)refresh();
            invalidate();
        }
        float baseRadius(){
            return (float)Math.hypot(Math.max(cx,getWidth()-cx),Math.max(cy,getHeight()-cy))*1.05f;
        }
        float wholeRadius(){return .46f*Math.max(1,Math.min(target.width(),target.height()));}
        float radius(){return overview?wholeRadius():baseRadius()*zoom;}
        ValueAnimator slide;
        boolean dragged, multiTouch;
        void cancelSlide(){
            ValueAnimator previous=slide;
            slide=null;
            if(previous!=null)previous.cancel();
            globe.opening=0;
            invalidate();
        }
        void center(Station s){
            cancelSlide();
            selected=s;lat=s.lat();lon=s.lon();invalidate();refresh();
        }
        void moved(){
            lat=Math.max(-90,Math.min(90,lat));lon=Geo.wrap(lon);
            Station next=geo().closest(forest.points);
            if(selected!=next){selected=next;refresh();}
            else updateCoordinates();
            invalidate();
        }
        void glide(Station destination,boolean followPlayback){
            cancelSlide();
            Station source=playing();
            boolean tuneAfter=followPlayback && source!=null && source!=destination
                    && player.getPlayWhenReady() && player.getPlayerError()==null
                    && player.getPlaybackState()!=Player.STATE_ENDED;
            selected=destination;
            refresh();
            double startLat=lat,startLon=lon;
            double deltaLat=destination.lat()-lat;
            // Always cross the date line by the short route.
            double deltaLon=Geo.wrap(destination.lon()-lon);
            double degrees=Math.hypot(deltaLat,deltaLon*Math.cos(Math.toRadians(lat)));
            double distance=Math.toRadians(degrees)*radius()/getResources().getDisplayMetrics().density;
            slide=ValueAnimator.ofFloat(0,1);
            slide.setDuration((long)Math.min(650,245+20*Math.sqrt(distance)));
            slide.setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.25f,1f));
            slide.addUpdateListener(animation->{
                float t=(float)animation.getAnimatedValue();
                lat=startLat+deltaLat*t;
                lon=Geo.wrap(startLon+deltaLon*t);
                globe.opening=1-t;
                invalidate();
            });
            slide.addListener(new AnimatorListenerAdapter(){
                public void onAnimationEnd(Animator animation){
                    // A new gesture or another controller can supersede an in-flight tune.
                    if(animation!=slide)return;
                    slide=null;
                    center(destination);
                    if(tuneAfter && playing()==source && player.getPlayWhenReady()
                            && player.getPlayerError()==null)startSelected();
                }
            });
            slide.start();
        }
        ValueAnimator zoomMotion;
        float zoomGoal;
        void cancelZoom(){
            if(zoomMotion!=null)zoomMotion.cancel();
            zoomMotion=null;
        }
        void rotateZoom(float clicks){
            smoothZoom((float)Math.pow(1.16,Math.max(-5,Math.min(5,clicks))));
        }
        float minimumZoom(){
            return automotive || overview || zoom<1 ? wholeRadius()/Math.max(1,baseRadius()) : 1;
        }
        void applyScale(float next){
            float min=minimumZoom();
            overview=min<1 && next<=min*1.001f;
            zoom=overview?1:Math.max(min,Math.min(36,next));
            invalidate();
            updateCoordinates();
        }
        void smoothZoom(float factor){
            if(baseRadius()<=0 || factor<=0)return;
            float current=radius()/baseRadius();
            // Successive detents accumulate. A reversal starts at the visible scale.
            float from=zoomMotion!=null && (zoomGoal-current)*(factor-1)>0?zoomGoal:current;
            cancelZoom();
            zoomGoal=Math.max(minimumZoom(),Math.min(36,from*factor));
            if(Math.abs(zoomGoal-current)<.00001f)return;
            double ratio=Math.log(zoomGoal/current);
            zoomMotion=ValueAnimator.ofFloat(0,1);
            zoomMotion.setDuration((long)Math.min(380,210+Math.abs(ratio)*140));
            zoomMotion.setInterpolator(new android.view.animation.PathInterpolator(.25f,.55f,.25f,1));
            zoomMotion.addUpdateListener(a->applyScale((float)(current*Math.exp(ratio*(float)a.getAnimatedValue()))));
            zoomMotion.addListener(new AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(Animator animation){
                    if(animation==zoomMotion)zoomMotion=null;
                }
            });
            zoomMotion.start();
        }
        void changeZoom(float factor){
            cancelZoom();
            applyScale(radius()/baseRadius()*factor);
        }
        int style;
        boolean decoding;
        final Paint credit=new Paint(Paint.ANTI_ALIAS_FLAG);
        void style(int next){
            style=next;
            forest.prefs.edit().putInt("mapStyle",next).apply();
            if(globe.satellite!=null)globe.satellite.stop();
            globe.satellite=next==2?new Satellite(this):null;
            if(next==0)globe.marble=null;
            if(next!=0 && globe.marble==null && !decoding){
                decoding=true;
                forest.io.execute(()->{
                    Bitmap result=Satellite.offline(forest);
                    post(()->{
                        decoding=false;
                        if(style==0 || isDestroyed())return;
                        if(result==null){style(0);toast("Satellite image unavailable");return;}
                        globe.marble=result;
                        invalidate();
                    });
                });
            }
            invalidate();
        }
        @Override protected void onDetachedFromWindow(){
            if(globe.satellite!=null)globe.satellite.stop();
            super.onDetachedFromWindow();
        }
        void attribution(Canvas canvas){
            Satellite.attribution(canvas,credit,target,style,getResources().getDisplayMetrics().density,
                    columns!=null && columns.indexOfChild(controlPanel)==0);
        }
        Earth(){
            super(MainActivity.this);
            style(forest.prefs.getInt("mapStyle",TERRAIN));
            setContentDescription("Station globe. Use arrows to move and center to tune.");
            setFocusable(true);setFocusableInTouchMode(true);
            if(automotive)setFocusedByDefault(true);
            if(automotive)getViewTreeObserver().addOnTouchModeChangeListener(touch->{
                if(touch)knob.direct(false);
                else if(hasFocus())post(()->knob.direct(true));
            });
            scale=new ScaleGestureDetector(getContext(),new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                public boolean onScale(ScaleGestureDetector d){
                    changeZoom(d.getScaleFactor());return true;
                }
            });
            // Handle quick zoom once, without the platform scale detector also scaling it.
            if(!automotive)scale.setQuickScaleEnabled(false);
            gestures=new GestureDetector(getContext(),new GestureDetector.SimpleOnGestureListener(){
                public boolean onDown(MotionEvent e){return true;}
                public boolean onScroll(MotionEvent a,MotionEvent b,float x,float y){
                    if(!multiTouch&&!scale.isInProgress()&&b.getPointerCount()==1){
                        dragged=true;
                        globe.opening=1;
                        lon+=Math.toDegrees(x/radius())/Math.max(.15,Math.cos(Math.toRadians(lat)));
                        lat-=Math.toDegrees(y/radius());moved();
                    }
                    return true;
                }
                final int slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
                float startY,lastY;
                boolean swiping;
                @Override public boolean onDoubleTapEvent(MotionEvent e){
                    if(automotive || multiTouch)return false;
                    switch(e.getActionMasked()){
                        case MotionEvent.ACTION_DOWN -> {
                            startY=lastY=e.getY();
                            swiping=false;
                        }
                        case MotionEvent.ACTION_MOVE -> {
                            if(!swiping && Math.abs(e.getY()-startY)<=slop)return true;
                            swiping=true;
                            float delta=e.getY()-lastY;
                            lastY=e.getY();
                            changeZoom((float)Math.pow(2,delta/dp(120)));
                        }
                        case MotionEvent.ACTION_UP -> {
                            if(!swiping)smoothZoom(2);
                        }
                    }
                    return true;
                }
                @Override public boolean onSingleTapUp(MotionEvent e){
                    return automotive && selectTap(e);
                }
                @Override public boolean onSingleTapConfirmed(MotionEvent e){
                    return !automotive && isAttachedToWindow() && selectTap(e);
                }
                private boolean selectTap(MotionEvent e){
                    if(multiTouch||dragged)return false;
                    double x=(e.getX()-cx)/radius(), y=(cy-e.getY())/radius();
                    if(x*x+y*y>1)return false;
                    Geo g=geo();
                    double z=Math.sqrt(1-x*x-y*y);
                    double tapLat=Math.toDegrees(Math.asin(Math.max(-1,Math.min(1,y*g.north.z()+z*g.front.z()))));
                    double tapLon=Math.toDegrees(Math.atan2(x*g.east.y()+y*g.north.y()+z*g.front.y(),x*g.east.x()+y*g.north.x()+z*g.front.x()));
                    glide(new Geo(tapLat,tapLon).closest(forest.points),!automotive);return true;
                }
            });
            if(automotive)gestures.setOnDoubleTapListener(null);
        }
        public boolean performClick(){
            super.performClick();
            tune();
            return true;
        }
        public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                knob.cancel();
                cancelZoom();
                requestFocus();
                dragged=multiTouch=false;
                if(slide!=null){cancelSlide();moved();}
            }
            if(action==MotionEvent.ACTION_POINTER_DOWN)multiTouch=true;
            scale.onTouchEvent(e);
            gestures.onTouchEvent(e);
            if(action==MotionEvent.ACTION_UP && dragged && !multiTouch)glide(selected,!automotive);
            if(action==MotionEvent.ACTION_CANCEL || (action==MotionEvent.ACTION_UP && multiTouch)){
                globe.opening=0;
                invalidate();
            }
            return true;
        }
        public boolean onKeyDown(int key,KeyEvent e){
            int index=switch(key){
                case KeyEvent.KEYCODE_DPAD_UP->0;
                case KeyEvent.KEYCODE_DPAD_RIGHT->1;
                case KeyEvent.KEYCODE_DPAD_DOWN->2;
                case KeyEvent.KEYCODE_DPAD_LEFT->3;
                default->-1;
            };
            if(index>=0){
                Geo origin=slide==null?geo():new Geo(selected.lat(),selected.lon());
                Station next=origin.directions(forest.points,overview?5:0)[index];
                if(next!=null)glide(next,!automotive);
                return true;
            }
            if(key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_CENTER){
                if(e.getRepeatCount()==0)performClick();return true;
            }
            return super.onKeyDown(key,e);
        }
        protected void onDraw(Canvas c){
            c.save();c.translate(cx,cy);
            float mapScale=radius()/wholeRadius();
            globe.labelArea.set(target);
            globe.labelArea.offset(-Math.round(cx),-Math.round(cy));
            globe.draw(c,geo(),radius(),dark,true,mapScale);c.restore();
            if(style!=0 && !target.isEmpty())attribution(c);
        }
    }
}
