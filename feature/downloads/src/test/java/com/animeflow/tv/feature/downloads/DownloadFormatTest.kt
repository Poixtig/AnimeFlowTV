package com.animeflow.tv.feature.downloads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DownloadFormatTest {

    @Test
    fun formatByteSizeCoversBytesKbMbGb() {
        assertThat(formatByteSize(0L)).isEqualTo("0 B")
        assertThat(formatByteSize(512_000L)).isEqualTo("500.0 KB")
        assertThat(formatByteSize(104_857_600L)).isEqualTo("100.0 MB")
        assertThat(formatByteSize(1_610_612_736L)).isEqualTo("1.50 GB")
    }

    @Test
    fun nextDownloadStatusTogglesActiveAndPaused() {
        assertThat(nextDownloadStatusOnToggle("DOWNLOADING")).isEqualTo("PAUSED")
        assertThat(nextDownloadStatusOnToggle("QUEUED")).isEqualTo("PAUSED")
        assertThat(nextDownloadStatusOnToggle("PAUSED")).isEqualTo("QUEUED")
        assertThat(nextDownloadStatusOnToggle("FAILED")).isEqualTo("QUEUED")
        assertThat(nextDownloadStatusOnToggle("COMPLETED")).isEqualTo("COMPLETED")
    }
}
