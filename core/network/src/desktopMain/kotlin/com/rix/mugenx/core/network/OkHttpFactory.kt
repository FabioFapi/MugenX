package com.rix.mugenx.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.logging.HttpLoggingInterceptor

/**
 * The app's OkHttp client (identical on Android and desktop: both are JVMs) and the Ktor client
 * built on it. DNS resolution goes through the DNS-over-HTTPS service chosen in the settings, or
 * the system resolver; the user agent and the verbose log of the settings apply to every request.
 * The log never shows keys: neither the query and header ones nor those in the path of a private Worker.
 */

internal object OkHttpFactory {
    fun okHttpClient(settingsRepository: SettingsRepository): OkHttpClient {
        val logging = HttpLoggingInterceptor { HttpLoggingInterceptor.Logger.DEFAULT.log(hideAccessKeys(it)) }.apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactQueryParams("api_key")
            listOf("Authorization", "Cookie", "Set-Cookie", "apikey", "X-Api-Key").forEach(::redactHeader)
        }
        val bootstrap = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val userAgent = settingsRepository.preferences.value.userAgent
                val request = chain.request()
                if (userAgent == null || request.header("User-Agent") != null) {
                    chain.proceed(request)
                } else {
                    chain.proceed(request.newBuilder().header("User-Agent", userAgent).build())
                }
            }
            .addInterceptor { chain ->
                logging.level = if (settingsRepository.preferences.value.verboseNetworkLog) {
                    HttpLoggingInterceptor.Level.HEADERS
                } else {
                    HttpLoggingInterceptor.Level.BASIC
                }
                logging.intercept(chain)
            }
            .build()
        return bootstrap.newBuilder()
            .dns(SettingsDns(settingsRepository, bootstrap))
            .build()
    }

    fun ktorClient(okHttpClient: OkHttpClient, json: Json): HttpClient = HttpClient(OkHttp) {
        engine { preconfigured = okHttpClient }
        install(ContentNegotiation) { json(json) }
        expectSuccess = false
    }
}

internal fun hideAccessKeys(message: String): String = message.replace(WORKER_KEY, "$1██")

private val WORKER_KEY = Regex("""(\.workers\.dev/)[^/?\s]{12,}""")

private class SettingsDns(
    private val settings: SettingsRepository,
    private val bootstrapClient: OkHttpClient,
) : Dns {
    private val resolvers = ConcurrentHashMap<DnsProviderOption, Dns>()

    override fun lookup(hostname: String): List<InetAddress> {
        val option = settings.preferences.value.dnsProvider
        val dns = resolvers.getOrPut(option) { create(option) }
        return dns.lookup(hostname)
    }

    private fun create(option: DnsProviderOption): Dns = when (option) {
        DnsProviderOption.SYSTEM -> Dns.SYSTEM
        DnsProviderOption.CLOUDFLARE -> dnsOverHttps("https://1.1.1.1/dns-query", "1.1.1.1", "1.0.0.1")
        DnsProviderOption.GOOGLE -> dnsOverHttps("https://8.8.8.8/dns-query", "8.8.8.8", "8.8.4.4")
        DnsProviderOption.ADGUARD -> dnsOverHttps("https://dns.adguard-dns.com/dns-query", "94.140.14.14", "94.140.15.15")
        DnsProviderOption.DNS_WATCH -> dnsOverHttps("https://resolver2.dns.watch/dns-query", "84.200.69.80", "84.200.70.40")
        DnsProviderOption.QUAD9 -> dnsOverHttps("https://dns.quad9.net/dns-query", "9.9.9.9", "149.112.112.112")
        DnsProviderOption.DNS_SB -> dnsOverHttps("https://doh.dns.sb/dns-query", "185.222.222.222", "45.11.45.11")
        DnsProviderOption.CANADIAN_SHIELD -> dnsOverHttps("https://private.canadianshield.cira.ca/dns-query", "149.112.121.10", "149.112.122.10")
    }

    private fun dnsOverHttps(url: String, vararg bootstrapIps: String): Dns =
        DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(url.toHttpUrl())
            .bootstrapDnsHosts(bootstrapIps.map { InetAddress.getByName(it) })
            .build()
}
