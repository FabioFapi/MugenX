package com.rix.mugenx.androidshim;

import android.content.SharedPreferences;
import java.io.File;
import java.util.concurrent.ConcurrentHashMap;

/** The Application of the desktop host: one JsonSharedPreferences per name, shared by all callers. */
final class DesktopApplication extends android.app.Application {
    private final File dir;
    private final ConcurrentHashMap<String, JsonSharedPreferences> preferences = new ConcurrentHashMap<>();

    DesktopApplication(File dir) {
        this.dir = dir;
    }

    @Override
    public SharedPreferences getSharedPreferences(String name, int mode) {
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return preferences.computeIfAbsent(safe, n -> new JsonSharedPreferences(new File(dir, n + ".json")));
    }
}
