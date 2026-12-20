package fm.waveforest;

import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import static android.view.KeyEvent.*;

/** Controls for the parked Automotive globe. The media host owns input in Android Auto. */
final class GlobeKnob {
    private final MainActivity.Earth earth;
    private int direction;
    private long previous, started;
    private boolean held;
    private final Runnable settle;
    private final Runnable tick=this::advance;
    private boolean navigating;

    GlobeKnob(MainActivity.Earth earth){
        this.earth=earth;
        settle=()->earth.lockNearest();
    }

    // Automotive RotaryService's advanced DirectManipulationHelper protocol.
    // Rotation and nudges go to the globe only while it owns focus.
    void direct(boolean enable){
        if(enable && (!earth.hasWindowFocus()||!earth.hasFocus()||earth.isInTouchMode()))return;
        AccessibilityManager manager=earth.getContext().getSystemService(AccessibilityManager.class);
        if(manager!=null && manager.isEnabled()){
            AccessibilityEvent request=AccessibilityEvent.obtain(enable?
                AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED:
                AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
            request.setClassName("com.android.car.ui.utils.DIRECT_MANIPULATION");
            request.setSource(earth);
            manager.sendAccessibilityEvent(request);
        }
        navigating=enable;
    }
    boolean scroll(MotionEvent event){
        if(event.getActionMasked()!=MotionEvent.ACTION_SCROLL)return false;
        float clicks=event.getAxisValue(MotionEvent.AXIS_SCROLL);
        if(clicks==0)clicks=event.getAxisValue(MotionEvent.AXIS_VSCROLL);
        if(clicks==0)clicks=event.getAxisValue(MotionEvent.AXIS_HSCROLL);
        if(!Float.isFinite(clicks)||clicks==0)return false;
        earth.rotateZoom(clicks);
        return true;
    }
    boolean key(KeyEvent event){
        int key=event.getKeyCode();
        boolean down=event.getAction()==ACTION_DOWN;
        if(key==KEYCODE_BACK && navigating){
            if(!down){cancel();direct(false);}
            return true;
        }
        if(key==KEYCODE_DPAD_CENTER||key==KEYCODE_ENTER){
            if(down && event.getRepeatCount()==0){
                direct(true);
                if(direction!=0){cancel();settle.run();}
                earth.performClick();
            }
            return true;
        }
        if(key<KEYCODE_DPAD_UP || key>KEYCODE_DPAD_RIGHT)return false;
        if(down){
            if(held && direction==key)return true;
            cancel();
            earth.cancelSlide();
            earth.globe.opening=1;
            direction=key;
            held=true;
            started=previous=SystemClock.uptimeMillis();
            earth.postOnAnimation(tick);
        }else if(direction==key)held=false;
        return true;
    }
    private void advance(){
        long now=SystemClock.uptimeMillis();
        // Even an instantaneous nudge moves for a short, visible interval.
        long until=held?now:Math.min(now,started+125);
        long dt=Math.min(64,Math.max(0,until-previous));
        previous=until;
        double speed=Math.min(1.8, .85+(now-started)/1000d);
        double step=Math.toDegrees(speed*dt/1000*earth.wholeRadius()/earth.radius());
        switch(direction){
            case KEYCODE_DPAD_UP -> earth.lat+=step;
            case KEYCODE_DPAD_DOWN -> earth.lat-=step;
            case KEYCODE_DPAD_RIGHT -> earth.lon+=step/Math.max(.15,Math.cos(Math.toRadians(earth.lat)));
            case KEYCODE_DPAD_LEFT -> earth.lon-=step/Math.max(.15,Math.cos(Math.toRadians(earth.lat)));
            default -> {return;}
        }
        earth.moved();
        if(held || now-started<125)earth.postOnAnimation(tick);
        else {
            direction=0;
            earth.postDelayed(settle,170);
        }
    }
    void cancel(){
        earth.removeCallbacks(tick);
        earth.removeCallbacks(settle);
        direction=0;
        held=false;
        earth.globe.opening=0;
    }
}
