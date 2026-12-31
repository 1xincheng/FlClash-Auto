package local.suixing.flhelper;

import android.content.*;
import android.content.pm.*;
import android.net.*;
import java.util.*;

final class Bridge {
    static final String ACTION_START = Foreground.FL + ".action.START";
    static final String ACTION_STOP = Foreground.FL + ".action.STOP";
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("rules",Context.MODE_PRIVATE);
    }
    static Rules.Delay exitDelay(Context c){
        return Rules.Delay.fromMs(prefs(c).getInt("exit_delay_ms",Rules.Delay.DEFAULT.ms));
    }
    static void saveDelay(Context c,Rules.Delay delay){
        prefs(c).edit().putInt("exit_delay_ms",delay.ms).apply();
    }
    static Set<String> chosen(Context c) {
        return new LinkedHashSet<>(prefs(c).getStringSet("selected",
                new LinkedHashSet<>(Arrays.asList(Foreground.INITIAL))));
    }
    // Only call FlClash's documented actions. No traffic, profile, or VPN permissions.
    static Intent intent(boolean on) {
        return new Intent(on?ACTION_START:ACTION_STOP)
                .addCategory(Intent.CATEGORY_DEFAULT)
                .setPackage(Foreground.FL)
                // An automated command is not a user navigating away from the
                // current player. Suppress Android's normal onUserLeaveHint.
                .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION
                        | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                        | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
    }
    static ComponentName resolve(Context c,boolean on) {
        Intent i=intent(on);
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY)) {
            ActivityInfo a=r.activityInfo;
            if (a!=null && a.enabled && a.exported && Foreground.FL.equals(a.packageName)
                    && Foreground.QUICK.equals(a.name)) return new ComponentName(a.packageName,a.name);
        }
        return null;
    }
    static boolean supported(Context c) {
        return resolve(c,true)!=null && resolve(c,false)!=null;
    }
    static boolean dispatch(Context c,boolean on) {
        try {
            ComponentName target=resolve(c,on);
            if (target==null) return false;
            c.startActivity(intent(on).setComponent(target));
            return true;
        } catch(RuntimeException ignored) {return false;}
    }
    static long vpn(Context c) {
        try {
            ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
            if (cm==null) return Rules.UNKNOWN;
            long result=Rules.NONE;
            for (Network n:cm.getAllNetworks()) {
                NetworkCapabilities caps=cm.getNetworkCapabilities(n);
                if(caps==null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                int owner=caps.getOwnerUid();
                if(owner>=0 && owner!=c.getPackageManager().getApplicationInfo(Foreground.FL,0).uid)
                    return Rules.FOREIGN;
                long handle=n.getNetworkHandle();
                if (handle<=0 || (result!=Rules.NONE && result!=handle)) return Rules.FOREIGN;
                result=handle;
            }
            return result;
        } catch(Exception ignored) {return Rules.UNKNOWN;}
    }
}
