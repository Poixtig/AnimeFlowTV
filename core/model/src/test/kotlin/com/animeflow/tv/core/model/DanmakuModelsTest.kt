package com.animeflow.tv.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DanmakuModelsTest {

    @Test
    fun `fromRaw parses scroll danmaku with ARGB color and optional bgmUserId`() {
        val item = DanmakuItem.fromRaw(
            m = "名场面打卡",
            p = "123.45,1,16777215,Bilibili,88421",
        )
        assertNotNull(item)
        assertEquals("名场面打卡", item!!.message)
        assertEquals(123.45, item.timeSeconds, 0.001)
        assertEquals(DanmakuType.SCROLL, item.type)
        assertEquals(0xFFFFFFFF.toInt(), item.colorArgb)
        assertEquals(0xFFFFFF, item.rgb24)
        assertEquals("Bilibili", item.source)
        assertEquals(88421, item.bgmUserId)
    }

    @Test
    fun `fromRaw masks color to 24-bit RGB and forces opaque alpha`() {
        val item = DanmakuItem.fromRaw(
            m = "底部字幕",
            p = "42.0,4,16096779,Gamer",
        )
        assertNotNull(item)
        assertEquals(DanmakuType.BOTTOM, item!!.type)
        assertEquals(0xF59E0B, item.rgb24)
        assertEquals(0xFFF59E0B.toInt(), item.colorArgb)
        assertNull(item.bgmUserId)
    }

    @Test
    fun `fromRaw rejects malformed metadata`() {
        assertNull(DanmakuItem.fromRaw("bad", "10.0,1"))
        assertNull(DanmakuItem.fromRaw("bad", "nan,1,16777215,DanDan"))
    }
}
