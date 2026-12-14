package com.animeflow.tv.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.animeflow.tv.core.model.FlowToken
import com.animeflow.tv.core.network.FlowTokenStore
import com.animeflow.tv.core.network.RulesMirror
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.animeFlowSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "animeflow_tv_settings",
)

data class AppSettingsSnapshot(
    val overscanHorizontalDp: Int = 48,
    val overscanVerticalDp: Int = 27,
    val playerEngine: String = "media3", // media3 | libmpv
    val upscalePreset: String = "off", // off | low_power | lightweight | efficiency | quality
    val autoNextEpisode: Boolean = true,
    val showMiniProgressBar: Boolean = true,
    val showOnlineWatchersBadge: Boolean = true,
    val danmakuEnabled: Boolean = true,
    val danmakuOpacity: Float = 0.85f,
    val danmakuFontSizeSp: Int = 20,
    val danmakuSpeed: Float = 1.0f,
    val danmakuAreaFraction: Float = 0.75f,
    val danmakuStrokeWidth: Float = 2.0f,
    val danmakuDenseMode: Boolean = false,
    val danmakuChineseMode: String = "none", // none | s2t | t2s
    val danmakuFaceAvoidance: Boolean = false,
    val echEnabled: Boolean = true,
    val preferredFlowIpEnabled: Boolean = true,
    val rulesMirror: RulesMirror = RulesMirror.GhProxy,
    val downloadDirectoryUri: String = "",
)

class AppSettingsStore(
    context: Context,
    private val json: Json,
) : FlowTokenStore {

    private val store = context.animeFlowSettingsStore

    val settings: Flow<AppSettingsSnapshot> = store.data.map { prefs ->
        AppSettingsSnapshot(
            overscanHorizontalDp = prefs[KEY_OVERSCAN_H] ?: 48,
            overscanVerticalDp = prefs[KEY_OVERSCAN_V] ?: 27,
            playerEngine = prefs[KEY_PLAYER_ENGINE] ?: "media3",
            upscalePreset = prefs[KEY_UPSCALE_PRESET] ?: "off",
            autoNextEpisode = prefs[KEY_AUTO_NEXT] ?: true,
            showMiniProgressBar = prefs[KEY_MINI_PROGRESS] ?: true,
            showOnlineWatchersBadge = prefs[KEY_WATCHERS_BADGE] ?: true,
            danmakuEnabled = prefs[KEY_DANMAKU_ENABLED] ?: true,
            danmakuOpacity = prefs[KEY_DANMAKU_OPACITY] ?: 0.85f,
            danmakuFontSizeSp = prefs[KEY_DANMAKU_FONT_SIZE] ?: 20,
            danmakuSpeed = prefs[KEY_DANMAKU_SPEED] ?: 1.0f,
            danmakuAreaFraction = prefs[KEY_DANMAKU_AREA] ?: 0.75f,
            danmakuStrokeWidth = prefs[KEY_DANMAKU_STROKE] ?: 2.0f,
            danmakuDenseMode = prefs[KEY_DANMAKU_DENSE] ?: false,
            danmakuChineseMode = prefs[KEY_DANMAKU_CHINESE] ?: "none",
            danmakuFaceAvoidance = prefs[KEY_DANMAKU_FACE_AVOID] ?: false,
            echEnabled = prefs[KEY_ECH_ENABLED] ?: true,
            preferredFlowIpEnabled = prefs[KEY_PREFERRED_IP_ENABLED] ?: true,
            rulesMirror = RulesMirror.fromName(prefs[KEY_RULES_MIRROR]),
            downloadDirectoryUri = prefs[KEY_DOWNLOAD_DIR_URI] ?: "",
        )
    }

    suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit(block)
    }

    suspend fun getOrCreateVisitorId(): String = getOrCreateId(KEY_VISITOR_ID, "v")

    suspend fun getOrCreatePresenceId(): String = getOrCreateId(KEY_PRESENCE_ID, "p")

    private suspend fun getOrCreateId(key: Preferences.Key<String>, prefix: String): String {
        val existing = store.data.first()[key]
        if (!existing.isNullOrBlank()) return existing
        val created = "${prefix}_${UUID.randomUUID()}"
        store.edit { it[key] = created }
        return created
    }

    override suspend fun getToken(): FlowToken? {
        val raw = store.data.first()[KEY_FLOW_TOKEN_JSON] ?: return null
        return runCatching { json.decodeFromString(FlowToken.serializer(), raw) }.getOrNull()
    }

    override suspend fun saveToken(token: FlowToken) {
        store.edit { it[KEY_FLOW_TOKEN_JSON] = json.encodeToString(FlowToken.serializer(), token) }
    }

    override suspend fun clearToken() {
        store.edit { it.remove(KEY_FLOW_TOKEN_JSON) }
    }

    companion object {
        val KEY_OVERSCAN_H = intPreferencesKey("overscan_h")
        val KEY_OVERSCAN_V = intPreferencesKey("overscan_v")
        val KEY_PLAYER_ENGINE = stringPreferencesKey("player_engine")
        val KEY_UPSCALE_PRESET = stringPreferencesKey("upscale_preset")
        val KEY_AUTO_NEXT = booleanPreferencesKey("auto_next")
        val KEY_MINI_PROGRESS = booleanPreferencesKey("mini_progress")
        val KEY_WATCHERS_BADGE = booleanPreferencesKey("watchers_badge")
        val KEY_DANMAKU_ENABLED = booleanPreferencesKey("danmaku_enabled")
        val KEY_DANMAKU_OPACITY = floatPreferencesKey("danmaku_opacity")
        val KEY_DANMAKU_FONT_SIZE = intPreferencesKey("danmaku_font_size")
        val KEY_DANMAKU_SPEED = floatPreferencesKey("danmaku_speed")
        val KEY_DANMAKU_AREA = floatPreferencesKey("danmaku_area")
        val KEY_DANMAKU_STROKE = floatPreferencesKey("danmaku_stroke")
        val KEY_DANMAKU_DENSE = booleanPreferencesKey("danmaku_dense")
        val KEY_DANMAKU_CHINESE = stringPreferencesKey("danmaku_chinese")
        val KEY_DANMAKU_FACE_AVOID = booleanPreferencesKey("danmaku_face_avoid")
        val KEY_ECH_ENABLED = booleanPreferencesKey("ech_enabled")
        val KEY_PREFERRED_IP_ENABLED = booleanPreferencesKey("preferred_ip_enabled")
        val KEY_RULES_MIRROR = stringPreferencesKey("rules_mirror")
        val KEY_DOWNLOAD_DIR_URI = stringPreferencesKey("download_dir_uri")
        val KEY_VISITOR_ID = stringPreferencesKey("visitor_id")
        val KEY_PRESENCE_ID = stringPreferencesKey("presence_id")
        val KEY_FLOW_TOKEN_JSON = stringPreferencesKey("flow_token_json")
    }
}
