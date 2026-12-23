package android.webkit;

import com.rix.mugenx.androidshim.CookieStore;

/** The WebView cookie store of Android, kept by the desktop host in a file (CookieStore). */
public class CookieManager {
    private static final CookieManager INSTANCE = new CookieManager();

    protected CookieManager() {
    }

    public static CookieManager getInstance() {
        return INSTANCE;
    }

    public void setCookie(String url, String value) {
        CookieStore.get().set(url, value);
    }

    public void setCookie(String url, String value, ValueCallback<Boolean> callback) {
        setCookie(url, value);
        if (callback != null) callback.onReceiveValue(true);
    }

    public String getCookie(String url) {
        return CookieStore.get().header(url);
    }

    public boolean hasCookies() {
        return CookieStore.get().hasCookies();
    }

    public void removeAllCookies(ValueCallback<Boolean> callback) {
        boolean removed = CookieStore.get().clear(false);
        if (callback != null) callback.onReceiveValue(removed);
    }

    public void removeSessionCookies(ValueCallback<Boolean> callback) {
        boolean removed = CookieStore.get().clear(true);
        if (callback != null) callback.onReceiveValue(removed);
    }

    @Deprecated
    public void removeAllCookie() {
        CookieStore.get().clear(false);
    }

    public void flush() {
        CookieStore.get().save();
    }

    public void setAcceptCookie(boolean accept) {
    }

    public boolean acceptCookie() {
        return true;
    }

    public void setAcceptThirdPartyCookies(WebView webview, boolean accept) {
    }
}
