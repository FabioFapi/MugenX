package com.rix.mugenx.core.data

/**
 * Deletes the cookies the extensions keep for their sites (logins, Cloudflare checks), shared with
 * the system WebView on Android: the next requests start as a new visitor.
 */
expect fun clearSiteCookies()
