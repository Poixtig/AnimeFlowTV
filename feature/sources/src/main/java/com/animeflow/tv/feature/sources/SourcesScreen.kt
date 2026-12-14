package com.animeflow.tv.feature.sources

import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.animeflow.tv.core.companion.QrCodeGenerator
import com.animeflow.tv.core.network.RulesMirror
import com.animeflow.tv.core.ui.components.TvActionChip
import com.animeflow.tv.core.ui.components.TvSettingRow
import com.animeflow.tv.core.ui.focus.onTvLongPressOk
import com.animeflow.tv.core.ui.theme.TvColors
import com.animeflow.tv.core.ui.theme.TvOverscanContainer

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SourcesScreen(
    onBack: () -> Unit = {},
    viewModel: SourcesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SourcesEffect.ShowMessage -> {
                    Toast.makeText(context, effect.text, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    BackHandler(enabled = state.reorderingRuleName != null) {
        viewModel.exitReorderMode()
    }

    TvOverscanContainer(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Background)
            .onPreviewKeyEvent { keyEvent ->
                if (state.reorderingRuleName == null || keyEvent.type != KeyEventType.KeyDown) {
                    return@onPreviewKeyEvent false
                }
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        viewModel.moveReorderingRule(-1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        viewModel.moveReorderingRule(+1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        viewModel.exitReorderMode()
                        true
                    }
                    else -> false
                }
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "数据源管理（XPath / API Level 1–3）",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TvColors.TextPrimary,
                )
                TvActionChip(label = "返回", onClick = onBack)
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .focusRestorer()
                    .focusGroup(),
            ) {
                items(SourcesTab.entries, key = { it.name }) { tab ->
                    TvActionChip(
                        label = tab.label,
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            when (state.activeTab) {
                SourcesTab.INSTALLED -> {
                    if (state.reorderingRuleName != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(TvColors.AmberGoldContainer)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "排序模式：正在移动「${state.reorderingRuleName}」— 按上下方向键调整优先级，按确认键完成",
                                style = MaterialTheme.typography.labelLarge,
                                color = TvColors.AmberGold,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (state.installedRules.isEmpty()) {
                        Text(
                            text = "尚未安装数据源规则。请切换到「官方规则仓库」一键安装，或使用「手机扫码导入」。",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TvColors.TextSecondary,
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRestorer(),
                        ) {
                            items(state.installedRules, key = { it.name }) { rule ->
                                val isMoving = state.reorderingRuleName == rule.name
                                TvSettingRow(
                                    title = if (isMoving) "↕ ${rule.name}（排序中）" else rule.name,
                                    subtitle = "版本 ${rule.version.ifBlank { "-" }} · API Level ${rule.apiLevel} · 短按开关 / 长按 OK 排序",
                                    trailingText = if (rule.enabled) "已启用" else "已禁用",
                                    modifier = Modifier.onTvLongPressOk(
                                        onShortClick = { viewModel.toggleEnabled(rule) },
                                        onLongClick = { viewModel.enterReorderMode(rule.name) },
                                    ),
                                    onClick = { viewModel.toggleEnabled(rule) },
                                )
                            }
                        }
                    }
                }

                SourcesTab.OFFICIAL_REPO -> {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.focusRestorer(),
                    ) {
                        items(RulesMirror.entries, key = { it.name }) { mirror ->
                            TvActionChip(
                                label = mirror.label,
                                selected = state.selectedMirror == mirror,
                                onClick = { viewModel.selectMirror(mirror) },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))

                    when {
                        state.isLoadingRepo -> {
                            Text(
                                text = "正在从 ${state.selectedMirror.label} 拉取官方规则仓库...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TvColors.TextSecondary,
                            )
                        }
                        state.repoError != null -> {
                            TvActionChip(
                                label = "${state.repoError} · 点击重试",
                                onClick = viewModel::loadOfficialCatalog,
                            )
                        }
                        else -> {
                            val installedNames = state.installedRules.map { it.name }.toSet()
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusRestorer(),
                            ) {
                                items(state.repoCatalog, key = { it.path }) { item ->
                                    val installed = installedNames.contains(item.name)
                                    TvSettingRow(
                                        title = item.name,
                                        subtitle = "版本 ${item.version} · API Level ${item.api ?: "1"}",
                                        trailingText = if (installed) "更新 / 重装" else "一键安装",
                                        onClick = { viewModel.installFromRepo(item) },
                                    )
                                }
                            }
                        }
                    }
                }

                SourcesTab.SCAN_IMPORT -> {
                    val qrBitmap = remember(state.companionRulesUrl) {
                        if (state.companionRulesUrl.isNotBlank()) {
                            QrCodeGenerator.generateImageBitmap(state.companionRulesUrl, sizePx = 320)
                        } else {
                            null
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(TvColors.Surface)
                            .padding(28.dp),
                        horizontalArrangement = Arrangement.spacedBy(32.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "扫码导入数据源二维码",
                                modifier = Modifier
                                    .size(220.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "手机扫码导入原版 AnimeFlow 数据源",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TvColors.TextPrimary,
                            )
                            Text(
                                text = "局域网地址：${state.companionRulesUrl}",
                                style = MaterialTheme.typography.titleMedium,
                                color = TvColors.AmberGold,
                            )
                            Text(
                                text = "确保手机与电视连接同一 Wi-Fi，扫码后直接粘贴任意 AnimeFlow XPath 或 API Level 1–3 规则 JSON 即可自动校验并同步到电视。",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TvColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
