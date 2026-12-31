package local.suixing.flhelper;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import android.widget.Toast;
import java.util.*;
import java.util.function.Consumer;

final class TaskPlayer {
    private final Context context;
    private final Handler queue=new Handler(Looper.getMainLooper());
    private final Set<String> running=new HashSet<>();
    private final Consumer<String> status;
    private static long lastLaunch=-10000;
    TaskPlayer(Context c,Consumer<String> listener){context=c;status=listener;}
    void cancel(){queue.removeCallbacksAndMessages(null);running.clear();}
    boolean busy(){return !running.isEmpty();}
    void play(Macro m){
        String problem=m.problem();
        if(problem!=null){status.accept(problem);return;}
        if(!running.add(m.id)){status.accept("上次任务仍在执行，已跳过重复触发");return;}
        new Job(m).run();
    }
    private final class Job implements Runnable {
        final Macro.Cursor cursor;
        final Macro macro;
        int count;
        String note="";
        Job(Macro m){cursor=new Macro.Cursor(m);macro=m;}
        @Override public void run(){
            if(!running.contains(macro.id))return;
            try{
                Map<String,String> vars=MacroStore.variables(context);
                vars.put("规则",macro.title);
                int battery=context.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                vars.put("电量",battery<0 || battery>100?"未知":String.valueOf(battery));
                vars.put("时间",Macro.time(MacroRunner.minutes(Calendar.getInstance())));
                Macro.Step s;
                while((s=cursor.next(vars))!=null){
                    count++;
                    switch(s.op){
                        case WAIT:
                            status.accept("第 "+cursor.index+" 步 · 等待 "+s.a+" 秒");
                            queue.postDelayed(this,1000L*Integer.parseInt(s.a));return;
                        case SET:case ADD:MacroStore.set(context,s.a,s.b);break;
                        case OPEN:open(s.a);break;
                        case VOLUME:volume(Integer.parseInt(s.a));break;
                        case TOAST:if(awake())Toast.makeText(context,s.a,Toast.LENGTH_LONG).show();else note="锁屏已跳过短提示";break;
                        case NOTICE:sendNotice(macro,s.a,cursor.index);break;
                        default:break;
                    }
                }
                running.remove(macro.id);
                status.accept("已执行 "+count+" 步"+(note.isEmpty()?"":" · "+note));
            }catch(RuntimeException e){
                running.remove(macro.id);
                String msg=e instanceof IllegalArgumentException && !(e instanceof NumberFormatException)?e.getMessage():null;
                status.accept("第 "+cursor.index+" 步停止 · "+(msg!=null && msg.length()<=55?msg:"请检查动作参数或系统权限"));
            }
        }
        void open(String pkg){
            if(!awake()){note="锁屏已跳过打开应用";return;}
            long now=SystemClock.elapsedRealtime();
            if(now-lastLaunch<6000){note="已阻止 6 秒内连续跳转";return;}
            Intent i=context.getPackageManager().getLaunchIntentForPackage(pkg);
            if(i==null || pkg.equals(context.getPackageName()))throw new IllegalArgumentException("目标应用不可用");
            lastLaunch=now;
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            note="已请求打开应用";
        }
        void volume(int percent){
            AudioManager a=context.getSystemService(AudioManager.class);
            if(a.isVolumeFixed()){note="设备音量固定";return;}
            int stream=AudioManager.STREAM_MUSIC;
            int target=Math.round(percent*a.getStreamMaxVolume(stream)/100f);
            a.setStreamVolume(stream,target,0);
            if(a.getStreamVolume(stream)!=target)note="系统限制了音量";
        }
        void sendNotice(Macro m,String text,int step){
            NotificationManager n=context.getSystemService(NotificationManager.class);
            String ch=MacroRunner.CHANNEL;
            n.createNotificationChannel(new NotificationChannel(ch,"自动化提醒",NotificationManager.IMPORTANCE_DEFAULT));
            if(n.areNotificationsEnabled() && n.getNotificationChannel(ch).getImportance()!=NotificationManager.IMPORTANCE_NONE){
                PendingIntent show=PendingIntent.getActivity(context,5,new Intent(context,MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
                n.notify(m.id,step,new Notification.Builder(context,ch).setSmallIcon(R.drawable.ic_status)
                    .setContentTitle(m.title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(show).setAutoCancel(true).build());
            }else if(awake()){
                Toast.makeText(context,text,Toast.LENGTH_LONG).show();note="通知未开启，已用短提示";
            }else note="通知未开启";
        }
    }
    private boolean awake(){
        return context.getSystemService(PowerManager.class).isInteractive() &&
            !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
}
