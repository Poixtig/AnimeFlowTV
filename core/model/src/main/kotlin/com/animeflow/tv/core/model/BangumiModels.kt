package com.animeflow.tv.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class BgmImages(
    val large: String? = null,
    val common: String? = null,
    val medium: String? = null,
    val small: String? = null,
    val grid: String? = null,
) {
    val bestPoster: String? get() = large ?: common ?: medium ?: small ?: grid
}

object BgmRatingCountSerializer : KSerializer<Map<String, Int>> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BgmRatingCount")

    override fun deserialize(decoder: Decoder): Map<String, Int> {
        val jsonDecoder = decoder as? JsonDecoder ?: return emptyMap()
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonObject -> element.mapNotNull { (k, v) ->
                v.jsonPrimitive.intOrNull?.let { k to it }
            }.toMap()
            is JsonArray -> element.mapIndexedNotNull { index, v ->
                v.jsonPrimitive.intOrNull?.let { (index + 1).toString() to it }
            }.toMap()
            else -> emptyMap()
        }
    }

    override fun serialize(encoder: Encoder, value: Map<String, Int>) {
        val jsonEncoder = encoder as? JsonEncoder ?: return
        val obj = JsonObject(value.mapValues { JsonPrimitive(it.value) })
        jsonEncoder.encodeJsonElement(obj)
    }
}

@Serializable
data class BgmRating(
    val rank: Int = 0,
    val total: Int = 0,
    val score: Double = 0.0,
    @Serializable(with = BgmRatingCountSerializer::class)
    val count: Map<String, Int> = emptyMap(),
)

@Serializable
data class BgmTag(
    val name: String = "",
    val count: Int = 0,
)

@Serializable
data class BgmInterest(
    val type: Int = 0,
    val rate: Int = 0,
    val comment: String? = null,
    val private: Boolean = false,
    val epStatus: Int = 0,
)

@Serializable
data class BgmSubject(
    val id: Int = 0,
    val name: String = "",
    val nameCN: String = "",
    @SerialName("name_cn") val nameCnSnake: String = "",
    val summary: String = "",
    val date: String = "",
    val images: BgmImages? = null,
    val rating: BgmRating? = null,
    val eps: Int = 0,
    val totalEpisodes: Int = 0,
    val tags: List<BgmTag> = emptyList(),
    val interest: BgmInterest? = null,
) {
    val displayTitle: String
        get() = nameCN.ifBlank { nameCnSnake.ifBlank { name } }
}

@Serializable
data class BgmSubjectPage(
    val data: List<BgmSubject> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmHotEntry(
    val subject: BgmSubject,
    val count: Int = 0,
)

@Serializable
data class BgmHotPage(
    val data: List<BgmHotEntry> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmCalendarEntry(
    val subject: BgmSubject,
    val watchers: Int = 0,
)

@Serializable
data class BgmEpisode(
    val id: Int = 0,
    val subjectID: Int = 0,
    val sort: Double = 0.0,
    val ep: Double = 0.0,
    val type: Int = 0,
    val name: String = "",
    val nameCN: String = "",
    val airdate: String = "",
    val duration: String = "",
    val desc: String = "",
    val status: String = "",
    val watched: Boolean = false,
) {
    val displayTitle: String get() = nameCN.ifBlank { name.ifBlank { "第 ${sort.toInt()} 话" } }
}

@Serializable
data class BgmEpisodePage(
    val data: List<BgmEpisode> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmActor(
    val id: Int = 0,
    val name: String = "",
    val nameCN: String = "",
    val images: BgmImages? = null,
)

@Serializable
data class BgmCharacter(
    val id: Int = 0,
    val name: String = "",
    val nameCN: String = "",
    val relation: String = "",
    val images: BgmImages? = null,
    val actors: List<BgmActor> = emptyList(),
)

@Serializable
data class BgmCharacterPage(
    val data: List<BgmCharacter> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmStaffPerson(
    val id: Int = 0,
    val name: String = "",
    val nameCN: String = "",
    val relation: String = "",
    val images: BgmImages? = null,
)

@Serializable
data class BgmStaffPage(
    val data: List<BgmStaffPerson> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmCommentUser(
    val id: Int = 0,
    val username: String = "",
    val nickname: String = "",
    val avatar: BgmImages? = null,
)

@Serializable
data class BgmComment(
    val id: Int = 0,
    val rate: Int = 0,
    val comment: String = "",
    val updatedAt: Long = 0L,
    val user: BgmCommentUser? = null,
)

@Serializable
data class BgmCommentPage(
    val data: List<BgmComment> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmRelationItem(
    val subject: BgmSubject,
    val relation: String = "",
)

@Serializable
data class BgmRelationPage(
    val data: List<BgmRelationItem> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class BgmRecommendation(
    val id: Int = 0,
    val name: String = "",
    val nameCn: String = "",
    val cover: String? = null,
    val score: Double = 0.0,
)

@Serializable
data class BgmUserCollectionEntry(
    val subjectId: Int = 0,
    val type: Int = 0,
    val rate: Int = 0,
    val epStatus: Int = 0,
    val updatedAt: Long = 0L,
    val subject: BgmSubject? = null,
)

@Serializable
data class BgmUserCollectionPage(
    val data: List<BgmUserCollectionEntry> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class SearchSuggestionItem(
    val id: Int = 0,
    val name: String = "",
    val nameCn: String = "",
)

@Serializable
data class SearchSuggestionsResponse(
    val data: List<SearchSuggestionItem> = emptyList(),
)

@Serializable
data class TraceMoeTitle(
    val native: String? = null,
    val romaji: String? = null,
    val chinese: String? = null,
    val english: String? = null,
) {
    val bestTitle: String get() = chinese ?: native ?: romaji ?: english ?: "未知番剧"
}

@Serializable
data class TraceMoeAnilist(
    val id: Int? = null,
    val title: TraceMoeTitle? = null,
    val isAdult: Boolean = false,
)

@Serializable
data class TraceMoeResult(
    val anilist: TraceMoeAnilist? = null,
    val filename: String? = null,
    val episode: JsonElement? = null,
    val from: Double? = null,
    val to: Double? = null,
    val similarity: Double = 0.0,
    val video: String? = null,
    val image: String? = null,
)

@Serializable
data class TraceMoeResponse(
    val frameCount: Int? = null,
    val error: String? = null,
    val result: List<TraceMoeResult> = emptyList(),
)
