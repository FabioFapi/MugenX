package android.util;

import java.util.logging.Level;
import java.util.logging.Logger;

/** android.util.Log on java.util.logging, under the logger "extension.<tag>". */
public final class Log {
    public static final int VERBOSE = 2, DEBUG = 3, INFO = 4, WARN = 5, ERROR = 6, ASSERT = 7;

    private Log() {
    }

    private static int log(Level level, String tag, String msg, Throwable tr) {
        Logger.getLogger("extension." + tag).log(level, msg, tr);
        return 0;
    }

    public static int v(String tag, String msg) { return log(Level.FINEST, tag, msg, null); }
    public static int v(String tag, String msg, Throwable tr) { return log(Level.FINEST, tag, msg, tr); }
    public static int d(String tag, String msg) { return log(Level.FINE, tag, msg, null); }
    public static int d(String tag, String msg, Throwable tr) { return log(Level.FINE, tag, msg, tr); }
    public static int i(String tag, String msg) { return log(Level.INFO, tag, msg, null); }
    public static int i(String tag, String msg, Throwable tr) { return log(Level.INFO, tag, msg, tr); }
    public static int w(String tag, String msg) { return log(Level.WARNING, tag, msg, null); }
    public static int w(String tag, String msg, Throwable tr) { return log(Level.WARNING, tag, msg, tr); }
    public static int w(String tag, Throwable tr) { return log(Level.WARNING, tag, null, tr); }
    public static int e(String tag, String msg) { return log(Level.SEVERE, tag, msg, null); }
    public static int e(String tag, String msg, Throwable tr) { return log(Level.SEVERE, tag, msg, tr); }
    public static int wtf(String tag, String msg) { return log(Level.SEVERE, tag, msg, null); }
    public static int wtf(String tag, String msg, Throwable tr) { return log(Level.SEVERE, tag, msg, tr); }

    public static boolean isLoggable(String tag, int level) {
        return level >= INFO;
    }

    public static String getStackTraceString(Throwable tr) {
        if (tr == null) return "";
        java.io.StringWriter sw = new java.io.StringWriter();
        tr.printStackTrace(new java.io.PrintWriter(sw));
        return sw.toString();
    }
}
