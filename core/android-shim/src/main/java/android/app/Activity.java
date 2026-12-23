package android.app;

import android.content.Intent;
import android.os.Bundle;

/** Extensions declare an activity for opening links in the app; it never runs on desktop. */
public class Activity extends android.content.ContextWrapper {
    private final Intent intent = new Intent();

    public Activity() {
    }

    protected void onCreate(Bundle savedInstanceState) {
    }

    public Intent getIntent() {
        return intent;
    }

    public void finish() {
    }

    @Override
    public android.content.SharedPreferences getSharedPreferences(String name, int mode) {
        return com.rix.mugenx.androidshim.AndroidShim.application().getSharedPreferences(name, mode);
    }
}
