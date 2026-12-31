package local.suixing.flhelper;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;
import java.util.*;

final class MacroRunner {
    static final String CHANNEL="local_reminders";
    private final AppWatchService service;
    private final Handler queue=new Handler(Looper.getMainLooper());
    private final ArrayList<Binding> bindings=new ArrayList<>();
    private int level=-1,plugged=-1;
    private boolean subscribed;
    private final TaskPlayer player;
    private final class Binding {
        final Macro macro;
        final Foreground front=new Foreground();
        final Runnable exit;
        long lastDay=-1;
        Binding(Macro macro){
            this.macro=macro;
            exit=()->{if(!front.inside())fire(macro);};
        }
    }
    MacroRunner(AppWatchService service){
        this.service=service;player=new TaskPlayer(service,service::actionResult);
    }
    void runOnce(Macro m){player.play(m);}
    void stopTasks(){player.cancel();}
    void close(){
        queue.removeCallbacksAndMessages(null);player.cancel();
        bindings.clear();
        if(subscribed){service.unregisterReceiver(devices);subscribed=false;}
        level=-1;plugged=-1;
    }
    void reload(){
        close();
        boolean clock=false,unlock=false,battery=false;
        for(Macro m:MacroStore.load(service)){
            if(!m.enabled || !m.automatic())continue;
            bindings.add(new Binding(m));
            clock|=m.has(Macro.Trigger.TIME);
            unlock|=m.has(Macro.Trigger.UNLOCK);
            battery|=m.power!=Macro.Power.ANY || m.level() ||
                m.has(Macro.Trigger.PLUG) || m.has(Macro.Trigger.UNPLUG);
        }
        if(!clock && !unlock && !battery)return;
        IntentFilter f=new IntentFilter();
        if(clock)f.addAction(Intent.ACTION_TIME_TICK);
        if(unlock)f.addAction(Intent.ACTION_USER_PRESENT);
        if(battery)f.addAction(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky=Build.VERSION.SDK_INT>=33 ?
            service.registerReceiver(devices,f,Context.RECEIVER_NOT_EXPORTED):service.registerReceiver(devices,f);
        subscribed=true;
        if(sticky!=null && Intent.ACTION_BATTERY_CHANGED.equals(sticky.getAction()))sample(sticky,false);
    }
    boolean hasApps(){
        for(Binding b:bindings)if(b.macro.app())return true;
        return false;
    }
    void onWindow(AccessibilityEvent event){
        for(Binding b:bindings){
            Macro m=b.macro;
            if(!m.app() || !service.route(event,b.front,m.apps))continue;
            queue.removeCallbacks(b.exit);
            if(b.front.inside()){
                if(m.has(Macro.Trigger.ENTER))fire(m);
            }else if(m.has(Macro.Trigger.LEAVE))queue.postDelayed(b.exit,500);
        }
    }
    private void sample(Intent i,boolean run){
        int scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,0);
        int raw=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
        int power=i.getIntExtra(BatteryManager.EXTRA_PLUGGED,-1);
        int oldLevel=level,oldPower=plugged;
        level=(scale>0 && raw>=0)?Math.round(100f*raw/scale):-1;
        plugged=(power<0)?-1:(power==0?0:1);
        if(run)for(Binding b:bindings)if(b.macro.battery(oldLevel,level,oldPower,plugged))fire(b.macro);
    }
    private final BroadcastReceiver devices=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            if(!subscribed)return;
            String action=i.getAction();
            if(Intent.ACTION_BATTERY_CHANGED.equals(action)){sample(i,!isInitialStickyBroadcast());return;}
            Calendar now=Calendar.getInstance();
            long day=now.get(Calendar.YEAR)*400L+now.get(Calendar.DAY_OF_YEAR);
            for(Binding b:bindings){
                Macro m=b.macro;
                if(Intent.ACTION_USER_PRESENT.equals(action) && m.has(Macro.Trigger.UNLOCK))fire(m);
                if(Intent.ACTION_TIME_TICK.equals(action) && m.has(Macro.Trigger.TIME) &&
                    b.lastDay!=day && m.minute==minutes(now)){b.lastDay=day;fire(m);}
            }
        }
    };
    static int minutes(Calendar c){return c.get(Calendar.HOUR_OF_DAY)*60+c.get(Calendar.MINUTE);}
    private void fire(Macro m){
        Calendar now=Calendar.getInstance();
        if(!m.matches(now.get(Calendar.DAY_OF_WEEK),minutes(now),plugged,MacroStore.variables(service)))return;
        player.play(m);
    }
}
