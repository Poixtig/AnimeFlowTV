package com.animeflow.tv.core.danmaku

import android.graphics.Bitmap
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized bounding box [0..1] representing a detected anime face or upper body
 * used to mask danmaku so subtitles/comments avoid covering characters.
 */
data class FaceMaskRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float,
)

@Serializable
data class FaceModelCatalogEntry(
    val id: String = "",
    val name: String = "",
    val fileName: String = "",
    val url: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
)

/**
 * YOLOv8 LiteRT face/character avoidance post-processor & integrity verifier matching
 * AnimeFlow's exact model contract:
 * - Input: [1, 640, 640, 3] Float32 RGB in [0, 1]
 * - Output: [1, 5, 8400] Float32 (cx, cy, w, h, conf)
 * - Confidence threshold: 0.25, NMS IoU threshold: 0.70
 * - Sampling interval: 200ms (standard) / 333ms (low-power TV box)
 */
object FaceAvoidanceProcessor {
    const val INPUT_SIZE = 640
    const val NUM_ANCHORS = 8400
    const val CONFIDENCE_THRESHOLD = 0.25f
    const val NMS_IOU_THRESHOLD = 0.70f
    const val SAMPLING_STANDARD_MS = 200L
    const val SAMPLING_LOW_POWER_MS = 333L

    /**
     * Decodes a flattened `[5, 8400]` YOLOv8 float output into normalized [FaceMaskRect] boxes
     * with Non-Maximum Suppression.
     */
    fun decodeYoloOutput(
        outputChannelsFirst: Array<FloatArray>,
        confThreshold: Float = CONFIDENCE_THRESHOLD,
        iouThreshold: Float = NMS_IOU_THRESHOLD,
    ): List<FaceMaskRect> {
        if (outputChannelsFirst.size < 5) return emptyList()
        val xs = outputChannelsFirst[0]
        val ys = outputChannelsFirst[1]
        val ws = outputChannelsFirst[2]
        val hs = outputChannelsFirst[3]
        val confs = outputChannelsFirst[4]
        val count = minOf(xs.size, ys.size, ws.size, hs.size, confs.size)

        val candidates = ArrayList<FaceMaskRect>(16)
        for (i in 0 until count) {
            val conf = confs[i]
            if (conf < confThreshold) continue
            val cx = xs[i]
            val cy = ys[i]
            val w = ws[i]
            val h = hs[i]
            // Normalize coordinates whether exported in [0..640] pixels or [0..1]
            val scale = if (cx > 1.5f || cy > 1.5f || w > 1.5f || h > 1.5f) INPUT_SIZE.toFloat() else 1f
            val left = ((cx - w / 2f) / scale).coerceIn(0f, 1f)
            val top = ((cy - h / 2f) / scale).coerceIn(0f, 1f)
            val right = ((cx + w / 2f) / scale).coerceIn(0f, 1f)
            val bottom = ((cy + h / 2f) / scale).coerceIn(0f, 1f)
            if (right > left && bottom > top) {
                candidates.add(FaceMaskRect(left, top, right, bottom, conf))
            }
        }
        return applyNms(candidates, iouThreshold)
    }

    fun applyNms(
        boxes: List<FaceMaskRect>,
        iouThreshold: Float = NMS_IOU_THRESHOLD,
    ): List<FaceMaskRect> {
        val sorted = boxes.sortedByDescending { it.confidence }
        val kept = ArrayList<FaceMaskRect>()
        for (candidate in sorted) {
            val suppressed = kept.any { existing -> computeIoU(existing, candidate) > iouThreshold }
            if (!suppressed) kept.add(candidate)
        }
        return kept
    }

    fun computeIoU(a: FaceMaskRect, b: FaceMaskRect): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        val interArea = max(0f, interRight - interLeft) * max(0f, interBottom - interTop)
        if (interArea <= 0f) return 0f
        val areaA = (a.right - a.left) * (a.bottom - a.top)
        val areaB = (b.right - b.left) * (b.bottom - b.top)
        val union = areaA + areaB - interArea
        return if (union > 0f) interArea / union else 0f
    }

    fun verifySha256(file: File, expectedHex: String): Boolean {
        if (!file.exists() || expectedHex.isBlank()) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(expectedHex.trim(), ignoreCase = true)
    }

    fun preprocessBitmapToRgbFloat(bitmap: Bitmap): FloatArray {
        val scaled = if (bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        }
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        scaled.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        val out = FloatArray(INPUT_SIZE * INPUT_SIZE * 3)
        var offset = 0
        for (px in pixels) {
            out[offset++] = ((px shr 16) and 0xFF) / 255f
            out[offset++] = ((px shr 8) and 0xFF) / 255f
            out[offset++] = (px and 0xFF) / 255f
        }
        return out
    }
}
