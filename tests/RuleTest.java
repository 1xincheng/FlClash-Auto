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
        Foreground front=new Foreground();
        java.util.Set<String> group=new java.util.HashSet<>(Arrays.asList(Foreground.INITIAL));
        String keyboard="com.example.keyboard";
        yes(!front.inside(),"cold start");
        for(String pkg:Foreground.INITIAL) {
            yes(front.accept(pkg,keyboard,group,100),"selected event not recognized");
            yes(front.inside(),"missed app");
        }
        front.sentControl(150);
        for(String noise:new String[]{null,"","android","com.follow.clash","com.android.systemui",
                  "com.android.permissioncontroller","com.google.android.permissioncontroller","com.android.vpndialogs",keyboard}) {
            yes(!front.accept(noise,keyboard,group,180),"transient window changed state");
            yes(front.inside(),"transient interrupted a group");
        }
        yes(front.accept("com.miui.home",keyboard,group,200),"Xiaomi desktop");
        yes(!front.inside(),"desktop should count as outside");
        yes(front.accept("com.tencent.mm",keyboard,group,270) && !front.inside(),"WeChat");
        yes(front.accept("com.follow.clash",keyboard,group,2001) && !front.inside(),"real FlClash UI");
        front.reset();
        yes(!front.inside(),"pause must forget membership");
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
