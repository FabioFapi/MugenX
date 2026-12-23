package com.rix.mugenx.androidshim;

import android.content.SharedPreferences;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * SharedPreferences kept in a JSON file. Each value is stored with its type ({"t":"s","v":...}), so
 * getInt and getLong read back what was written; the file is replaced atomically on every commit.
 * Like Android, a getter asked for another type than the stored one throws ClassCastException.
 */
final class JsonSharedPreferences implements SharedPreferences {
    private static final Logger LOG = Logger.getLogger("JsonSharedPreferences");
    private final File file;
    private final Map<String, Object> values = new HashMap<>();
    private final List<OnSharedPreferenceChangeListener> listeners = new CopyOnWriteArrayList<>();

    JsonSharedPreferences(File file) {
        this.file = file;
        load();
    }

    private void load() {
        if (!file.exists()) return;
        try {
            JSONObject root = new JSONObject(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            for (String key : root.keySet()) {
                JSONObject entry = root.getJSONObject(key);
                Object v = entry.get("v");
                switch (entry.getString("t")) {
                    case "s": values.put(key, (String) v); break;
                    case "i": values.put(key, ((Number) v).intValue()); break;
                    case "l": values.put(key, ((Number) v).longValue()); break;
                    case "f": values.put(key, ((Number) v).floatValue()); break;
                    case "b": values.put(key, (Boolean) v); break;
                    case "set": {
                        Set<String> set = new HashSet<>();
                        for (Object item : (JSONArray) v) set.add((String) item);
                        values.put(key, set);
                        break;
                    }
                    default: break;
                }
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Unreadable preferences " + file, e);
        }
    }

    private void save() {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Object v = e.getValue();
            String type;
            Object stored = v;
            if (v instanceof String) type = "s";
            else if (v instanceof Integer) type = "i";
            else if (v instanceof Long) type = "l";
            else if (v instanceof Float) type = "f";
            else if (v instanceof Boolean) type = "b";
            else if (v instanceof Set) {
                type = "set";
                stored = new JSONArray((Set<?>) v);
            } else continue;
            root.put(e.getKey(), new JSONObject().put("t", type).put("v", stored));
        }
        try {
            File dir = file.getParentFile();
            if (dir != null) dir.mkdirs();
            File tmp = new File(dir, file.getName() + ".tmp");
            Files.writeString(tmp.toPath(), root.toString(), StandardCharsets.UTF_8);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot save preferences " + file, e);
        }
    }

    @Override
    public synchronized Map<String, ?> getAll() {
        Map<String, Object> copy = new HashMap<>(values);
        copy.replaceAll((k, v) -> v instanceof Set ? new HashSet<>((Set<?>) v) : v);
        return copy;
    }

    @Override
    public synchronized String getString(String key, String defValue) {
        Object v = values.get(key);
        return v != null ? (String) v : defValue;
    }

    @Override
    @SuppressWarnings("unchecked")
    public synchronized Set<String> getStringSet(String key, Set<String> defValues) {
        Object v = values.get(key);
        return v != null ? new HashSet<>((Set<String>) v) : defValues;
    }

    @Override
    public synchronized int getInt(String key, int defValue) {
        Object v = values.get(key);
        return v != null ? (Integer) v : defValue;
    }

    @Override
    public synchronized long getLong(String key, long defValue) {
        Object v = values.get(key);
        return v != null ? (Long) v : defValue;
    }

    @Override
    public synchronized float getFloat(String key, float defValue) {
        Object v = values.get(key);
        return v != null ? (Float) v : defValue;
    }

    @Override
    public synchronized boolean getBoolean(String key, boolean defValue) {
        Object v = values.get(key);
        return v != null ? (Boolean) v : defValue;
    }

    @Override
    public synchronized boolean contains(String key) {
        return values.containsKey(key);
    }

    @Override
    public Editor edit() {
        return new EditorImpl();
    }

    @Override
    public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        listeners.add(listener);
    }

    @Override
    public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        listeners.remove(listener);
    }

    private final class EditorImpl implements Editor {
        private final Map<String, Object> pending = new HashMap<>();
        private final Set<String> removed = new HashSet<>();
        private boolean clear;

        private Editor put(String key, Object value) {
            synchronized (this) {
                if (value == null) {
                    pending.remove(key);
                    removed.add(key);
                } else {
                    pending.put(key, value);
                    removed.remove(key);
                }
            }
            return this;
        }

        @Override public Editor putString(String key, String value) { return put(key, value); }
        @Override public Editor putStringSet(String key, Set<String> values) { return put(key, values == null ? null : new HashSet<>(values)); }
        @Override public Editor putInt(String key, int value) { return put(key, value); }
        @Override public Editor putLong(String key, long value) { return put(key, value); }
        @Override public Editor putFloat(String key, float value) { return put(key, value); }
        @Override public Editor putBoolean(String key, boolean value) { return put(key, value); }
        @Override public synchronized Editor remove(String key) { pending.remove(key); removed.add(key); return this; }
        @Override public synchronized Editor clear() { clear = true; return this; }

        @Override
        public boolean commit() {
            List<String> changed = new ArrayList<>();
            synchronized (JsonSharedPreferences.this) {
                synchronized (this) {
                    if (clear) {
                        changed.addAll(values.keySet());
                        values.clear();
                    }
                    for (String key : removed) if (values.remove(key) != null) changed.add(key);
                    for (Map.Entry<String, Object> e : pending.entrySet()) {
                        values.put(e.getKey(), e.getValue());
                        changed.add(e.getKey());
                    }
                    pending.clear();
                    removed.clear();
                    clear = false;
                }
                save();
            }
            for (String key : changed) {
                for (OnSharedPreferenceChangeListener l : listeners) l.onSharedPreferenceChanged(JsonSharedPreferences.this, key);
            }
            return true;
        }

        @Override
        public void apply() {
            commit();
        }
    }
}
