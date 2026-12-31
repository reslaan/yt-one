package android.os;
public class SystemClock {
    public static long now = 1_000_000;
    public static long elapsedRealtime() { return now; }
    public static long uptimeMillis() { return now; }
}
