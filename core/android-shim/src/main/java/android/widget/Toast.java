package android.widget;

import java.util.logging.Logger;

/** Toasts are written to the log: the desktop host has no way to show them from extension code. */
public class Toast {
    public static final int LENGTH_SHORT = 0;
    public static final int LENGTH_LONG = 1;
    private final CharSequence text;

    private Toast(CharSequence text) {
        this.text = text;
    }

    public static Toast makeText(android.content.Context context, CharSequence text, int duration) {
        return new Toast(text);
    }

    public void show() {
        Logger.getLogger("extension.toast").info(String.valueOf(text));
    }
}
