package local.suixing.flhelper;

// Pure, monotonic-time logic. No OS calls, names, logs, or activity history.
final class Rules {
    enum Cmd { NONE, START, STOP }
    enum Mode { IDLE, WAITING, AUTO, EXISTING, STOPPING, UNCONFIRMED, CHANGED, FAILED }
    enum Delay {
        FAST(200,"0.2 秒"), DEFAULT(500,"0.5 秒"), ONE(1000,"1 秒"), TWO(2000,"2 秒");
        final int ms;
        final String label;
        Delay(int ms,String label){this.ms=ms;this.label=label;}
        static Delay fromMs(int ms){
            for(Delay d:values())if(d.ms==ms)return d;
            return DEFAULT;
        }
    }
    static final long START_LIMIT=14000, STOP_LIMIT=6000;
    Delay delay=Delay.DEFAULT;
    static final long NONE=0, UNKNOWN=-1, FOREIGN=-2;
    private boolean inGroup;
    private long outsideSince=-1, requestedAt=-1, owned=0, stoppingAt=-1;
    Mode mode=Mode.IDLE;

    private void release() { owned=0; requestedAt=-1; stoppingAt=-1; }
    void failed() { release(); mode=Mode.FAILED; }
    private Cmd begin(long now) {
        requestedAt=now; mode=Mode.WAITING;
        return Cmd.START;
    }

    // Outside of a pending transition, only a real window change wakes us up.
    long nextCheckMs(long now) {
        if(stoppingAt>=0)return 350;
        if(!inGroup && outsideSince>=0) {
            long remaining=delay.ms-(now-outsideSince);
            if(owned>0)return Math.max(1,remaining);
            if(requestedAt>=0 && remaining>0)return Math.min(350,remaining);
        }
        if(requestedAt>=0)return 350;
        return -1;
    }

    Cmd update(boolean target, long vpn, long now) {
        if (vpn==UNKNOWN) return Cmd.NONE;
        boolean entered=target && !inGroup;
        if (!target && inGroup) outsideSince=now;
        if (target) outsideSince=-1;
        inGroup=target;
        if (stoppingAt>=0) {
            if (vpn!=owned) {
                release();
                if (target && vpn==NONE) return begin(now);
                mode=target ? Mode.EXISTING : Mode.IDLE;
                return Cmd.NONE;
            }
            if (now-stoppingAt>=STOP_LIMIT) { release(); mode=Mode.FAILED; }
            return Cmd.NONE;
        }
        if (owned!=0 && vpn!=owned) {
            // Manual disconnect or a different tunnel. Do not reconnect or stop it.
            release(); mode=target ? Mode.CHANGED : Mode.IDLE;
        }
        if (requestedAt>=0) {
            if (now-requestedAt>=START_LIMIT || vpn==FOREIGN) {
                release(); mode=vpn==FOREIGN ? Mode.EXISTING : Mode.UNCONFIRMED;
            } else if (vpn>0) {
                owned=vpn; requestedAt=-1; mode=Mode.AUTO;
            }
        }
        if (target) {
            if (entered && owned==0 && requestedAt<0) {
                if (vpn!=NONE) {mode=Mode.EXISTING;return Cmd.NONE;}
                return begin(now);
            }
        } else if (owned>0 && outsideSince>=0 && now-outsideSince>=delay.ms) {
            stoppingAt=now; mode=Mode.STOPPING;return Cmd.STOP;
        } else if (requestedAt<0 && owned==0 && mode!=Mode.UNCONFIRMED && mode!=Mode.FAILED) {
            mode=Mode.IDLE;
        }
        return Cmd.NONE;
    }

    // Explicit pause: release our own confirmed session only.
    Cmd pause(long vpn) {
        boolean stop=owned>0 && owned==vpn && stoppingAt<0;
        release(); inGroup=false; outsideSince=-1; mode=Mode.IDLE;
        return stop ? Cmd.STOP : Cmd.NONE;
    }
}
