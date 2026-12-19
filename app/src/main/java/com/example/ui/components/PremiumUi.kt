package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight, zero-jank elevated 3D floating card with layered drop shadow
 * and crisp glossy diagonal edge border. Optimized for 60fps/120fps LazyColumn scrolling.
 */
@Composable
fun PremiumElevatedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    elevation: Dp = 10.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    isActive: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val bgBrush = remember(isDark, isActive, accentColor) {
        if (isDark) {
            if (isActive) {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1E294A),
                        Color(0xFF141C35)
                    )
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF161F38),
                        Color(0xFF10172B)
                    )
                )
            }
        } else {
            if (isActive) {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF6EFE4)
                    )
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFAF5EE),
                        Color(0xFFF1E8DB)
                    )
                )
            }
        }
    }

    val borderBrush = remember(isDark, isActive, accentColor) {
        if (isDark) {
            Brush.linearGradient(
                listOf(
                    if (isActive) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                    if (isActive) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f)
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    if (isActive) accentColor.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.9f),
                    accentColor.copy(alpha = if (isActive) 0.16f else 0.08f),
                    Color.Black.copy(alpha = 0.08f)
                )
            )
        }
    }

    val ambientShadow = if (isActive) accentColor.copy(alpha = if (isDark) 0.35f else 0.22f) else Color.Black.copy(alpha = if (isDark) 0.55f else 0.14f)
    val spotShadow = if (isActive) accentColor.copy(alpha = if (isDark) 0.42f else 0.26f) else Color.Black.copy(alpha = if (isDark) 0.65f else 0.18f)

    val interactiveModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = accentColor),
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = if (isActive) elevation + 3.dp else elevation,
                shape = shape,
                ambientColor = ambientShadow,
                spotColor = spotShadow
            )
            .clip(shape)
            .background(bgBrush)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .then(interactiveModifier)
    ) {
        Column(content = content)
    }
}

/**
 * Modern pill-shaped animated toggle switch with glowing halo when enabled.
 * Guarantees 48dp minimum touch target for accessibility.
 */
@Composable
fun GlowingToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "switch_thumb_offset"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(220),
        label = "switch_glow_alpha"
    )
    val trackStart by animateColorAsState(
        targetValue = if (checked) activeColor else if (isDark) Color(0xFF232E4D) else Color(0xFFDAD0C2),
        animationSpec = tween(220),
        label = "switch_track_start"
    )
    val trackEnd by animateColorAsState(
        targetValue = if (checked) activeColor.copy(alpha = 0.8f) else if (isDark) Color(0xFF19223B) else Color(0xFFCBC0B0),
        animationSpec = tween(220),
        label = "switch_track_end"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color(0xFFFFFFFF) else if (isDark) Color(0xFF9EA7C2) else Color(0xFFFBF8F3),
        animationSpec = tween(220),
        label = "switch_thumb_color"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(31.dp)
                .drawBehind {
                    if (glowAlpha > 0.01f) {
                        drawRoundRect(
                            color = activeColor.copy(alpha = 0.34f * glowAlpha),
                            size = size.copy(width = size.width + 6.dp.toPx(), height = size.height + 6.dp.toPx()),
                            topLeft = androidx.compose.ui.geometry.Offset(-3.dp.toPx(), -3.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height, size.height)
                        )
                    }
                }
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(trackStart, trackEnd)))
                .border(
                    width = 1.dp,
                    color = if (checked) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = if (isDark) 0.12f else 0.4f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(25.dp)
                    .shadow(
                        elevation = if (checked) 8.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = if (checked) activeColor else Color.Black,
                        spotColor = if (checked) activeColor else Color.Black
                    )
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

/**
 * Glassmorphic translucent modal dialog overlay rendered inside the app window so the
 * blurred background layer visibly shines through from behind.
 */
@Composable
fun GlassModalOverlay(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val glassBg = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xE61A2544), Color(0xEC10172B)))
    } else {
        Brush.verticalGradient(listOf(Color(0xEEFFFFFF), Color(0xEAF5EDE2)))
    }
    val glassBorder = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (isDark) 0.34f else 0.92f),
            Color.White.copy(alpha = if (isDark) 0.09f else 0.3f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isDark) 0.42f else 0.28f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = Color.Black.copy(alpha = 0.6f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(28.dp))
                .background(glassBg)
                .border(width = 1.2.dp, brush = glassBorder, shape = RoundedCornerShape(28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // absorb clicks inside modal
                )
                .padding(22.dp),
            content = content
        )
    }
}

/**
 * Applies hardware-accelerated frosted backdrop blur on Android 12+ ONLY when a modal/popup
 * is visible, preserving 100% lag-free 60/120fps scrolling when closed.
 */
fun Modifier.backdropBlurIf(active: Boolean, radius: Dp = 18.dp): Modifier {
    return if (active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.blur(radius)
    } else {
        this
    }
}
