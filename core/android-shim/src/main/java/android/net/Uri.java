package android.net;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** android.net.Uri over a string, parsed lazily with java.net.URI (lenient: unparsable parts are null). */
public final class Uri implements Comparable<Uri> {
    public static final Uri EMPTY = new Uri("");
    private final String value;

    private Uri(String value) {
        this.value = value;
    }

    public static Uri parse(String uriString) {
        return new Uri(uriString);
    }

    public static String encode(String s) {
        return s == null ? null : URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static String decode(String s) {
        return s == null ? null : URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    private URI uri() {
        try {
            return new URI(value);
        } catch (Exception e) {
            return null;
        }
    }

    public String getScheme() {
        URI u = uri();
        return u == null ? null : u.getScheme();
    }

    public String getHost() {
        URI u = uri();
        return u == null ? null : u.getHost();
    }

    public int getPort() {
        URI u = uri();
        return u == null ? -1 : u.getPort();
    }

    public String getAuthority() {
        URI u = uri();
        return u == null ? null : u.getAuthority();
    }

    public String getPath() {
        URI u = uri();
        return u == null ? null : u.getPath();
    }

    public String getEncodedPath() {
        URI u = uri();
        return u == null ? null : u.getRawPath();
    }

    public String getQuery() {
        URI u = uri();
        return u == null ? null : u.getQuery();
    }

    public String getEncodedQuery() {
        URI u = uri();
        return u == null ? null : u.getRawQuery();
    }

    public String getFragment() {
        URI u = uri();
        return u == null ? null : u.getFragment();
    }

    public List<String> getPathSegments() {
        String path = getPath();
        if (path == null || path.isEmpty()) return Collections.emptyList();
        List<String> segments = new ArrayList<>();
        for (String s : path.split("/")) if (!s.isEmpty()) segments.add(s);
        return segments;
    }

    public String getLastPathSegment() {
        List<String> segments = getPathSegments();
        return segments.isEmpty() ? null : segments.get(segments.size() - 1);
    }

    public String getQueryParameter(String key) {
        List<String> values = getQueryParameters(key);
        return values.isEmpty() ? null : values.get(0);
    }

    public List<String> getQueryParameters(String key) {
        String query = getEncodedQuery();
        if (query == null) return Collections.emptyList();
        List<String> values = new ArrayList<>();
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String name = decode(eq >= 0 ? pair.substring(0, eq) : pair);
            if (name.equals(key)) values.add(eq >= 0 ? decode(pair.substring(eq + 1)) : "");
        }
        return values;
    }

    public java.util.Set<String> getQueryParameterNames() {
        String query = getEncodedQuery();
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        if (query == null) return names;
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            names.add(decode(eq >= 0 ? pair.substring(0, eq) : pair));
        }
        return names;
    }

    public boolean isAbsolute() {
        return getScheme() != null;
    }

    public Builder buildUpon() {
        Builder builder = new Builder();
        URI u = uri();
        if (u != null) {
            builder.scheme = u.getScheme();
            builder.authority = u.getRawAuthority();
            builder.path = u.getRawPath();
            builder.query = u.getRawQuery();
            builder.fragment = u.getRawFragment();
        }
        return builder;
    }

    @Override
    public String toString() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Uri && ((Uri) other).value.equals(value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public int compareTo(Uri other) {
        return value.compareTo(other.value);
    }

    public static final class Builder {
        private String scheme, authority, path, query, fragment;

        public Builder() {
        }

        public Builder scheme(String scheme) {
            this.scheme = scheme;
            return this;
        }

        public Builder authority(String authority) {
            this.authority = authority;
            return this;
        }

        public Builder encodedAuthority(String authority) {
            return authority(authority);
        }

        public Builder path(String path) {
            this.path = path == null ? null : String.join("/", Arrays.stream(path.split("/", -1)).map(Uri::encode).toArray(String[]::new));
            return this;
        }

        public Builder encodedPath(String path) {
            this.path = path;
            return this;
        }

        public Builder appendPath(String segment) {
            return appendEncodedPath(encode(segment));
        }

        public Builder appendEncodedPath(String segment) {
            if (path == null || path.isEmpty()) path = "/" + segment;
            else path = path.endsWith("/") ? path + segment : path + "/" + segment;
            return this;
        }

        public Builder appendQueryParameter(String key, String value) {
            String pair = encode(key) + "=" + encode(value);
            query = query == null || query.isEmpty() ? pair : query + "&" + pair;
            return this;
        }

        public Builder encodedQuery(String query) {
            this.query = query;
            return this;
        }

        public Builder clearQuery() {
            query = null;
            return this;
        }

        public Builder fragment(String fragment) {
            this.fragment = encode(fragment);
            return this;
        }

        public Uri build() {
            StringBuilder sb = new StringBuilder();
            if (scheme != null) sb.append(scheme).append(':');
            if (authority != null) sb.append("//").append(authority);
            if (path != null) sb.append(path);
            if (query != null) sb.append('?').append(query);
            if (fragment != null) sb.append('#').append(fragment);
            return new Uri(sb.toString());
        }
    }
}
