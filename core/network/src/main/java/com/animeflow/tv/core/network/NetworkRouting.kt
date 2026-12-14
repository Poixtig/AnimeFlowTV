package com.animeflow.tv.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object NetworkEndpoints {
    const val ANIME_FLOW_BASE_URL = "https://ligg.top"
    const val BGM_NEXT_BASE_URL = "https://next.bgm.tv"
    const val BGM_TV_BASE_URL = "https://bgm.tv"
    const val BGM_CLIENT_ID = "bgm5267694605415a325"
    const val BGM_OAUTH_CALLBACK = "$ANIME_FLOW_BASE_URL/api/oauth/callback"
    const val TRACE_MOE_BASE_URL = "https://api.trace.moe"
    const val PLUGIN_REPO_BASE = "https://raw.githubusercontent.com/openAnimeFlow/animeFlow-assets/main/plugins"
    const val FONT_REPO_BASE = "https://raw.githubusercontent.com/openAnimeFlow/animeFlow-assets/main/fonts-repo"
    const val FACE_MODEL_CATALOG_URL = "https://raw.githubusercontent.com/openAnimeFlow/animeFlow-assets/main/models/catalog.json"
    const val GITHUB_RELEASES_API = "https://api.github.com/repos/Poixtig/AnimeFlowTV/releases?per_page=10"
    const val GITHUB_RELEASES_ATOM = "https://github.com/Poixtig/AnimeFlowTV/releases.atom"
    const val GITHUB_REPO_RELEASES_BASE = "https://github.com/Poixtig/AnimeFlowTV/releases/download"
    const val GH_PROXY_HOST = "gh-proxy.org"
    const val GH_PROXY_COM_HOST = "gh-proxy.com"
    const val GH_FAST_HOST = "ghfast.top"
    const val GH_PROXY_NET_HOST = "ghproxy.net"
    const val CLOUDFLARE_DOH_HOST = "cloudflare-dns.com"
    const val ALIDNS_DOH_ENDPOINT = "https://dns.alidns.com/resolve"
    const val BGM_IMAGE_HOST = "lain.bgm.tv"
    const val CLOUDFLARE_SHARED_ECH_DOMAIN = "crypto.cloudflare.com"
}

enum class RulesMirror(val label: String) {
    GhProxy("GH-Proxy (.org)"),
    GhProxyCom("GH-Proxy (.com)"),
    GhFast("GHFast 镜像"),
    GhProxyNet("GHProxy (.net)"),
    KkGithub("KKGitHub 镜像"),
    JsDelivr("jsDelivr CDN"),
    Direct("GitHub 直连");

    fun resolveUrl(originalUrl: String): String = when (this) {
        GhProxy -> "https://${NetworkEndpoints.GH_PROXY_HOST}/$originalUrl"
        GhProxyCom -> "https://${NetworkEndpoints.GH_PROXY_COM_HOST}/$originalUrl"
        GhFast -> "https://${NetworkEndpoints.GH_FAST_HOST}/$originalUrl"
        GhProxyNet -> "https://${NetworkEndpoints.GH_PROXY_NET_HOST}/$originalUrl"
        KkGithub -> toKkGithubUrl(originalUrl)
        JsDelivr -> toJsDelivrUrl(originalUrl)
        Direct -> originalUrl
    }

    companion object {
        fun fromName(name: String?): RulesMirror =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: GhProxy

        fun orderedReleaseMirrors(preferred: RulesMirror): List<RulesMirror> {
            val baseOrder = listOf(GhProxy, GhProxyCom, GhFast, GhProxyNet, KkGithub, Direct)
            val start = if (preferred == JsDelivr) GhProxy else preferred
            return (listOf(start) + baseOrder).distinct()
        }

        fun toKkGithubUrl(url: String): String {
            return when {
                url.startsWith("https://raw.githubusercontent.com/") ->
                    url.replaceFirst("https://raw.githubusercontent.com/", "https://raw.kkgithub.com/")
                url.startsWith("https://api.github.com/") ->
                    url.replaceFirst("https://api.github.com/", "https://api.kkgithub.com/")
                url.startsWith("https://github.com/") ->
                    url.replaceFirst("https://github.com/", "https://kkgithub.com/")
                else -> url
            }
        }

        fun toJsDelivrUrl(url: String): String {
            val uri = runCatching { URI(url) }.getOrNull() ?: return url
            val segments = uri.path.trim('/').split('/').filter { it.isNotEmpty() }
            if (uri.host != "raw.githubusercontent.com" || segments.size < 4) {
                return if (uri.host == "github.com" || uri.host == "api.github.com") {
                    "https://${NetworkEndpoints.GH_PROXY_HOST}/$url"
                } else {
                    url
                }
            }
            val owner = segments[0]
            val repo = segments[1]
            val branch = segments[2]
            val rest = segments.drop(3).joinToString("/")
            val query = uri.rawQuery?.let { "?$it" }.orEmpty()
            return "https://cdn.jsdelivr.net/gh/$owner/$repo@$branch/$rest$query"
        }
    }
}

