package androidx.preference;

public abstract class TwoStatePreference extends Preference {
    private boolean checked;
    private CharSequence summaryOn;
    private CharSequence summaryOff;

    public TwoStatePreference(android.content.Context context) {
        super(context);
    }

    public boolean isChecked() { return checked; }
    public void setChecked(boolean checked) { this.checked = checked; }

    public CharSequence getSummaryOn() { return summaryOn; }
    public void setSummaryOn(CharSequence summary) { this.summaryOn = summary; }

    public CharSequence getSummaryOff() { return summaryOff; }
    public void setSummaryOff(CharSequence summary) { this.summaryOff = summary; }
}
