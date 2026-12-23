package androidx.preference;

public class ListPreference extends DialogPreference {
    private CharSequence[] entries = new CharSequence[0];
    private CharSequence[] entryValues = new CharSequence[0];
    private String value;

    public ListPreference(android.content.Context context) {
        super(context);
    }

    public CharSequence[] getEntries() { return entries; }
    public void setEntries(CharSequence[] entries) { this.entries = entries; }

    public CharSequence[] getEntryValues() { return entryValues; }
    public void setEntryValues(CharSequence[] entryValues) { this.entryValues = entryValues; }

    public String getValue() { return value; }
    public void setValue(String value) { this.value = value; }

    public void setValueIndex(int index) {
        if (entryValues != null) setValue(entryValues[index].toString());
    }

    public int findIndexOfValue(String value) {
        if (value != null && entryValues != null) {
            for (int i = entryValues.length - 1; i >= 0; i--) {
                if (entryValues[i] != null && value.contentEquals(entryValues[i])) return i;
            }
        }
        return -1;
    }

    public CharSequence getEntry() {
        int index = findIndexOfValue(value);
        return index >= 0 && entries != null && index < entries.length ? entries[index] : null;
    }
}
