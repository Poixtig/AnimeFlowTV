package com.animeflow.tv.feature.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.animeflow.tv.core.companion.LanCompanionServer
import com.animeflow.tv.core.database.SourceRuleDao
import com.animeflow.tv.core.database.SourceRuleEntity
import com.animeflow.tv.core.model.PluginCatalogItem
import com.animeflow.tv.core.model.RuleApiLevel
import com.animeflow.tv.core.model.RuleCompatibility
import com.animeflow.tv.core.network.NetworkEndpoints
import com.animeflow.tv.core.network.RulesMirror
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

enum class SourcesTab(val label: String) {
    INSTALLED("已安装数据源"),
    OFFICIAL_REPO("官方规则仓库"),
    SCAN_IMPORT("手机扫码导入"),
}

data class SourcesUiState(
    val activeTab: SourcesTab = SourcesTab.INSTALLED,
    val installedRules: List<SourceRuleEntity> = emptyList(),
    val reorderingRuleName: String? = null,
    val selectedMirror: RulesMirror = RulesMirror.GhProxy,
    val isLoadingRepo: Boolean = false,
    val repoError: String? = null,
    val repoCatalog: List<PluginCatalogItem> = emptyList(),
    val companionRulesUrl: String = "",
)

sealed interface SourcesEffect {
    data class ShowMessage(val text: String) : SourcesEffect
}

@HiltViewModel
class SourcesViewModel @Inject constructor(
    private val sourceRuleDao: SourceRuleDao,
    private val companionServer: LanCompanionServer,
    private val json: Json,
) : ViewModel() {

    private val httpClient = OkHttpClient()

    private val _uiState = MutableStateFlow(SourcesUiState())
    val uiState: StateFlow<SourcesUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<SourcesEffect>()
    val effects: SharedFlow<SourcesEffect> = _effects.asSharedFlow()

    init {
        companionServer.start()
        _uiState.update { it.copy(companionRulesUrl = companionServer.routeUrl("rules")) }
        viewModelScope.launch {
            sourceRuleDao.observeAll().collect { rules ->
                _uiState.update { it.copy(installedRules = rules) }
            }
        }
    }

    fun selectTab(tab: SourcesTab) {
        _uiState.update { it.copy(activeTab = tab, reorderingRuleName = null) }
        if (tab == SourcesTab.OFFICIAL_REPO && _uiState.value.repoCatalog.isEmpty()) {
            loadOfficialCatalog()
        }
    }

    fun selectMirror(mirror: RulesMirror) {
        _uiState.update { it.copy(selectedMirror = mirror) }
        loadOfficialCatalog()
    }

    fun toggleEnabled(rule: SourceRuleEntity) {
        viewModelScope.launch {
            sourceRuleDao.setEnabled(rule.name, !rule.enabled)
        }
    }

    fun deleteRule(rule: SourceRuleEntity) {
        viewModelScope.launch {
            sourceRuleDao.deleteByName(rule.name)
            _effects.emit(SourcesEffect.ShowMessage("已删除数据源：${rule.name}"))
        }
    }

    fun enterReorderMode(ruleName: String) {
        _uiState.update { it.copy(reorderingRuleName = ruleName) }
    }

    fun exitReorderMode() {
        _uiState.update { it.copy(reorderingRuleName = null) }
    }

    fun moveReorderingRule(delta: Int) {
        val targetName = _uiState.value.reorderingRuleName ?: return
        val current = _uiState.value.installedRules
        val swapped = swapRuleOrder(current, targetName, delta) ?: return
        viewModelScope.launch {
            swapped.forEachIndexed { idx, entity ->
                sourceRuleDao.updateSortOrder(entity.name, idx)
            }
        }
    }

    fun loadOfficialCatalog() {
        val mirror = _uiState.value.selectedMirror
        val url = mirror.resolveUrl("${NetworkEndpoints.PLUGIN_REPO_BASE}/index.json")
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepo = true, repoError = null) }
            runCatching {
                val raw = fetchText(url)
                json.decodeFromString(ListSerializer(PluginCatalogItem.serializer()), raw)
            }.onSuccess { list ->
                _uiState.update { it.copy(isLoadingRepo = false, repoCatalog = list) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoadingRepo = false, repoError = err.message ?: "拉取官方规则索引失败，请尝试切换镜像源")
                }
            }
        }
    }

    fun installFromRepo(item: PluginCatalogItem) {
        if (RuleApiLevel.check(item.api) != RuleCompatibility.Compatible) {
            viewModelScope.launch {
                _effects.emit(SourcesEffect.ShowMessage("规则 ${item.name} 需要更高版本客户端"))
            }
            return
        }
        val mirror = _uiState.value.selectedMirror
        val cleanPath = item.path.trimStart('/')
        val url = mirror.resolveUrl("${NetworkEndpoints.PLUGIN_REPO_BASE}/$cleanPath")
        viewModelScope.launch {
            runCatching {
                val rawJson = fetchText(url)
                val parsed = LanCompanionServer.validateRuleJson(rawJson, json)
                    ?: error("规则校验失败")
                val nextOrder = _uiState.value.installedRules.size
                sourceRuleDao.upsert(
                    SourceRuleEntity(
                        name = parsed.name,
                        version = parsed.version.ifBlank { item.version },
                        apiLevel = parsed.api,
                        rawJson = rawJson,
                        enabled = true,
                        sortOrder = nextOrder,
                    ),
                )
                parsed.name
            }.onSuccess { name ->
                _effects.emit(SourcesEffect.ShowMessage("已安装数据源：$name"))
            }.onFailure { err ->
                _effects.emit(SourcesEffect.ShowMessage("安装失败：${err.message}"))
            }
        }
    }

    private suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
    }

    companion object {
        fun swapRuleOrder(
            rules: List<SourceRuleEntity>,
            ruleName: String,
            delta: Int,
        ): List<SourceRuleEntity>? {
            val idx = rules.indexOfFirst { it.name == ruleName }
            if (idx < 0) return null
            val targetIdx = idx + delta
            if (targetIdx !in rules.indices) return null
            val mutable = rules.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(targetIdx, item)
            return mutable
        }
    }
}
