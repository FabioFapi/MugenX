package android.widget;

public class TextView extends android.view.View {
    private CharSequence text = "";
    private CharSequence error;

    public void addTextChangedListener(android.text.TextWatcher watcher) {
    }

    public CharSequence getText() {
        return text;
    }

    public void setText(CharSequence text) {
        this.text = text;
    }

    public CharSequence getError() {
        return error;
    }

    public void setError(CharSequence error) {
        this.error = error;
    }

    public void setHint(CharSequence hint) {
    }

    public void setHorizontallyScrolling(boolean whether) {
    }

    public void setInputType(int type) {
    }

    public void setSingleLine(boolean singleLine) {
    }

    public void setMaxLines(int maxLines) {
    }
}
