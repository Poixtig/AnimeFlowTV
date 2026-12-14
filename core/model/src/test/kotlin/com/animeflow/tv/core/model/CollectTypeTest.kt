package com.animeflow.tv.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectTypeTest {

    @Test
    fun collectType_matchesBangumiApiValues() {
        assertEquals(CollectType.None, CollectType.fromValue(0))
        assertEquals(CollectType.PlanToWatch, CollectType.fromValue(1))
        assertEquals(CollectType.Watched, CollectType.fromValue(2))
        assertEquals(CollectType.Watching, CollectType.fromValue(3))
        assertEquals(CollectType.OnHold, CollectType.fromValue(4))
        assertEquals(CollectType.Abandoned, CollectType.fromValue(5))
        assertEquals(CollectType.None, CollectType.fromValue(99))

        assertFalse(CollectType.None.isCollected)
        assertTrue(CollectType.Watching.isCollected)
    }
}
