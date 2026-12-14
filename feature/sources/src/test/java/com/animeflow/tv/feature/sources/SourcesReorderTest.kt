package com.animeflow.tv.feature.sources

import com.animeflow.tv.core.database.SourceRuleEntity
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SourcesReorderTest {

    @Test
    fun `swapRuleOrder moves target up and down cleanly within bounds`() {
        val initial = listOf(
            SourceRuleEntity("A", "1.0", "1", "{}", true, 0),
            SourceRuleEntity("B", "1.0", "2", "{}", true, 1),
            SourceRuleEntity("C", "1.0", "3", "{}", true, 2),
        )

        val movedUp = SourcesViewModel.swapRuleOrder(initial, "B", -1)
        assertThat(movedUp!!.map { it.name }).containsExactly("B", "A", "C").inOrder()

        val movedDown = SourcesViewModel.swapRuleOrder(initial, "B", +1)
        assertThat(movedDown!!.map { it.name }).containsExactly("A", "C", "B").inOrder()

        // Out-of-bounds moves return null
        assertThat(SourcesViewModel.swapRuleOrder(initial, "A", -1)).isNull()
        assertThat(SourcesViewModel.swapRuleOrder(initial, "C", +1)).isNull()
    }
}
