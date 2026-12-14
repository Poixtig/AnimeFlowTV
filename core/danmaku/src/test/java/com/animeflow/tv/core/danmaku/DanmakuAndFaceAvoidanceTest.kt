package com.animeflow.tv.core.danmaku

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DanmakuAndFaceAvoidanceTest {

    @Test
    fun `SimpleTraditionalConverter normalizes traditional ACG phrases to simplified Chinese`() {
        val converted = SimpleTraditionalConverter.toSimplified("經費燃燒！這動畫的彈幕真雙廚狂喜")
        assertThat(converted).isEqualTo("经费燃烧！这动画的弹幕真双厨狂喜")
    }

    @Test
    fun `FaceAvoidanceProcessor decodes YOLOv8 channels-first output and applies NMS`() {
        // 3 anchors: two overlapping high-conf boxes and one below threshold (0.10)
        val output = arrayOf(
            floatArrayOf(320f, 325f, 100f), // cx
            floatArrayOf(320f, 322f, 100f), // cy
            floatArrayOf(128f, 128f, 64f),  // w
            floatArrayOf(128f, 128f, 64f),  // h
            floatArrayOf(0.88f, 0.72f, 0.10f), // conf
        )
        val boxes = FaceAvoidanceProcessor.decodeYoloOutput(output)
        assertThat(boxes).hasSize(1)
        val box = boxes.first()
        assertThat(box.confidence).isWithin(0.001f).of(0.88f)
        assertThat(box.left).isWithin(0.01f).of(0.4f)
        assertThat(box.right).isWithin(0.01f).of(0.6f)
    }
}
