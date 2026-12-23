package androidx.preference;

import java.util.ArrayList;
import java.util.List;

public abstract class PreferenceGroup extends Preference {
    private final List<Preference> children = new ArrayList<>();

    public PreferenceGroup(android.content.Context context) {
        super(context);
    }

    public boolean addPreference(Preference preference) {
        return children.add(preference);
    }

    public boolean removePreference(Preference preference) {
        return children.remove(preference);
    }

    public void removeAll() {
        children.clear();
    }

    public int getPreferenceCount() {
        return children.size();
    }

    public Preference getPreference(int index) {
        return children.get(index);
    }

    @SuppressWarnings("unchecked")
    public <T extends Preference> T findPreference(CharSequence key) {
        for (Preference p : children) {
            if (key.toString().equals(p.getKey())) return (T) p;
            if (p instanceof PreferenceGroup) {
                Preference found = ((PreferenceGroup) p).findPreference(key);
                if (found != null) return (T) found;
            }
        }
        return null;
    }
}
