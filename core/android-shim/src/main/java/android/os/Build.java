package android.os;

/** A recent Android version, so extensions take their modern code paths. */
public class Build {
    public static final String MANUFACTURER = "Desktop";
    public static final String MODEL = "MugenX Desktop";
    public static final String BRAND = "MugenX";
    public static final String DEVICE = "desktop";
    public static final String PRODUCT = "desktop";

    public static class VERSION {
        public static final int SDK_INT = 34;
        public static final String RELEASE = "14";
    }

    public static class VERSION_CODES {
        public static final int N = 24;
        public static final int O = 26;
        public static final int P = 28;
        public static final int Q = 29;
        public static final int R = 30;
        public static final int S = 31;
        public static final int TIRAMISU = 33;
        public static final int UPSIDE_DOWN_CAKE = 34;
    }
}
