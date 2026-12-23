package android.view;

/** Views only appear in setting dialogs, which the desktop host draws itself: they do nothing. */
public class View {
    public View findViewById(int id) {
        return null;
    }

    public View getRootView() {
        return this;
    }

    public boolean post(Runnable action) {
        action.run();
        return true;
    }

    public void setEnabled(boolean enabled) {
    }

    public void setVisibility(int visibility) {
    }
}