/**
 * Cloudflare IPv4 whitelist and DoH/Preferred-IP DNS resolver matching
 * lib/core/network/flow/flow_endpoint_candidates.dart & flow_doh_resolver.dart.
 */
object CloudflareIpWhitelist {
    private val octetRegex = Regex("^(0|[1-9][0-9]{0,2})$")

    // Cloudflare official IPv4 proxy ranges (excludes private, loopback, link-local, multicast)
    private val ranges: List<Pair<Long, Int>> = listOf(
        0xADF53000L to 20, // 173.245.48.0/20
        0x6715F400L to 22, // 103.21.244.0/22
        0x6716C800L to 22, // 103.22.200.0/22
        0x671F0400L to 22, // 103.31.4.0/22
        0x8D654000L to 18, // 141.101.64.0/18
        0x6CA2C000L to 18, // 108.162.192.0/18
        0xBE5DF000L to 20, // 190.93.240.0/20
        0xBC726000L to 20, // 188.114.96.0/20
        0xC5EAF000L to 22, // 197.234.240.0/22
        0xC6298000L to 17, // 198.41.128.0/17
        0xA29E0000L to 15, // 162.158.0.0/15
        0x68100000L to 13, // 104.16.0.0/13
        0x68180000L to 14, // 104.24.0.0/14
        0xAC400000L to 13, // 172.64.0.0/13
        0x83004800L to 22, // 131.0.72.0/22
    )

    fun isAllowed(address: String): Boolean {
        val value = ipv4ToLong(address.trim()) ?: return false
        return ranges.any { (network, prefix) ->
            val mask = (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
            (value and mask) == (network and mask)
        }
    }

    fun parseCandidates(text: String): List<String> {
        val normalized = text.removePrefix("\uFEFF")
        return normalized.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && isAllowed(it) }
            .distinct()
            .toList()
    }

    private fun ipv4ToLong(ip: String): Long? {
        val parts = ip.split('.')
        if (parts.size != 4) return null
        var acc = 0L
        for (part in parts) {
            if (!octetRegex.matches(part)) return null
            val num = part.toIntOrNull() ?: return null
            if (num > 255) return null
            acc = (acc shl 8) or num.toLong()
        }
        return acc
    }
}

data class EchImageRouteConfig(
    val enabled: Boolean = true,
    val dohEndpoint: String = NetworkEndpoints.ALIDNS_DOH_ENDPOINT,
    val configDomains: Map<String, String> = mapOf(
        NetworkEndpoints.BGM_IMAGE_HOST to NetworkEndpoints.CLOUDFLARE_SHARED_ECH_DOMAIN,
    ),
    val fixedIpOverrides: Map<String, List<String>> = emptyMap(),
)

/**
 * Custom OkHttp Dns supporting:
 * 1. Preferred verified Cloudflare IPs for `ligg.top`
 * 2. Cloudflare DoH (`1.1.1.1` / `1.0.0.1`) fallback with TTL cache (15..600s)
 * 3. System DNS final fallback
 */
