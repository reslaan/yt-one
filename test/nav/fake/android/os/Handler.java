package android.os;
import java.util.*;
/** Runs what is due when the test lets time pass. */
public class Handler {
    private static final class Job { final Runnable r; final long at; Job(Runnable r, long at) { this.r = r; this.at = at; } }
    private static final List<Job> JOBS = new ArrayList<Job>();
    public Handler() {}
    public Handler(Looper l) {}
    public final boolean post(Runnable r) { return postDelayed(r, 0); }
    public final boolean postDelayed(Runnable r, long wait) { JOBS.add(new Job(r, SystemClock.now + wait)); return true; }
    public final void removeCallbacks(Runnable r) { for (Iterator<Job> i = JOBS.iterator(); i.hasNext(); ) if (i.next().r == r) i.remove(); }
    public void handleMessage(Message m) {}
    public final Message obtainMessage() { return null; }
    public static void pass(long ms) {
        long till = SystemClock.now + ms;
        while (true) {
            Job next = null;
            for (Job j : JOBS) if (j.at <= till && (next == null || j.at < next.at)) next = j;
            if (next == null) break;
            JOBS.remove(next);
            SystemClock.now = Math.max(SystemClock.now, next.at);
            next.r.run();
        }
        SystemClock.now = till;
    }
}
