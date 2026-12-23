package android.content;

import android.net.Uri;
import android.os.Bundle;

/** Intents are never delivered on desktop; extensions only build them. */
public class Intent {
    public static final String ACTION_VIEW = "android.intent.action.VIEW";
    private String action;
    private Uri data;
    private final Bundle extras = new Bundle();

    public Intent() {
    }

    public Intent(String action) {
        this.action = action;
    }

    public Intent(String action, Uri data) {
        this.action = action;
        this.data = data;
    }

    public Intent setAction(String action) {
        this.action = action;
        return this;
    }

    public String getAction() {
        return action;
    }

    public Intent setData(Uri data) {
        this.data = data;
        return this;
    }

    public Uri getData() {
        return data;
    }

    public Intent putExtra(String key, String value) {
        extras.putString(key, value);
        return this;
    }

    public String getStringExtra(String key) {
        return extras.getString(key);
    }

    public Intent addFlags(int flags) {
        return this;
    }

    public Intent setFlags(int flags) {
        return this;
    }
}
