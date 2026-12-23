package androidx.preference;

public class EditTextPreference extends DialogPreference {
    public interface OnBindEditTextListener {
        void onBindEditText(android.widget.EditText editText);
    }

    private String text;
    private OnBindEditTextListener onBindEditTextListener;

    public EditTextPreference(android.content.Context context) {
        super(context);
    }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public OnBindEditTextListener getOnBindEditTextListener() { return onBindEditTextListener; }
    public void setOnBindEditTextListener(OnBindEditTextListener listener) { this.onBindEditTextListener = listener; }
}
