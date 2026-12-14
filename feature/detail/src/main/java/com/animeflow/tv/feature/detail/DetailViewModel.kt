package com.animeflow.tv.feature.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.database.LocalCollectionDao
import com.animeflow.tv.core.database.LocalCollectionEntity
import com.animeflow.tv.core.database.PlayHistoryDao
import com.animeflow.tv.core.database.PlayHistoryEntity
import com.animeflow.tv.core.model.BgmCharacter
import com.animeflow.tv.core.model.BgmComment
import com.animeflow.tv.core.model.BgmEpisode
import com.animeflow.tv.core.model.BgmRecommendation
import com.animeflow.tv.core.model.BgmRelationItem
import com.animeflow.tv.core.model.BgmStaffPerson
import com.animeflow.tv.core.model.BgmSubject
import com.animeflow.tv.core.model.CollectType
import com.animeflow.tv.core.network.AnimeFlowService
import com.animeflow.tv.core.network.BangumiGateway
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject

data class DetailUiState(
    val subjectId: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val subject: BgmSubject? = null,
    val episodes: List<BgmEpisode> = emptyList(),
    val characters: List<BgmCharacter> = emptyList(),
    val staff: List<BgmStaffPerson> = emptyList(),
    val comments: List<BgmComment> = emptyList(),
    val relations: List<BgmRelationItem> = emptyList(),
    val recommendations: List<BgmRecommendation> = emptyList(),
    val collectType: CollectType = CollectType.None,
    val playHistory: PlayHistoryEntity? = null,
)

sealed interface DetailEffect {
    data class ShowMessage(val text: String) : DetailEffect
}

@HiltViewModel
class DetailViewModel @Inject constructor(
    private val service: AnimeFlowService,
    private val gateway: BangumiGateway,
    private val localCollectionDao: LocalCollectionDao,
    private val playHistoryDao: PlayHistoryDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<DetailEffect>()
    val effects: SharedFlow<DetailEffect> = _effects.asSharedFlow()

    fun loadSubject(subjectId: Int) {
        if (subjectId <= 0) return
        if (_uiState.value.subjectId == subjectId && _uiState.value.subject != null) return

        viewModelScope.launch {
            _uiState.update { DetailUiState(subjectId = subjectId, isLoading = true) }
            runCatching {
                coroutineScope {
                    val subjectDef = async { gateway.getSubjectDetail(subjectId) }
                    val episodesDef = async { runCatching { gateway.getSubjectEpisodes(subjectId) }.getOrNull() }
                    val charsDef = async { runCatching { gateway.getSubjectCharacters(subjectId) }.getOrNull() }
                    val staffDef = async { runCatching { gateway.getSubjectStaff(subjectId) }.getOrNull() }
                    val commentsDef = async { runCatching { gateway.getSubjectComments(subjectId) }.getOrNull() }
                    val relationsDef = async { runCatching { gateway.getSubjectRelations(subjectId) }.getOrNull() }
                    val recsDef = async { runCatching { gateway.getSubjectRecommendations(subjectId) }.getOrNull() }
                    val localColDef = async { localCollectionDao.getBySubjectId(subjectId) }
                    val historyDef = async { playHistoryDao.getBySubjectId(subjectId) }

                    val subject = subjectDef.await()
                    val episodes = episodesDef.await()?.data.orEmpty().sortedBy { it.sort }
                    val chars = charsDef.await()?.data.orEmpty()
                    val staff = staffDef.await()?.data.orEmpty()
                    val comments = commentsDef.await()?.data.orEmpty()
                    val relations = relationsDef.await()?.data.orEmpty()
                    val recs = recsDef.await().orEmpty()
                    val localCol = localColDef.await()
                    val history = historyDef.await()

                    val resolvedCollect = when {
                        localCol != null && !localCol.cancelledLocally -> CollectType.fromValue(localCol.collectType)
                        subject?.interest != null -> CollectType.fromValue(subject.interest!!.type)
                        else -> CollectType.None
                    }

                    DetailUiState(
                        subjectId = subjectId,
                        isLoading = false,
                        subject = subject,
                        episodes = episodes,
                        characters = chars,
                        staff = staff,
                        comments = comments,
                        relations = relations,
                        recommendations = recs,
                        collectType = resolvedCollect,
                        playHistory = history,
                    )
                }
            }.onSuccess { loaded ->
                _uiState.value = loaded
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "番剧详情加载失败")
                }
            }
        }
    }

    fun updateCollectType(type: CollectType) {
        val subject = _uiState.value.subject ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(collectType = type) }
            if (type == CollectType.None) {
                localCollectionDao.markCancelled(subject.id)
                runCatching { service.cancelCollection(subject.id) }
                _effects.emit(DetailEffect.ShowMessage("已取消收藏"))
            } else {
                localCollectionDao.upsert(
                    LocalCollectionEntity(
                        subjectId = subject.id,
                        subjectName = subject.displayTitle,
                        cover = subject.images?.bestPoster.orEmpty(),
                        collectType = type.value,
                        cancelledLocally = false,
                    ),
                )
                runCatching {
                    service.updateCollection(
                        subjectId = subject.id,
                        body = mapOf("type" to JsonPrimitive(type.value)),
                    )
                }
                _effects.emit(DetailEffect.ShowMessage("已标记为「${type.label}」"))
            }
        }
    }

    fun toggleEpisodeWatched(episode: BgmEpisode) {
        val nextWatched = !episode.watched
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    episodes = state.episodes.map { ep ->
                        if (ep.id == episode.id) ep.copy(watched = nextWatched) else ep
                    },
                )
            }
            runCatching {
                service.updateEpisodeWatched(
                    episodeId = episode.id,
                    body = mapOf("watched" to nextWatched),
                )
            }
            val label = if (nextWatched) "已看" else "未看"
            _effects.emit(DetailEffect.ShowMessage("第 ${episode.sort.toInt()} 话已标记为$label"))
        }
    }

    fun markAllWatched() {
        val subjectId = _uiState.value.subjectId
        if (subjectId <= 0) return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(episodes = state.episodes.map { it.copy(watched = true) })
            }
            runCatching { service.markAllEpisodesWatched(subjectId) }
            _effects.emit(DetailEffect.ShowMessage("已将全部剧集标记为已看"))
        }
    }
}
