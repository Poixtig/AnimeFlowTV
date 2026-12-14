package com.animeflow.tv.feature.home

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Calendar

class HomeWeekdayMappingTest {

    @Test
    fun `maps Monday through Sunday to Bangumi weekday keys 1 to 7`() {
        val monday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14) } // Monday
        val sunday = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 20) } // Sunday

        assertThat(HomeViewModel.currentBangumiWeekdayKey(monday)).isEqualTo("1")
        assertThat(HomeViewModel.currentWeekdayLabel(monday)).isEqualTo("周一")
        assertThat(HomeViewModel.currentBangumiWeekdayKey(sunday)).isEqualTo("7")
        assertThat(HomeViewModel.currentWeekdayLabel(sunday)).isEqualTo("周日")
    }
}
