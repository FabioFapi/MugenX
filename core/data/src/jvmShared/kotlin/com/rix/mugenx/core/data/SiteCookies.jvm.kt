package com.rix.mugenx.core.data

import android.webkit.CookieManager

actual fun clearSiteCookies() {
    runCatching {
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
    }
}
