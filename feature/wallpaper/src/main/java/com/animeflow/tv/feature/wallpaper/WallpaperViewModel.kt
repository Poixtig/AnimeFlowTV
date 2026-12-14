package com.animeflow.tv.feature.wallpaper

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.model.WallpaperItem
import com.animeflow.tv.core.network.AnimeFlowService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class WallpaperTab(val label: String, val sortParam: String) {
    Heat("热门壁纸", "heat"),
    Latest("最新壁纸", "latest"),
    Favorites("我的收藏", "favorites"),
}

data class WallpaperUiState(
    val selectedTab: WallpaperTab = WallpaperTab.Heat,
    val items: List<WallpaperItem> = emptyList(),
    val page: Int = 1,
    val hasMore: Boolean = true,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val screensaverIndex: Int? = null,
    val statusMessage: String? = null,
)

@HiltViewModel
class WallpaperViewModel @Inject constructor(
    private val api: AnimeFlowService,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WallpaperUiState())
    val uiState: StateFlow<WallpaperUiState> = _uiState.asStateFlow()

    init {
        loadPage(tab = WallpaperTab.Heat, page = 1, append = false)
    }

    fun selectTab(tab: WallpaperTab) {
        if (_uiState.value.selectedTab == tab && _uiState.value.items.isNotEmpty()) return
        _uiState.update { it.copy(selectedTab = tab, screensaverIndex = null, statusMessage = null) }
        loadPage(tab = tab, page = 1, append = false)
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        loadPage(tab = current.selectedTab, page = current.page + 1, append = true)
    }

    private fun loadPage(tab: WallpaperTab, page: Int, append: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                if (append) it.copy(isLoadingMore = true) else it.copy(isLoading = true, statusMessage = null)
            }
            val result = runCatching {
                if (tab == WallpaperTab.Favorites) {
                    api.getFavoriteWallpapers(page = page, pageSize = 24).data
                } else {
                    api.getWallpapers(sort = tab.sortParam, page = page, pageSize = 24).data
                }
            }.getOrNull()

            if (result == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        statusMessage = if (tab == WallpaperTab.Favorites) {
                            "请先登录账号以查看壁纸收藏"
                        } else {
                            "壁纸列表加载失败，请检查网络连接"
                        },
                    )
                }
                return@launch
            }

            val merged = if (append) {
                (_uiState.value.items + result.items).distinctBy { it.subjectId to it.imageUrl }
            } else {
                result.items
            }
            _uiState.update {
                it.copy(
                    items = merged,
                    page = page,
                    hasMore = merged.size < result.total && result.items.isNotEmpty(),
                    isLoading = false,
                    isLoadingMore = false,
                )
            }
        }
    }

    fun toggleFavorite(item: WallpaperItem) {
        val targetFav = !item.favorited
        // Optimistic update
        _uiState.update { state ->
            state.copy(
                items = state.items.map {
                    if (it.subjectId == item.subjectId && it.imageUrl == item.imageUrl) {
                        it.copy(favorited = targetFav)
                    } else {
                        it
                    }
                },
            )
        }
        viewModelScope.launch {
            val ok = runCatching {
                if (targetFav) {
                    api.favoriteWallpaper(item.subjectId)
                } else {
                    api.unfavoriteWallpaper(item.subjectId)
                }
                true
            }.getOrDefault(false)

            if (!ok) {
                // Rollback on failure
                _uiState.update { state ->
                    state.copy(
                        items = state.items.map {
                            if (it.subjectId == item.subjectId && it.imageUrl == item.imageUrl) {
                                it.copy(favorited = !targetFav)
                            } else {
                                it
                            }
                        },
                        statusMessage = "收藏操作失败，请确认已登录账号",
                    )
                }
            } else {
                _uiState.update {
                    it.copy(statusMessage = if (targetFav) "已收藏到我的壁纸库" else "已取消收藏")
                }
            }
        }
    }

    fun openScreensaver(index: Int = 0) {
        val list = _uiState.value.items
        if (list.isEmpty()) return
        _uiState.update { it.copy(screensaverIndex = index.coerceIn(0, list.lastIndex)) }
    }

    fun stepScreensaver(delta: Int) {
        val list = _uiState.value.items
        val current = _uiState.value.screensaverIndex ?: return
        if (list.isEmpty()) return
        val next = (current + delta).floorMod(list.size)
        _uiState.update { it.copy(screensaverIndex = next) }
    }

    fun exitScreensaver() {
        _uiState.update { it.copy(screensaverIndex = null) }
    }
}

private fun Int.floorMod(mod: Int): Int = ((this % mod) + mod) % mod
