package com.animeflow.tv.core.network

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppUpdateAndMirrorTest {

    @Test
    fun `VersionComparator handles alpha beta rc and stable tags correctly`() {
        assertThat(VersionComparator.isNewer("v1.0.0-alpha03", "1.0.0-alpha02")).isTrue()
        assertThat(VersionComparator.isNewer("v1.0.0-alpha03", "1.0.0-alpha03")).isFalse()
        assertThat(VersionComparator.isNewer("v1.0.0-beta01", "1.0.0-alpha99")).isTrue()
        assertThat(VersionComparator.isNewer("v1.0.0-rc01", "1.0.0-beta02")).isTrue()
        assertThat(VersionComparator.isNewer("v1.0.0", "1.0.0-rc05")).isTrue()
        assertThat(VersionComparator.isNewer("v1.0.1-alpha01", "1.0.0")).isTrue()
    }

    @Test
    fun `RulesMirror resolves all domestic mirrors for GitHub release and raw URLs`() {
        val releaseUrl = "https://github.com/Poixtig/AnimeFlowTV/releases/download/v1.0.0-alpha03/AnimeFlowTV.apk"
        assertThat(RulesMirror.GhProxy.resolveUrl(releaseUrl))
            .isEqualTo("https://gh-proxy.org/$releaseUrl")
        assertThat(RulesMirror.GhProxyCom.resolveUrl(releaseUrl))
            .isEqualTo("https://gh-proxy.com/$releaseUrl")
        assertThat(RulesMirror.GhFast.resolveUrl(releaseUrl))
            .isEqualTo("https://ghfast.top/$releaseUrl")
        assertThat(RulesMirror.GhProxyNet.resolveUrl(releaseUrl))
            .isEqualTo("https://ghproxy.net/$releaseUrl")
        assertThat(RulesMirror.KkGithub.resolveUrl(releaseUrl))
            .isEqualTo("https://kkgithub.com/Poixtig/AnimeFlowTV/releases/download/v1.0.0-alpha03/AnimeFlowTV.apk")
        assertThat(RulesMirror.Direct.resolveUrl(releaseUrl))
            .isEqualTo(releaseUrl)
    }

    @Test
    fun `orderedReleaseMirrors prioritizes preferred mirror and skips jsDelivr`() {
        val ordered = RulesMirror.orderedReleaseMirrors(RulesMirror.GhFast)
        assertThat(ordered.first()).isEqualTo(RulesMirror.GhFast)
        assertThat(ordered).doesNotContain(RulesMirror.JsDelivr)
        assertThat(ordered.last()).isEqualTo(RulesMirror.Direct)
    }
}
