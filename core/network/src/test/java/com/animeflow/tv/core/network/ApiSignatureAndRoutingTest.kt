package com.animeflow.tv.core.network

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64

class ApiSignatureAndRoutingTest {

    @Test
    fun `generateSignature matches SHA-256 Base64 specification`() {
        val appId = "tv-app-01"
        val secret = "s3cr3t-key"
        val path = "api/v1/danmaku"
        val ts = 1735689600L

        val expectedRaw = "${appId}${ts}/api/v1/danmaku${secret}"
        val expectedDigest = MessageDigest.getInstance("SHA-256")
            .digest(expectedRaw.toByteArray(Charsets.UTF_8))
        val expected = Base64.getEncoder().encodeToString(expectedDigest)

        val actual = ApiSignature.generateSignature(
            appId = appId,
            secret = secret,
            path = path,
            timestampSeconds = ts,
            base64Encoder = { bytes -> Base64.getEncoder().encodeToString(bytes) },
        )

        assertThat(actual).isEqualTo(expected)
    }

    @Test
    fun `buildHeaders normalizes leading slash and sets required X-Auth headers`() {
        val creds = AnimeFlowCredentials("demo", "secret")
        val headers = ApiSignature.buildHeaders(
            credentials = creds,
            path = "api/v1/account/me",
            timestampSeconds = 1700000000L,
            base64Encoder = { bytes -> Base64.getEncoder().encodeToString(bytes) },
        )

        assertThat(headers["X-Auth"]).isEqualTo("1")
        assertThat(headers["X-AppId"]).isEqualTo("demo")
        assertThat(headers["X-Timestamp"]).isEqualTo("1700000000")
        assertThat(headers["X-Signature"]).isNotEmpty()
    }

    @Test
    fun `RulesMirror resolves ghProxy jsDelivr and direct URLs accurately`() {
        val raw = "https://raw.githubusercontent.com/openAnimeFlow/animeFlow-assets/main/plugins/index.json"

        assertThat(RulesMirror.GhProxy.resolveUrl(raw))
            .isEqualTo("https://gh-proxy.org/$raw")
        assertThat(RulesMirror.JsDelivr.resolveUrl(raw))
            .isEqualTo("https://cdn.jsdelivr.net/gh/openAnimeFlow/animeFlow-assets@main/plugins/index.json")
        assertThat(RulesMirror.Direct.resolveUrl(raw))
            .isEqualTo(raw)
    }

    @Test
    fun `CloudflareIpWhitelist accepts Cloudflare CIDRs and rejects private or non-CF IPs`() {
        assertThat(CloudflareIpWhitelist.isAllowed("104.16.132.229")).isTrue()
        assertThat(CloudflareIpWhitelist.isAllowed("172.64.155.1")).isTrue()
        assertThat(CloudflareIpWhitelist.isAllowed("127.0.0.1")).isFalse()
        assertThat(CloudflareIpWhitelist.isAllowed("192.168.1.10")).isFalse()
        assertThat(CloudflareIpWhitelist.isAllowed("8.8.8.8")).isFalse()

        val parsed = CloudflareIpWhitelist.parseCandidates(
            "\uFEFF104.16.132.229\n192.168.0.1\n104.16.132.229\n172.64.155.1\n",
        )
        assertThat(parsed).containsExactly("104.16.132.229", "172.64.155.1").inOrder()
    }
}
