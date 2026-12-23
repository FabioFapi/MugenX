package androidx.preference;

import java.util.HashSet;
import java.util.Set;

public class MultiSelectListPreference extends DialogPreference {
    private CharSequence[] entries = new CharSequence[0];
    private CharSequence[] entryValues = new CharSequence[0];
    private Set<String> values = new HashSet<>();

    public MultiSelectListPreference(android.content.Context context) {
        super(context);
    }

    public CharSequence[] getEntries() { return entries; }
    public void setEntries(CharSequence[] entries) { this.entries = entries; }

    public CharSequence[] getEntryValues() { return entryValues; }
    public void setEntryValues(CharSequence[] entryValues) { this.entryValues = entryValues; }

    public Set<String> getValues() { return values; }
    public void setValues(Set<String> values) { this.values = new HashSet<>(values); }

    public int findIndexOfValue(String value) {
        if (value != null && entryValues != null) {
            for (int i = entryValues.length - 1; i >= 0; i--) {
                if (entryValues[i] != null && value.contentEquals(entryValues[i])) return i;
            }
        }
        return -1;
    }
}
