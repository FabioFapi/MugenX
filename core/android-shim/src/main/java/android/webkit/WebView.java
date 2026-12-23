package android.webkit;

/**
 * There is no WebView on desktop: the class exists so extensions that mention it still load, and
 * creating one fails, which fails only the call that needed it.
 */
public class WebView extends android.view.View {
    public WebView(android.content.Context context) {
        throw new UnsupportedOperationException("WebView is not available on desktop");
    }
}
