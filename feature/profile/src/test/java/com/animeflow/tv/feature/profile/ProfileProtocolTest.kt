package com.animeflow.tv.feature.profile

import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.model.CollectionConflictItem
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProfileProtocolTest {

    @Test
    fun buildBangumiAuthorizeUrlMatchesProtocolSpec() {
        val url = buildBangumiAuthorizeUrl("sess_abc_123")
        assertThat(url).startsWith("https://bgm.tv/oauth/authorize?")
        assertThat(url).contains("response_type=code")
        assertThat(url).contains("client_id=bgm5267694605415a325")
        assertThat(url).contains("redirect_uri=https%3A%2F%2Fligg.top%2Fapi%2Foauth%2Fcallback")
        assertThat(url).contains("state=sess_abc_123")
    }

    @Test
    fun buildConflictResolutionRequestRespectsOverridesAndDefaults() {
        val conflicts = listOf(
            CollectionConflictItem(
                conflictId = 101L,
                subjectId = 4001,
                localType = CollectType.Watching.value,
                remoteType = CollectType.Watched.value,
                conflictVersion = 3,
            ),
            CollectionConflictItem(
                conflictId = 102L,
                subjectId = 4002,
                localType = CollectType.PlanToWatch.value,
                remoteType = CollectType.OnHold.value,
                conflictVersion = 5,
            ),
        )

        val request = buildConflictResolutionRequest(
            conflicts = conflicts,
            selections = mapOf(101L to CollectType.Watching.value),
            requestId = "req-fixed-1",
        )

        assertThat(request.requestId).isEqualTo("req-fixed-1")
        assertThat(request.items).hasSize(2)
        assertThat(request.items[0].conflictId).isEqualTo(101L)
        assertThat(request.items[0].conflictVersion).isEqualTo(3)
        assertThat(request.items[0].selectedType).isEqualTo(CollectType.Watching.value)
        // Second item unselected -> defaults to remoteType (OnHold = 4)
        assertThat(request.items[1].conflictId).isEqualTo(102L)
        assertThat(request.items[1].conflictVersion).isEqualTo(5)
        assertThat(request.items[1].selectedType).isEqualTo(CollectType.OnHold.value)
    }
}
