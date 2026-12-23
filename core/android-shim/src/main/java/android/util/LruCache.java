package android.util;

import java.util.LinkedHashMap;
import java.util.Map;

public class LruCache<K, V> {
    private final LinkedHashMap<K, V> map;
    private int maxSize;

    public LruCache(int maxSize) {
        if (maxSize <= 0) throw new IllegalArgumentException("maxSize <= 0");
        this.maxSize = maxSize;
        this.map = new LinkedHashMap<>(0, 0.75f, true);
    }

    protected int sizeOf(K key, V value) {
        return 1;
    }

    protected V create(K key) {
        return null;
    }

    public final synchronized V get(K key) {
        V value = map.get(key);
        if (value != null) return value;
        V created = create(key);
        if (created != null) put(key, created);
        return created;
    }

    public final synchronized V put(K key, V value) {
        V previous = map.put(key, value);
        trimToSize(maxSize);
        return previous;
    }

    public final synchronized V remove(K key) {
        return map.remove(key);
    }

    public final synchronized void evictAll() {
        map.clear();
    }

    public final synchronized int size() {
        int size = 0;
        for (Map.Entry<K, V> e : map.entrySet()) size += sizeOf(e.getKey(), e.getValue());
        return size;
    }

    public final synchronized int maxSize() {
        return maxSize;
    }

    public synchronized void resize(int maxSize) {
        this.maxSize = maxSize;
        trimToSize(maxSize);
    }

    public synchronized void trimToSize(int maxSize) {
        while (size() > maxSize && !map.isEmpty()) {
            K eldest = map.keySet().iterator().next();
            map.remove(eldest);
        }
    }

    public final synchronized Map<K, V> snapshot() {
        return new LinkedHashMap<>(map);
    }
}
