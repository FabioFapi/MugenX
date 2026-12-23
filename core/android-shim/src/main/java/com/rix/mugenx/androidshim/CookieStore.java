package com.rix.mugenx.androidshim;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import okhttp3.Cookie;
import okhttp3.HttpUrl;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The cookies of android.webkit.CookieManager: matched by domain, path, expiry and secure flag
 * (okhttp3.Cookie), persistent cookies saved to a JSON file on every change.
 */
public final class CookieStore {
    private static final Logger LOG = Logger.getLogger("CookieStore");
    private static volatile CookieStore instance = new CookieStore(null);

    private final File file;
    private final Map<String, Cookie> cookies = new LinkedHashMap<>();

    private CookieStore(File file) {
        this.file = file;
        load();
    }

    static void init(File file) {
        instance = new CookieStore(file);
    }

    public static CookieStore get() {
        return instance;
    }

    private static String id(Cookie c) {
        return c.domain() + "|" + c.path() + "|" + c.name();
    }

    private static HttpUrl url(String url) {
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null && !url.contains("://")) parsed = HttpUrl.parse("https://" + url);
        return parsed;
    }

    public synchronized void set(String url, String value) {
        HttpUrl httpUrl = url(url);
        if (httpUrl == null || value == null) return;
        Cookie cookie = Cookie.parse(httpUrl, value);
        if (cookie == null) return;
        if (cookie.expiresAt() < System.currentTimeMillis()) cookies.remove(id(cookie));
        else cookies.put(id(cookie), cookie);
        if (cookie.persistent()) save();
    }

    public synchronized String header(String url) {
        HttpUrl httpUrl = url(url);
        if (httpUrl == null) return null;
        long now = System.currentTimeMillis();
        List<String> parts = new ArrayList<>();
        cookies.values().removeIf(c -> c.expiresAt() < now);
        for (Cookie c : cookies.values()) {
            if (c.matches(httpUrl)) parts.add(c.name() + "=" + c.value());
        }
        return parts.isEmpty() ? null : String.join("; ", parts);
    }

    public synchronized boolean hasCookies() {
        return !cookies.isEmpty();
    }

    public synchronized boolean clear(boolean sessionOnly) {
        int before = cookies.size();
        if (sessionOnly) cookies.values().removeIf(c -> !c.persistent());
        else cookies.clear();
        save();
        return cookies.size() != before;
    }

    private void load() {
        if (file == null || !file.exists()) return;
        try {
            JSONArray array = new JSONArray(Files.readString(file.toPath(), StandardCharsets.UTF_8));
            long now = System.currentTimeMillis();
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                Cookie.Builder b = new Cookie.Builder()
                    .name(o.getString("name"))
                    .value(o.getString("value"))
                    .path(o.getString("path"))
                    .expiresAt(o.getLong("expiresAt"));
                if (o.getBoolean("hostOnly")) b.hostOnlyDomain(o.getString("domain"));
                else b.domain(o.getString("domain"));
                if (o.getBoolean("secure")) b.secure();
                if (o.getBoolean("httpOnly")) b.httpOnly();
                Cookie c = b.build();
                if (c.expiresAt() >= now) cookies.put(id(c), c);
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Unreadable cookies " + file, e);
        }
    }

    public synchronized void save() {
        if (file == null) return;
        JSONArray array = new JSONArray();
        for (Cookie c : cookies.values()) {
            if (!c.persistent()) continue;
            array.put(new JSONObject()
                .put("name", c.name())
                .put("value", c.value())
                .put("domain", c.domain())
                .put("path", c.path())
                .put("expiresAt", c.expiresAt())
                .put("hostOnly", c.hostOnly())
                .put("secure", c.secure())
                .put("httpOnly", c.httpOnly()));
        }
        try {
            File dir = file.getParentFile();
            if (dir != null) dir.mkdirs();
            File tmp = new File(dir, file.getName() + ".tmp");
            Files.writeString(tmp.toPath(), array.toString(), StandardCharsets.UTF_8);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Cannot save cookies " + file, e);
        }
    }
}
