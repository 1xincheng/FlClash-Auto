package local.suixing.flhelper;

import java.util.Set;

// Transient state is one membership bit, not a list of foreground packages.
final class Foreground {
    static final String FL="com.follow.clash";
    static final String QUICK=FL+".QuickActionActivity";
    static final String[] INITIAL={"com.twitter.android","com.google.android.youtube","com.android.vending"};
    private boolean inside;
    private long ignoreControlUntil=-1;
    boolean inside() {return inside;}
    void sentControl(long now) {ignoreControlUntil=now+1800;}
    void reset() {inside=false; ignoreControlUntil=-1;}
    boolean accept(String p, String keyboard, Set<String> group, long now) {
        if(p==null || p.isEmpty() || p.equals("android") || p.equals(keyboard) ||
           p.equals("com.android.systemui") || p.equals("com.android.vpndialogs") ||
           p.equals("com.android.permissioncontroller") || p.equals("com.google.android.permissioncontroller") ||
           (p.equals(FL) && now<ignoreControlUntil)) return false;
        inside=group.contains(p);
        return true;
    }
}
