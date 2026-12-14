package com.animeflow.tv.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.animeflow.tv.core.ui.focus.onTvLongPressOk
import com.animeflow.tv.core.ui.theme.TvColors

/**
 * tvOS 26 aspect-ratio-safe 2:3 poster card:
 * 16dp corners, specular hairline border, 1.07x focus scale with crisp white ring & soft glow.
 */
@Composable
fun TvPosterCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    imageUrl: String? = null,
    ratingText: String? = null,
    badgeText: String? = null,
    progressFraction: Float? = null,
    cardWidth: Dp = 166.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }
    val dimAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0.90f,
        label = "posterDim",
    )

    val interactionModifier = if (onLongClick != null) {
        modifier
            .width(cardWidth)
            .onFocusChanged { isFocused = it.isFocused }
            .onTvLongPressOk(onShortClick = onClick, onLongClick = onLongClick)
    } else {
        modifier
            .width(cardWidth)
            .onFocusChanged { isFocused = it.isFocused }
    }

    Column(modifier = interactionModifier) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = TvColors.SurfaceElevated,
                focusedContainerColor = TvColors.SurfaceVariant,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
            border = ClickableSurfaceDefaults.border(
                border = Border(
                    border = BorderStroke(1.dp, TvColors.GlassHairline),
                    shape = RoundedCornerShape(16.dp),
                ),
                focusedBorder = Border(
                    border = BorderStroke(2.5.dp, TvColors.FocusRing),
                    shape = RoundedCornerShape(16.dp),
                ),
            ),
            glow = ClickableSurfaceDefaults.glow(
                focusedGlow = Glow(
                    elevationColor = TvColors.FocusGlow,
                    elevation = 16.dp,
                ),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(dimAlpha),
            ) {
                if (!imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(TvColors.SurfaceVariant, TvColors.Surface),
                                ),
                            ),
                    )
                }

                if (!ratingText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(TvColors.GlassSurface)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = ratingText,
                            style = MaterialTheme.typography.labelMedium,
                            color = TvColors.AmberGold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (!badgeText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(TvColors.ScrimDark)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = TvColors.TextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(Alignment.BottomCenter)
                            .background(TvColors.GlassHairline),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .height(4.dp)
                                .background(TvColors.FocusRing),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isFocused) TvColors.TextPrimary else TvColors.TextSecondary,
            fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = TvColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * tvOS 26 16:9 widescreen "Up Next / Continue Watching" card.
 */
@Composable
fun TvWidescreenCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    progressFraction: Float? = null,
    badgeText: String? = null,
    cardWidth: Dp = 280.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    var isFocused by remember { mutableStateOf(false) }

    val baseModifier = if (onLongClick != null) {
        modifier
            .width(cardWidth)
            .onFocusChanged { isFocused = it.isFocused }
            .onTvLongPressOk(onShortClick = onClick, onLongClick = onLongClick)
    } else {
        modifier
            .width(cardWidth)
            .onFocusChanged { isFocused = it.isFocused }
    }

    Column(modifier = baseModifier) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = TvColors.SurfaceElevated,
                focusedContainerColor = TvColors.SurfaceVariant,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            border = ClickableSurfaceDefaults.border(
                border = Border(
                    border = BorderStroke(1.dp, TvColors.GlassHairline),
                    shape = RoundedCornerShape(16.dp),
                ),
                focusedBorder = Border(
                    border = BorderStroke(2.5.dp, TvColors.FocusRing),
                    shape = RoundedCornerShape(16.dp),
                ),
            ),
            glow = ClickableSurfaceDefaults.glow(
                focusedGlow = Glow(elevationColor = TvColors.FocusGlow, elevation = 16.dp),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, TvColors.ScrimDark))),
                )
                if (!badgeText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(TvColors.GlassSurface)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = TvColors.TextPrimary,
                        )
                    }
                }
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .align(Alignment.BottomCenter)
                            .background(TvColors.GlassHairline),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                                .height(4.dp)
                                .background(TvColors.FocusRing),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isFocused) TvColors.TextPrimary else TvColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = TvColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * tvOS 26 Liquid Glass Pill:
 * Translucent glass at rest, pure-white pill with dark ink & soft glow on focus.
 */
@Composable
fun TvActionChip(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) TvColors.GlassSelected else TvColors.GlassSurface,
            focusedContainerColor = TvColors.FocusRing,
            contentColor = if (selected) TvColors.TextPrimary else TvColors.TextSecondary,
            focusedContentColor = TvColors.OnPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) TvColors.Primary else TvColors.GlassSpecularBorder,
                ),
                shape = RoundedCornerShape(999.dp),
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, TvColors.FocusRing),
                shape = RoundedCornerShape(999.dp),
            ),
        ),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = TvColors.FocusGlow, elevation = 12.dp),
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

/**
 * Focusable setting row for dual-pane TV settings & menus.
 */
@Composable
fun TvSettingRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvColors.Surface,
            focusedContainerColor = TvColors.SurfaceVariant,
            contentColor = TvColors.TextPrimary,
            focusedContentColor = TvColors.TextPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, TvColors.GlassHairline),
                shape = RoundedCornerShape(14.dp),
            ),
            focusedBorder = Border(
                border = BorderStroke(2.dp, TvColors.FocusRing),
                shape = RoundedCornerShape(14.dp),
            ),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TvColors.TextPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = TvColors.TextMuted,
                    )
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = TvColors.Primary,
                )
            }
        }
    }
}

/**
 * Lightweight skeleton card for loading states without expensive shimmer shaders.
 */
@Composable
fun TvSkeletonCard(
    modifier: Modifier = Modifier,
    cardWidth: Dp = 166.dp,
) {
    Column(modifier = modifier.width(cardWidth)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp))
                .background(TvColors.SurfaceElevated),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(TvColors.SurfaceElevated),
        )
    }
}