class FlowSmartDns(
    private val json: Json,
    private val preferredFlowIpsProvider: () -> List<String> = { emptyList() },
    private val fixedOverridesProvider: () -> Map<String, List<String>> = { emptyMap() },
) : Dns {

    private data class CachedEntry(val addresses: List<InetAddress>, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, CachedEntry>()

    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .dns(
                object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        return when (hostname) {
                            NetworkEndpoints.CLOUDFLARE_DOH_HOST -> listOf(
                                InetAddress.getByName("1.1.1.1"),
                                InetAddress.getByName("1.0.0.1"),
                            )
                            "dns.alidns.com" -> listOf(
                                InetAddress.getByName("223.5.5.5"),
                                InetAddress.getByName("223.6.6.6"),
                            )
                            else -> Dns.SYSTEM.lookup(hostname)
                        }
                    }
                },
            )
            .build()
    }

    private val cloudflareProxiedHosts = setOf(
        "api.bgm.tv",
        "next.bgm.tv",
        "bgm.tv",
        "lain.bgm.tv",
        "ligg.top",
        "chii.in",
    )

    private val cloudflareFallbackIps = listOf(
        "104.26.8.23",
        "104.26.9.23",
        "172.67.73.67",
        "104.16.132.229",
        "104.16.133.229",
    )

    private fun isCloudflareProxiedHost(hostname: String): Boolean {
        val lower = hostname.lowercase()
        return lower in cloudflareProxiedHosts || lower.endsWith(".bgm.tv")
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val fixed = fixedOverridesProvider()[hostname].orEmpty()
        if (fixed.isNotEmpty()) {
            return fixed.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
                .ifEmpty { sortIpv4First(Dns.SYSTEM.lookup(hostname)) }
        }

        val isCfHost = isCloudflareProxiedHost(hostname)
        if (isCfHost) {
            val preferred = preferredFlowIpsProvider().filter(CloudflareIpWhitelist::isAllowed)
            if (preferred.isNotEmpty()) {
                return preferred.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }
                    .ifEmpty { fallbackCloudflareAddresses() }
            }
        }

        val now = System.currentTimeMillis()
        cache[hostname]?.takeIf { it.expiresAtMs > now }?.let { return it.addresses }

        if (isCfHost) {
            // Mainland China DNS (including AliDNS) returns poisoned Twitter IPs (e.g. 104.244.46.71)
            // for *.bgm.tv; query Cloudflare DoH first, validate against Cloudflare IP ranges,
            // and fall back directly to verified Cloudflare Anycast edge IPs instead of poisoned DNS.
            val cfResolved = resolveViaDohEndpoint(
                hostname = hostname,
                endpointBase = "https://${NetworkEndpoints.CLOUDFLARE_DOH_HOST}/dns-query",
                requireCloudflareWhitelist = true,
            )
            if (cfResolved.isNotEmpty()) {
                com.animeflow.tv.core.model.AppLogBuffer.log(
                    "FlowSmartDns",
                    "$hostname -> CF DoH: ${cfResolved.joinToString { it.hostAddress.orEmpty() }}",
                )
                return cfResolved
            }

            val fallback = fallbackCloudflareAddresses()
            cache[hostname] = CachedEntry(fallback, now + 120_000L)
            com.animeflow.tv.core.model.AppLogBuffer.log(
                "FlowSmartDns",
                "$hostname -> CF Anycast 内置优选: ${fallback.joinToString { it.hostAddress.orEmpty() }}",
            )
            return fallback
        }

        val aliResolved = resolveViaDohEndpoint(
            hostname = hostname,
            endpointBase = NetworkEndpoints.ALIDNS_DOH_ENDPOINT,
            requireCloudflareWhitelist = false,
        )
        if (aliResolved.isNotEmpty()) {
            return aliResolved
        }

        val cfResolved = resolveViaDohEndpoint(
            hostname = hostname,
            endpointBase = "https://${NetworkEndpoints.CLOUDFLARE_DOH_HOST}/dns-query",
            requireCloudflareWhitelist = false,
        )
        if (cfResolved.isNotEmpty()) {
            return cfResolved
        }

        return sortIpv4First(Dns.SYSTEM.lookup(hostname))
    }

    private fun fallbackCloudflareAddresses(): List<InetAddress> =
        cloudflareFallbackIps.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }

    private fun sortIpv4First(addresses: List<InetAddress>): List<InetAddress> {
        return addresses.sortedBy { if (it is java.net.Inet4Address) 0 else 1 }
    }

    private fun resolveViaDohEndpoint(
        hostname: String,
        endpointBase: String,
        requireCloudflareWhitelist: Boolean,
    ): List<InetAddress> {
        val results = mutableListOf<InetAddress>()
        var minTtl = 600L
        val url = "$endpointBase?name=$hostname&type=A".toHttpUrlOrNull() ?: return emptyList()
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .build()
        runCatching {
            dohClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                if (obj["Status"]?.jsonPrimitive?.intOrNull != 0) return@use
                val answers = obj["Answer"]?.jsonArray ?: return@use
                for (ans in answers) {
                    val rec = ans.jsonObject
                    if (rec["type"]?.jsonPrimitive?.intOrNull != 1) continue
                    val data = rec["data"]?.jsonPrimitive?.content ?: continue
                    if (requireCloudflareWhitelist && !CloudflareIpWhitelist.isAllowed(data)) continue
                    val ttl = rec["TTL"]?.jsonPrimitive?.intOrNull?.toLong()
                    runCatching { InetAddress.getByName(data) }.getOrNull()?.let { addr ->
                        results.add(addr)
                        if (ttl != null && ttl in 1 until minTtl) {
                            minTtl = ttl
                        }
                    }
                }
            }
        }
        val distinct = sortIpv4First(results.distinct())
        if (distinct.isNotEmpty()) {
            val ttlSec = minTtl.coerceIn(15L, 600L)
            cache[hostname] = CachedEntry(distinct, System.currentTimeMillis() + ttlSec * 1000L)
        }
        return distinct
    }
}
