package local.suixing.flhelper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import java.util.*;

// Bound solely by Android after the user enables this service. All callbacks run on main.
public final class AppWatchService extends AccessibilityService {
    private static final String CH="local_switch";
    private static final int ID=39;
    private static AppWatchService bound;
    static boolean connected(){return bound!=null;}
    static boolean running(){return bound!=null && bound.active;}
    static String state(){return bound==null?"请先在系统中启用随行开关":bound.message;}
    static boolean begin(){return bound!=null && bound.startWatching();}
    static void pause(){if(bound!=null)bound.stopWatching();}
    static void syncSettings(){
        if(bound==null || !bound.active)return;
        bound.group=Bridge.chosen(bound);
        Rules.Delay newDelay=Bridge.exitDelay(bound);
        if(bound.rules.delay!=newDelay){
            bound.rules.delay=newDelay;
            // Recalculate the remaining wait from the original departure.
            if(bound.seen && !bound.front.inside())bound.evaluate();
        }
        bound.notifyStatus();
    }

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Foreground front=new Foreground();
    private final Rules rules=new Rules();
    private final Runnable recheck=this::evaluate;
    private boolean active=false,registered=false,seen=false;
    private int retries;
    private String message="已就绪，点下方按钮开始";
    private String keyboard;
    private Set<String> group=Collections.emptySet();
    private NotificationManager notices;
    private PowerManager power;
    private KeyguardManager lock;
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            handler.removeCallbacks(recheck);
            if(active && seen && !Intent.ACTION_SCREEN_OFF.equals(i.getAction()))
                handler.postDelayed(recheck,350);
        }
    };
    private boolean interactive(){return power.isInteractive() && !lock.isKeyguardLocked();}
    private boolean subscribe(boolean enabled){
        try {
            AccessibilityServiceInfo info=getServiceInfo();
            if(info==null)return false;
            info.eventTypes=enabled?AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:0;
            setServiceInfo(info);
            return true;
        } catch(RuntimeException ignored){return false;}
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        power=getSystemService(PowerManager.class);
        lock=getSystemService(KeyguardManager.class);
        notices=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CH,"自动开关状态",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);channel.setSound(null,null);notices.createNotificationChannel(channel);
        if(!registered){
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_USER_PRESENT);
            if(Build.VERSION.SDK_INT>=33) registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screen,filter);
            registered=true;
        }
        bound=this;
        // Being granted access is not consent to starting an automation.
        if(!active){subscribe(false);notices.cancel(ID);}
    }
    private boolean startWatching(){
        if(active)return true;
        group=Bridge.chosen(this);
        rules.delay=Bridge.exitDelay(this);
        if(group.isEmpty() || !Bridge.supported(this) || !subscribe(true))return false;
        // An input-method window is not an app switch. Keep only its package name.
        keyboard=null;
        try {
            String ime=Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);
            ComponentName component=ime==null?null:ComponentName.unflattenFromString(ime);
            if(component!=null)keyboard=component.getPackageName();
        }catch(RuntimeException ignored){}
        front.reset();seen=false;retries=0;
        active=true;message="等待打开所选应用";notifyStatus();
        return true;
    }
    private void stopWatching(){
        if(!active)return;
        active=false;handler.removeCallbacks(recheck);
        boolean pending=rules.mode==Rules.Mode.WAITING;
        boolean stop=rules.pause(Bridge.vpn(this))==Rules.Cmd.STOP;
        if(stop)Bridge.dispatch(this,false);
        subscribe(false);
        group=Collections.emptySet();keyboard=null;front.reset();seen=false;
        message=pending?"已暂停，连接仍在建立时请手动检查 VPN":stop?"已暂停，已请求断开自动连接":"已暂停";
        notices.cancel(ID);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(!active || event==null || event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || !interactive())return;
        // No text, source node, class name, window title, screenshots or saved events.
        CharSequence pkg=event.getPackageName();
        if(pkg==null || !front.accept(pkg.toString(),keyboard,group,SystemClock.elapsedRealtime()))return;
        seen=true;retries=0;
        evaluate();
    }
    @Override public void onInterrupt(){ /* no spoken, visual, or haptic feedback */ }

    private void evaluate(){
        handler.removeCallbacks(recheck);
        if(!active || !seen || !interactive())return;
        long now=SystemClock.elapsedRealtime();
        boolean selected=front.inside();
        if(!selected && rules.mode==Rules.Mode.IDLE)return;
        long vpn=Bridge.vpn(this);
        if(vpn==Rules.UNKNOWN){
            status("无法确认 VPN 状态，本次暂不操作");
            if(++retries<=5)handler.postDelayed(recheck,850);
            return;
        }
        retries=0;
        Rules.Cmd cmd=rules.update(selected,vpn,now);
        if(cmd!=Rules.Cmd.NONE){
            front.sentControl(now);
            if(!Bridge.dispatch(this,cmd==Rules.Cmd.START))rules.failed();
        }
        status(label(rules.mode,selected));
        long delay=rules.nextCheckMs(now);
        if(delay>0)handler.postDelayed(recheck,delay);
    }
    private String label(Rules.Mode mode,boolean selected){
        switch(mode){
            case WAITING:return "已请求 FlClash 连接，正在确认";
            case AUTO:return selected?"已自动连接，切换到其他所选应用会保持连接":"已离开，"+rules.delay.label+"内切回可保持连接";
            case EXISTING:return "已检测到原有 VPN，不接管该连接";
            case STOPPING:return "已请求断开，正在确认";
            case UNCONFIRMED:return "未确认连接，请检查后台弹出权限和 VPN 模式";
            case CHANGED:return "VPN 已手动更改，本次不再切换";
            case FAILED:return "没有确认切换成功，请检查 FlClash";
            default:return "等待打开所选应用";
        }
    }
    private void status(String s){
        if(message.equals(s))return;
        message=s;notifyStatus();
    }
    private void notifyStatus(){
        if(!active || !notices.areNotificationsEnabled())return;
        try {
            int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
            PendingIntent settings=PendingIntent.getActivity(this,2,new Intent(this,MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
            PendingIntent stop=PendingIntent.getBroadcast(this,3,new Intent(this,PauseReceiver.class),flags);
            Notification n=new Notification.Builder(this,CH).setSmallIcon(R.drawable.ic_status)
                    .setContentTitle("随行开关运行中").setContentText(message).setOnlyAlertOnce(true)
                    .setOngoing(true).setShowWhen(false).setContentIntent(settings)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"暂停",stop).build()).build();
            notices.notify(ID,n);
        }catch(RuntimeException ignored){}
    }
    public static final class PauseReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context c,Intent i){AppWatchService.pause();}
    }
    private void detach(){
        if(bound==this)bound=null;
        active=false;seen=false;handler.removeCallbacks(recheck);
        front.reset();rules.pause(Rules.UNKNOWN);keyboard=null;group=Collections.emptySet();
        if(registered){unregisterReceiver(screen);registered=false;}
        if(notices!=null)notices.cancel(ID);
    }
    @Override public boolean onUnbind(Intent intent){detach();return super.onUnbind(intent);}
    @Override public void onDestroy(){detach();super.onDestroy();}
}
