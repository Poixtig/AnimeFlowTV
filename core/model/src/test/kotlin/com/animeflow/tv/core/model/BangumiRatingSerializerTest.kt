package com.animeflow.tv.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BangumiRatingSerializerTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    @Test
    fun deserializesBothArrayAndObjectRatingCounts() {
        val nextBgmPayload = """
            {
              "rank": 403,
              "total": 1200,
              "score": 8.4,
              "count": [8, 7, 8, 26, 79]
            }
        """.trimIndent()
        val parsedArray = json.decodeFromString(BgmRating.serializer(), nextBgmPayload)
        assertEquals(8.4, parsedArray.score, 0.0001)
        assertEquals(8, parsedArray.count["1"])
        assertEquals(79, parsedArray.count["5"])

        val v0Payload = """
            {
              "rank": 12,
              "total": 5000,
              "score": 8.9,
              "count": {"1": 10, "10": 1500}
            }
        """.trimIndent()
        val parsedObj = json.decodeFromString(BgmRating.serializer(), v0Payload)
        assertEquals(10, parsedObj.count["1"])
        assertEquals(1500, parsedObj.count["10"])
    }
}
