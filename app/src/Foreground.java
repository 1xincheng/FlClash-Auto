package local.suixing.flhelper;

import java.util.Set;

// Only in-memory transition state. Never retain events, names or an app history.
final class Foreground {
    static final String FL="com.follow.clash";
    static final String QUICK=FL+".QuickActionActivity";
    static final String[] INITIAL={"com.twitter.android","com.google.android.youtube","com.android.vending"};
    interface Pages {
        boolean registered(String pkg,String page);
        boolean launchable(String pkg);
    }
    private boolean inside,atHome,wasFull;
    private int window=-1;
    private long leftAt=-1;
    boolean inside() {return inside;}
    boolean atHome() {return atHome;}
    void reset() {inside=false;atHome=false;wasFull=false;window=-1;leftAt=-1;}

    static boolean isHome(String p,String home){
        // Some builds resolve HOME to the Android chooser or return null.
        return p!=null && !p.isEmpty() && !p.equals("android") &&
            (p.equals(home) || p.equals("com.miui.home") || p.equals("com.mi.android.globallauncher")
             || ((home==null || home.equals("android")) &&
                 (p.equals("com.android.launcher3") || p.equals("com.android.launcher"))));
    }
    private boolean leave(boolean desktop,long now){
        if(!inside)return false; // Repeated focus changes must not restart the timer.
        inside=false;atHome=desktop;leftAt=now;
        return true;
    }
    boolean homeFocus(String pkg,String home,long now){
        return isHome(pkg,home) && leave(true,now);
    }
    private static boolean dialog(String page){
        return page!=null && (page.endsWith("Dialog") || page.endsWith("PopupWindow")
            || page.endsWith("PopupDecorView") || page.endsWith("Toast"));
    }

    // Entry needs a real app page. Home can report only a root view, a pane
    // appearing, or no class at all. Never require an Activity lookup for home.
    boolean accept(String p, String page, boolean pane, String keyboard, String home,
                   Set<String> group, Pages pages, boolean full, int id, long now) {
        if(p==null || p.isEmpty() || dialog(page) ||
           p.equals("android") || p.equals(keyboard) ||
           p.equals("com.android.systemui") || p.equals("com.android.vpndialogs") ||
           p.equals("com.android.permissioncontroller") || p.equals("com.google.android.permissioncontroller"))
            return false;
        if(isHome(p,home))return leave(true,now);
        if(pane)return false;
        boolean named=page!=null && !page.isEmpty();
        if(p.equals(FL) && (!named || QUICK.equals(page) || ".QuickActionActivity".equals(page)))
            return false;
        boolean next=group.contains(p);
        if(!next){
            if(!inside)return false;
            // A normal launcher app can report its root container instead of
            // its registered Activity. Keep generic overlays out of this path.
            boolean root="android.app.Activity".equals(page) || "android.widget.FrameLayout".equals(page)
                || "android.view.DecorView".equals(page) || "com.android.internal.policy.DecorView".equals(page);
            boolean verified=named && !root && pages.registered(p,page);
            if(!verified && (!root && !full || p.equals(FL) || p.equals("com.miui.securitycenter")
                    || p.equals("com.miui.screenrecorder")))return false;
            if(!pages.launchable(p) && !(verified && full))return false;
            return leave(false,now);
        }
        if(!named || page.startsWith("android.widget.") || page.startsWith("android.view."))return false;
        if(inside){
            if(full && id>=0){window=id;wasFull=true;}
            return false;
        }
        // A player shrinking into PiP can report the old window after home.
        // Do not let that non-full-screen event cancel a pending disconnect or
        // reconnect the VPN. A real full-screen return always wins immediately.
        if(atHome && wasFull && !full && window>=0 && id==window && now-leftAt<3000)
            return false;
        if(!"android.app.Activity".equals(page) && !pages.registered(p,page))return false;
        inside=true;atHome=false;wasFull=full;window=id;leftAt=-1;
        return true;
    }
}
