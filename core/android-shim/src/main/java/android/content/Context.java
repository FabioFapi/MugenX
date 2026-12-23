package android.content;

import android.content.res.Resources;

/** Context of the desktop host: only settings and the package name are meaningful. */
public abstract class Context {
    public static final int MODE_PRIVATE = 0;

    public abstract SharedPreferences getSharedPreferences(String name, int mode);

    public String getPackageName() {
        return "com.rix.mugenx";
    }

    public Context getApplicationContext() {
        return this;
    }

    public ContentResolver getContentResolver() {
        return ContentResolver.INSTANCE;
    }

    public Resources getResources() {
        return Resources.INSTANCE;
    }

    public void startActivity(Intent intent) {
        throw new ActivityNotFoundException("No activities on desktop");
    }

    public Object getSystemService(String name) {
        return null;
    }
}
