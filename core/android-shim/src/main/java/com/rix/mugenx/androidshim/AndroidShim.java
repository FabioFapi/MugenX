package com.rix.mugenx.androidshim;

import android.app.Application;
import java.io.File;

/**
 * Entry point of the desktop host: where extension settings and cookies are kept, and the
 * Application that extensions get through Injekt. Call init before the first extension is loaded.
 */
public final class AndroidShim {
    public static final String USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static volatile DesktopApplication application;

    private AndroidShim() {
    }

    public static synchronized Application init(File dataDir) {
        if (application == null) {
            application = new DesktopApplication(new File(dataDir, "shared_prefs"));
            CookieStore.init(new File(dataDir, "cookies.json"));
        }
        return application;
    }

    public static Application application() {
        DesktopApplication app = application;
        if (app == null) throw new IllegalStateException("AndroidShim.init was not called");
        return app;
    }
}
