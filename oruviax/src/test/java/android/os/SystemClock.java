package android.os;

/** The stub in android.jar throws, and DiagnosticData asks for the time as it is loaded. */
public final class SystemClock {
    private SystemClock() {}

    public static long elapsedRealtime() { return System.nanoTime() / 1_000_000L; }
    public static long uptimeMillis() { return elapsedRealtime(); }
}
