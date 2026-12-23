package androidx.preference;

import android.content.Context;

/**
 * Data-only androidx Preference: extensions build their settings screen with it and the host reads
 * it back (keys, titles, choices, defaults, change listeners) to show its own settings UI.
 */
public class Preference {
    public interface OnPreferenceChangeListener {
        boolean onPreferenceChange(Preference preference, Object newValue);
    }

    public interface OnPreferenceClickListener {
        boolean onPreferenceClick(Preference preference);
    }

    public interface SummaryProvider<T extends Preference> {
        CharSequence provideSummary(T preference);
    }

    private final Context context;
    private String key;
    private CharSequence title;
    private CharSequence summary;
    private Object defaultValue;
    private boolean enabled = true;
    private boolean visible = true;
    private boolean persistent = true;
    private int order = Integer.MAX_VALUE;
    private OnPreferenceChangeListener changeListener;
    private OnPreferenceClickListener clickListener;
    private SummaryProvider<? extends Preference> summaryProvider;

    public Preference(Context context) {
        this.context = context;
    }

    public Context getContext() { return context; }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public boolean hasKey() { return key != null && !key.isEmpty(); }

    public CharSequence getTitle() { return title; }
    public void setTitle(CharSequence title) { this.title = title; }
    public void setTitle(int titleResId) { }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public CharSequence getSummary() {
        if (summaryProvider != null) return ((SummaryProvider) summaryProvider).provideSummary(this);
        return summary;
    }
    public void setSummary(CharSequence summary) { this.summary = summary; }
    public void setSummary(int summaryResId) { }
    public void setSummaryProvider(SummaryProvider<? extends Preference> provider) { this.summaryProvider = provider; }
    public SummaryProvider<? extends Preference> getSummaryProvider() { return summaryProvider; }

    public Object getDefaultValue() { return defaultValue; }
    public void setDefaultValue(Object defaultValue) { this.defaultValue = defaultValue; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }

    public boolean isPersistent() { return persistent; }
    public void setPersistent(boolean persistent) { this.persistent = persistent; }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public void setIconSpaceReserved(boolean reserved) { }
    public void setSingleLineTitle(boolean singleLineTitle) { }
    public void setDependency(String dependencyKey) { }

    public OnPreferenceChangeListener getOnPreferenceChangeListener() { return changeListener; }
    public void setOnPreferenceChangeListener(OnPreferenceChangeListener listener) { this.changeListener = listener; }

    public OnPreferenceClickListener getOnPreferenceClickListener() { return clickListener; }
    public void setOnPreferenceClickListener(OnPreferenceClickListener listener) { this.clickListener = listener; }

    public boolean callChangeListener(Object newValue) {
        return changeListener == null || changeListener.onPreferenceChange(this, newValue);
    }

    public android.content.SharedPreferences getSharedPreferences() {
        return null;
    }
}
