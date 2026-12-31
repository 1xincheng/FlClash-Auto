package local.suixing.flhelper;
import java.util.Arrays;
import static local.suixing.flhelper.Rules.Cmd.*;

public final class RuleTest {
    static int checks;
    static void yes(boolean ok,String msg){
        checks++;
        if(!ok)throw new AssertionError(msg);
    }
    static void test(Rules r,boolean selected,long vpn,long now,Rules.Cmd expected){
        Rules.Cmd actual=r.update(selected,vpn,now);
        yes(actual==expected,"expected "+expected+" but got "+actual+" at "+now+", mode "+r.mode);
    }
    // The OS adapter is replaced by a small fixture. These are constructed
    // event sequences, not logs captured from any user's phone.
    static final String YT="com.google.android.youtube", X="com.twitter.android",
        HOME="com.miui.home", WECHAT="com.tencent.mm", KEYBOARD="com.example.keyboard";
    static final class Fixture implements Foreground.Pages {
        final Foreground front=new Foreground();
        final java.util.Set<String> group=new java.util.HashSet<>(Arrays.asList(Foreground.INITIAL));
        final Rules rules=new Rules();
        int checksForPage;
        @Override public boolean registered(String pkg,String page){
            checksForPage++;
            return page.equals(pkg+".MainActivity") || page.equals(pkg+".PlaybackActivity")
                || page.equals(HOME+".launcher.Launcher") || page.equals(Foreground.QUICK);
        }
        @Override public boolean launchable(String pkg){
            return pkg.equals(WECHAT) || pkg.equals(Foreground.FL) || group.contains(pkg);
        }
        boolean event(String pkg,String page,boolean pane){
            return front.accept(pkg,page,pane,KEYBOARD,HOME,group,this,false,-1,100L);
        }
        boolean open(String pkg){return event(pkg,pkg+".MainActivity",false);}
        void noChange(String pkg,String page,boolean pane){
            boolean prior=front.inside();
            yes(!event(pkg,page,pane),"false transition: "+pkg+" / "+page);
            yes(front.inside()==prior,"ignored event changed state");
        }
        void tick(long vpn,long time,Rules.Cmd expected){
            test(rules,front.inside(),vpn,time,expected);
        }
    }
    static void testAppTriggers(){
        Fixture f=new Fixture();
        yes(!f.front.inside(),"cold start");
        f.noChange(null,null,false);
        f.noChange(YT,null,false);
        f.noChange(YT,"android.widget.FrameLayout",false);
        f.noChange(YT,YT+".MainActivity",true);
        f.noChange(YT,"org.chromium.dialog.CustomView",false);
        f.noChange(WECHAT,WECHAT+".MainActivity",false);
        for(String p:Foreground.INITIAL){
            yes(f.open(p) && f.front.inside(),"missed selected app "+p);
            yes(f.event(HOME,HOME+".launcher.Launcher",false) && !f.front.inside(),"missed home");
        }
        yes(f.open(YT),"YouTube opened");
        f.tick(0,0,START); f.tick(123,350,NONE);
        int before=f.checksForPage;
        f.noChange(YT,YT+".PlaybackActivity",false);
        f.noChange(YT,YT+".MainActivity",false);
        f.noChange(X,X+".MainActivity",false);
        yes(f.checksForPage==before,"same group should require no page lookup");
        for(String pkg:new String[]{null,"","android","com.android.systemui","com.android.vpndialogs",
                "com.android.permissioncontroller","com.google.android.permissioncontroller",KEYBOARD}){
            f.noChange(pkg,pkg+".MainActivity",false);
        }
        f.noChange(Foreground.FL,Foreground.QUICK,false);
        f.noChange(Foreground.FL,".QuickActionActivity",false);
        f.noChange("com.miui.securitycenter","android.widget.FrameLayout",false);
        f.noChange("com.miui.screenrecorder","android.widget.FrameLayout",true);
        f.noChange(WECHAT,WECHAT+".MainActivity",true);
        f.noChange(WECHAT,"android.app.AlertDialog",false);
        f.noChange(WECHAT,"org.example.InAppOverlay",false);
        f.noChange("com.example.background","com.example.background.MainActivity",false);
        f.tick(123,10000,NONE);
        yes(f.rules.nextCheckMs(10000)==-1,"false exit timer during playback");
        yes(f.open(WECHAT),"real switch to non-selected app");
        f.tick(123,12000,NONE);
        f.noChange(YT,"android.widget.FrameLayout",false);
        f.tick(123,12499,NONE);
        yes(f.open(X),"return before deadline");
        f.tick(123,12499,NONE);
        f.tick(123,12500,NONE);
        yes(f.event(HOME,HOME+".launcher.Launcher",false),"back home");
        f.tick(123,19000,NONE);
        f.noChange(Foreground.FL,Foreground.QUICK,false);
        f.tick(123,19499,NONE); f.tick(123,19500,STOP); f.tick(0,19850,NONE);
        yes(f.rules.nextCheckMs(19850)==-1,"stop should settle");
        yes(f.event(YT,"android.app.Activity",false),"generic selected Activity");
        yes(f.open(Foreground.FL),"real FlClash UI must be distinguishable from its command");
        yes(f.open(YT),"reopen");
        f.group.add(HOME);
        yes(f.event(HOME,"android.app.Activity",false) && !f.front.inside(),"home always exits");
        yes(f.open(X),"X reopened");
        f.front.reset();yes(!f.front.inside(),"reset must forget membership");
        // Each delay must tolerate a long overlay, return exactly once on a real
        // app switch and never stop a VPN that predated the automation.
        for(Rules.Delay delay:Rules.Delay.values()){
            for(long existing:new long[]{0,123,Rules.FOREIGN}){
                f=new Fixture();f.rules.delay=delay;
                yes(f.open(YT),"start video");
                f.tick(existing,0,existing==0?START:NONE);
                long vpn=existing==0?123:existing;
                f.tick(vpn,350,NONE);
                f.noChange("com.miui.securitycenter","android.view.View",false);
                f.noChange(Foreground.FL,Foreground.QUICK,false);
                f.noChange(HOME,"android.app.Dialog",false);
                f.tick(vpn,12000,NONE);
                yes(f.open(WECHAT),"leave video");
                f.tick(vpn,13000,NONE);
                f.tick(vpn,13000+delay.ms-1,NONE);
                f.tick(vpn,13000+delay.ms,existing==0?STOP:NONE);
                f.tick(vpn,13001+delay.ms,NONE);
            }
        }
    }
    static void testLauncherAndPip(){
        String[][] exits={{HOME,HOME+".launcher.Launcher"},{HOME,"android.widget.FrameLayout"},
            {HOME,null},{HOME,HOME+".launcher.Wrapper"},{WECHAT,"android.app.Activity"},
            {WECHAT,"android.widget.FrameLayout"},{WECHAT,WECHAT+".MainActivity"}};
        for(String[] e:exits){
            Fixture f=new Fixture();yes(f.open(YT),"open before exit");
            f.tick(0,0,START);f.tick(123,350,NONE);
            yes(f.event(e[0],e[1],false),"missed exit "+Arrays.toString(e));
            f.tick(123,1000,NONE);
            f.noChange(HOME,"android.widget.FrameLayout",false);
            f.tick(123,1499,NONE);f.tick(123,1500,STOP);f.tick(0,1850,NONE);
        }
        Fixture f=new Fixture();
        yes(f.open(YT) && f.event(HOME,HOME+".launcher.Launcher",true),"launcher pane");
        yes(f.front.atHome(),"home state");
        yes(f.open(YT) && f.front.homeFocus(HOME,null,3000),"MIUI fallback without resolver");
        yes(!f.front.homeFocus(HOME,HOME,3001),"repeated home focus");
        yes(f.open(YT) && !f.front.homeFocus("android", "android",3002),"chooser must not count as home");
        f=new Fixture();
        yes(f.front.accept(YT,YT+".PlaybackActivity",false,KEYBOARD,HOME,f.group,f,true,17,0),"video");
        f.tick(0,0,START);f.tick(123,350,NONE);
        yes(f.front.homeFocus(HOME,HOME,1000),"home focus");f.tick(123,1000,NONE);
        yes(!f.front.accept(YT,YT+".PlaybackActivity",false,KEYBOARD,HOME,f.group,f,false,17,1200),"PiP replay re-entered");
        f.tick(123,1499,NONE);
        yes(f.front.accept(YT,YT+".PlaybackActivity",false,KEYBOARD,HOME,f.group,f,true,17,1499),"real return");
        f.tick(123,1499,NONE);f.tick(123,1500,NONE);
        yes(f.front.homeFocus(HOME,HOME,2000),"second departure");f.tick(123,2000,NONE);
        yes(!f.front.accept(YT,YT+".PlaybackActivity",false,KEYBOARD,HOME,f.group,f,false,17,2300),"old window after close");
        f.tick(123,2500,STOP);f.tick(0,2850,NONE);
        yes(!f.front.accept(YT,YT+".PlaybackActivity",false,KEYBOARD,HOME,f.group,f,false,17,2900),"PiP reconnected VPN");
        yes(f.front.accept(X,X+".MainActivity",false,KEYBOARD,HOME,f.group,f,false,24,2901),"other selected app");
    }
    public static void main(String[] args){
        long mine=123,other=456;
        Rules r=new Rules();
        yes(r.delay.ms==500,"default must be 0.5 seconds");
        yes(Rules.Delay.fromMs(-1)==Rules.Delay.DEFAULT,"invalid preset fallback");
        yes(Rules.Delay.fromMs(0)==Rules.Delay.DEFAULT,"no zero delay");
        // Replay 1.1.0 timing when the user selects the old two-second option.
        r.delay=Rules.Delay.TWO;
        test(r,false,0,0,NONE);
        test(r,true,0,10,START);       // X foreground
        test(r,true,0,500,NONE);       // starting
        test(r,true,mine,990,NONE);
        yes(r.mode==Rules.Mode.AUTO,"did not confirm");
        test(r,true,mine,1200,NONE);   // X to YouTube
        test(r,true,mine,1700,NONE);   // YouTube to Play Store
        test(r,false,mine,2020,NONE);  // launcher flicker
        test(r,true,mine,2250,NONE);
        test(r,false,mine,3000,NONE);  // real exit
        test(r,false,mine,4999,NONE);yes(r.nextCheckMs(4999)==1,"final millisecond");
        test(r,false,mine,5000,STOP);  // exactly one stop
        test(r,false,mine,5300,NONE);
        test(r,false,0,5700,NONE);
        test(r,true,0,6300,START);
        // Manual VPN or a different provider must not be stopped.
        for(long installed:new long[]{mine,Rules.FOREIGN}){
            r=new Rules();
            test(r,true,installed,0,NONE);
            test(r,true,installed,500,NONE);
            test(r,false,installed,2000,NONE);
            test(r,false,installed,4000,NONE);
            yes(r.pause(installed)==NONE,"manual VPN stopped");
        }
        // Leave before a slow connection finishes.
        r=new Rules();
        test(r,true,0,0,START);test(r,false,0,500,NONE);
        test(r,false,0,1900,NONE);test(r,false,mine,2800,STOP);
        test(r,false,0,3400,NONE);
        // Leave and re-enter while stopping.
        r=new Rules();
        test(r,true,0,0,START);test(r,true,mine,700,NONE);test(r,false,mine,800,NONE);
        test(r,false,mine,2800,STOP);test(r,true,mine,3000,NONE);
        test(r,true,0,3300,START);test(r,true,other,3600,NONE);
        yes(r.pause(other)==STOP,"pause must stop own active connection");
        // Manual disconnect or replacement within the same foreground session.
        for(long replacement:new long[]{0,other,Rules.FOREIGN}){
            r=new Rules();test(r,true,0,0,START);test(r,true,mine,500,NONE);
            test(r,true,replacement,1300,NONE);test(r,true,replacement,3200,NONE);
            test(r,false,replacement,3600,NONE);test(r,false,replacement,4200,NONE);
            yes(r.pause(replacement)==NONE,"changed tunnel got a stop");
        }
        // Failure paths cannot cause start/stop loops.
        r=new Rules();
        test(r,true,Rules.UNKNOWN,0,NONE);test(r,true,0,500,START);
        test(r,true,0,15000,NONE);yes(r.mode==Rules.Mode.UNCONFIRMED,"start timeout");
        test(r,true,0,16000,NONE);
        test(r,false,other,17000,NONE);test(r,false,other,19000,NONE);
        r=new Rules();test(r,true,0,0,START);r.failed();
        test(r,true,0,700,NONE);test(r,false,0,2900,NONE);test(r,true,0,3600,START);
        test(r,true,Rules.FOREIGN,3800,NONE);test(r,false,Rules.FOREIGN,4900,NONE);
        test(r,false,Rules.FOREIGN,6900,NONE);
        r=new Rules();test(r,true,0,0,START);test(r,true,mine,550,NONE);
        test(r,false,mine,1500,NONE);test(r,false,mine,3500,STOP);
        test(r,false,mine,9700,NONE);yes(r.mode==Rules.Mode.FAILED,"stop timeout not reported");
        r=new Rules();test(r,true,0,0,START);test(r,true,mine,800,NONE);
        yes(r.pause(other)==NONE,"pause stopped another tunnel");
        yes(Arrays.equals(Foreground.INITIAL,new String[]{"com.twitter.android","com.google.android.youtube","com.android.vending"}),"defaults");
        testAppTriggers();
        testLauncherAndPip();
        // Exercise delayed exits, repeated window events and re-entry in the quiet period.
        for (long gap : new long[]{1,100,399,400,600,1200,1900,1999}) {
            r=new Rules();r.delay=Rules.Delay.TWO;yes(r.nextCheckMs(0)==-1,"idle timer");
            test(r,true,0,10,START);
            yes(r.nextCheckMs(10)>0,"pending start needs check");
            test(r,true,mine,400,NONE);
            yes(r.nextCheckMs(400)==-1,"steady VPN polling");
            test(r,false,mine,1000,NONE);
            yes(r.nextCheckMs(1000)==2000,"wrong exit delay");
            test(r,true,mine,1000+gap,NONE);
            yes(r.nextCheckMs(1000+gap)==-1,"return must cancel pending exit");
            test(r,true,mine,3400,NONE);
            test(r,false,mine,4000,NONE);
            test(r,false,mine,4900,NONE);
            yes(r.nextCheckMs(4900)==1100,"duplicate exit reset timer");
            test(r,false,mine,6000,STOP);
            yes(r.nextCheckMs(6000)>0,"confirm stop");
            test(r,false,0,6400,NONE);
            yes(r.nextCheckMs(6400)==-1,"leaked polling after exit");
        }
        r=new Rules();test(r,true,0,0,START);test(r,true,mine,100,NONE);
        test(r,false,mine,200,NONE);test(r,false,other,2200,NONE);
        yes(r.nextCheckMs(2200)==-1,"replacement during delay");
        r=new Rules();test(r,true,0,0,START);test(r,true,mine,100,NONE);
        test(r,false,mine,300,NONE);yes(r.pause(mine)==STOP,"pause with a pending exit");
        yes(r.nextCheckMs(300)==-1,"timer after pause");
        yes(Rules.Delay.values().length==4,"delay preset count");
        for(int ms:new int[]{200,500,1000,2000}){
            Rules.Delay d=Rules.Delay.fromMs(ms);
            yes(d.ms==ms,"preset persistence");
            r=new Rules();r.delay=d;
            test(r,true,0,0,START);
            test(r,true,mine,50,NONE);
            test(r,false,mine,100,NONE);
            yes(r.nextCheckMs(100)==ms,"first timer");
            test(r,false,mine,100+ms-1,NONE);
            yes(r.nextCheckMs(100+ms-1)==1,"extra window event extended deadline");
            test(r,false,mine,100+ms,STOP);
            test(r,false,mine,101+ms,NONE);
            test(r,false,0,200+ms,NONE);
            yes(r.nextCheckMs(200+ms)==-1,"stop did not settle");
            r=new Rules();r.delay=d;
            test(r,true,0,0,START);test(r,true,mine,50,NONE);
            test(r,false,mine,100,NONE);test(r,true,mine,100+ms-1,NONE);
            yes(r.nextCheckMs(100+ms-1)==-1,"group return did not cancel exit");
            test(r,true,mine,100+ms,NONE);
            test(r,false,mine,5000,NONE);test(r,false,other,5000+ms,NONE);
            yes(r.pause(other)==NONE,"replaced tunnel");
            r=new Rules();r.delay=d;
            test(r,true,mine,0,NONE);test(r,false,mine,50,NONE);
            test(r,false,mine,50+ms,NONE);
            yes(r.pause(mine)==NONE,"manual connection");
            // A quick exit during startup must wait for actual connection confirmation.
            r=new Rules();r.delay=d;
            test(r,true,0,0,START);test(r,false,0,100,NONE);
            yes(r.nextCheckMs(100)==Math.min(350,ms),"late start needs timely check");
            test(r,false,0,100+ms,NONE);
            yes(r.nextCheckMs(100+ms)==350,"busy wait at startup deadline");
            test(r,false,mine,150+ms,STOP);
        }
        r=new Rules();
        test(r,true,0,0,START);test(r,true,mine,150,NONE);
        test(r,false,mine,300,NONE);yes(r.nextCheckMs(300)==500,"actual default wait");
        test(r,false,mine,799,NONE);test(r,false,mine,800,STOP);
        r=new Rules();r.delay=Rules.Delay.TWO;
        test(r,true,0,0,START);test(r,true,mine,150,NONE);test(r,false,mine,300,NONE);
        r.delay=Rules.Delay.FAST;test(r,false,mine,600,STOP);
        r=new Rules();r.delay=Rules.Delay.FAST;
        test(r,true,0,0,START);test(r,true,mine,150,NONE);test(r,false,mine,300,NONE);
        r.delay=Rules.Delay.ONE;test(r,false,mine,500,NONE);
        yes(r.nextCheckMs(500)==800,"changing delay restarted the wait");
        test(r,false,mine,1300,STOP);
        System.out.println("PASS: "+checks+" checks on routing, hands-off manual VPN, quick switches, delays, errors and defaults");
    }
}
