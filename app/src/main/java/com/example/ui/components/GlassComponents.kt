package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.GlassEffectMode
import com.example.model.ProbeStatus
import com.example.ui.theme.AuroraBlue
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraIndigo
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.LocalGlassEffectMode
import com.example.ui.theme.LocalIsDarkTheme

/**
 * Lightweight, GPU-cached aurora mesh backdrop designed for Liquid Glass surfaces.
 * Uses drawWithCache so brushes are only rebuilt when viewport size or theme changes.
 */
@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val glassMode = LocalGlassEffectMode.current
    val baseColor = MaterialTheme.colorScheme.background

    if (glassMode == GlassEffectMode.LIGHT) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = if (isDark) {
                            listOf(baseColor, Color(0xFF0A1426))
                        } else {
                            listOf(baseColor, Color(0xFFE3EEF9))
                        }
                    )
                ),
            content = content
        )
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val topLeftBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraCyan.copy(alpha = 0.30f), Color.Transparent)
                    } else {
                        listOf(AuroraCyan.copy(alpha = 0.22f), Color.Transparent)
                    },
                    center = Offset(w * 0.12f, h * 0.06f),
                    radius = maxOf(w, h) * 0.60f
                )
                val midRightBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraBlue.copy(alpha = 0.28f), Color.Transparent)
                    } else {
                        listOf(AuroraBlue.copy(alpha = 0.18f), Color.Transparent)
                    },
                    center = Offset(w * 0.94f, h * 0.32f),
                    radius = maxOf(w, h) * 0.56f
                )
                val centerPrismBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraIndigo.copy(alpha = 0.20f), Color.Transparent)
                    } else {
                        listOf(AuroraCyan.copy(alpha = 0.12f), Color.Transparent)
                    },
                    center = Offset(w * 0.52f, h * 0.50f),
                    radius = maxOf(w, h) * 0.48f
                )
                val bottomTealBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraTeal.copy(alpha = 0.22f), Color.Transparent)
                    } else {
                        listOf(AuroraTeal.copy(alpha = 0.16f), Color.Transparent)
                    },
                    center = Offset(w * 0.22f, h * 0.88f),
                    radius = maxOf(w, h) * 0.58f
                )
                val deepCornerBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraIndigo.copy(alpha = 0.20f), Color.Transparent)
                    } else {
                        listOf(AuroraIndigo.copy(alpha = 0.11f), Color.Transparent)
                    },
                    center = Offset(w * 0.88f, h * 0.92f),
                    radius = maxOf(w, h) * 0.46f
                )
                val diagonalGlassBand = Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.035f),
                            AuroraCyan.copy(alpha = 0.045f),
                            Color.Transparent
                        )
                    } else {
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0.18f),
                            Color.Transparent
                        )
                    },
                    start = Offset(0f, h * 0.18f),
                    end = Offset(w, h * 0.72f)
                )
                onDrawBehind {
                    drawRect(brush = topLeftBloom)
                    drawRect(brush = midRightBloom)
                    drawRect(brush = centerPrismBloom)
                    drawRect(brush = bottomTealBloom)
                    drawRect(brush = deepCornerBloom)
                    drawRect(brush = diagonalGlassBand)
                }
            },
        content = content
    )
}

/**
 * High-performance Liquid Glass card with translucent depth gradient,
 * specular top-edge sheen, and hairline directional rim light.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    accentColor: Color? = null,
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val isLightMode = LocalGlassEffectMode.current == GlassEffectMode.LIGHT

    if (isLightMode) {
        val simpleFill = when {
            accentColor != null -> accentColor.copy(alpha = if (isDark) 0.16f else 0.10f)
            isDark -> Color(0xCC101B2E)
            else -> Color(0xE6FFFFFF)
        }
        val simpleBorder = when {
            accentColor != null -> accentColor.copy(alpha = if (isDark) 0.50f else 0.40f)
            isDark -> Color.White.copy(alpha = 0.14f)
            else -> Color(0xFF94A3B8).copy(alpha = 0.25f)
        }
        val lightMod = modifier
            .clip(shape)
            .background(simpleFill)
            .border(width = 1.dp, color = simpleBorder, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = accentColor ?: MaterialTheme.colorScheme.primary),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
        Column(modifier = lightMod, content = content)
        return
    }

    val fillBrush = remember(isDark, accentColor) {
        when {
            accentColor != null && isDark -> Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.25f),
                    Color(0xC20D1A32),
                    accentColor.copy(alpha = 0.12f)
                )
            )
            accentColor != null && !isDark -> Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.18f),
                    Color(0xDCFFFFFF),
                    accentColor.copy(alpha = 0.09f)
                )
            )
            isDark -> Brush.linearGradient(
                colors = listOf(
                    Color(0x3DFFFFFF),
                    Color(0x1C9DD4FF),
                    Color(0x1C0A152B)
                )
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    Color(0xF0FFFFFF),
                    Color(0xD2ECF5FF),
                    Color(0xC2DFEDF9)
                )
            )
        }
    }

    val rimBrush = remember(isDark, accentColor) {
        val topHighlight = when {
            accentColor != null -> accentColor.copy(alpha = if (isDark) 0.78f else 0.65f)
            isDark -> Color.White.copy(alpha = 0.46f)
            else -> Color.White.copy(alpha = 0.98f)
        }
        val midEdge = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.62f)
        val bottomEdge = when {
            accentColor != null -> accentColor.copy(alpha = if (isDark) 0.30f else 0.22f)
            isDark -> Color(0xFF7DD3FC).copy(alpha = 0.22f)
            else -> Color(0xFF64748B).copy(alpha = 0.22f)
        }
        Brush.linearGradient(
            colors = listOf(topHighlight, midEdge, bottomEdge)
        )
    }

    val causticTint = accentColor ?: AuroraCyan
    val sheenColor = if (isDark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.68f)
    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null
    val isPressed = interactionSource?.collectIsPressedAsState()?.value == true
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glass_card_press_scale"
    )
    val baseModifier = modifier
        .then(
            if (interactionSource != null) {
                Modifier.graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
            } else {
                Modifier
            }
        )
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = if (isDark) Color(0xFF000000) else Color(0xFF334155).copy(alpha = 0.24f),
                    spotColor = causticTint.copy(alpha = if (isDark) 0.34f else 0.20f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(brush = fillBrush)
        .drawWithCache {
            val w = size.width
            val h = size.height
            // Extra Layer 1: Curved overhead specular dome simulating thick glass lens
            val specularDome = Brush.radialGradient(
                colors = listOf(sheenColor, Color.Transparent),
                center = Offset(w * 0.22f, -h * 0.08f),
                radius = maxOf(w * 0.72f, h * 0.95f)
            )
            // Extra Layer 2: Soft vertical frost veil fading gently from the top rim
            val topFrostVeil = Brush.verticalGradient(
                colors = listOf(
                    if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.45f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = h * 0.38f
            )
            // Extra Layer 3: Opposite-corner internal caustic glow
            val bottomCaustic = Brush.radialGradient(
                colors = listOf(
                    causticTint.copy(alpha = if (isDark) 0.16f else 0.10f),
                    Color.Transparent
                ),
                center = Offset(w * 0.90f, h * 1.06f),
                radius = maxOf(w * 0.56f, h * 0.85f)
            )
            // Extra Layer 4: Crisp top & subtle bottom specular edge glint lines
            val topEdgeGlint = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    if (isDark) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.95f),
                    if (isDark) causticTint.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.70f),
                    Color.Transparent
                )
            )
            val bottomEdgeGlint = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    causticTint.copy(alpha = if (isDark) 0.22f else 0.14f),
                    Color.Transparent
                )
            )
            val edgeStrokePx = 1.4.dp.toPx()
            onDrawBehind {
                drawRect(brush = specularDome)
                drawRect(brush = topFrostVeil)
                drawRect(brush = bottomCaustic)
                drawRect(
                    brush = topEdgeGlint,
                    topLeft = Offset(0f, 0f),
                    size = androidx.compose.ui.geometry.Size(w, edgeStrokePx)
                )
                drawRect(
                    brush = bottomEdgeGlint,
                    topLeft = Offset(0f, (h - edgeStrokePx).coerceAtLeast(0f)),
                    size = androidx.compose.ui.geometry.Size(w, edgeStrokePx)
                )
            }
        }
        .border(width = 1.1.dp, brush = rimBrush, shape = shape)
        .then(
            if (onClick != null && interactionSource != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = accentColor ?: MaterialTheme.colorScheme.primary),
                    onClick = onClick
                )
            } else {
                Modifier
            }
        )

    Column(modifier = baseModifier, content = content)
}

data class GlassNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * Floating pill-shaped Liquid Glass bottom navigation dock.
 * Respects system navigation bar insets explicitly.
 */
@Composable
fun GlassNavDock(
    items: List<GlassNavItem>,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val dockShape = RoundedCornerShape(30.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            shape = dockShape,
            elevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .background(
                    color = if (isDark) Color(0xB0061020) else Color(0xD4F5FAFF),
                    shape = dockShape
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val pillColor by animateColorAsState(
                        targetValue = if (item.selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.16f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dock_pill_bg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (item.selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dock_content_color"
                    )
                    val pillHorizontalPadding by animateDpAsState(
                        targetValue = if (item.selected) 6.dp else 4.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "dock_pill_pad"
                    )

                    val itemShape = RoundedCornerShape(22.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(itemShape)
                            .then(
                                if (item.selected) {
                                    Modifier
                                        .background(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = if (isDark) 0.14f else 0.65f),
                                                    pillColor,
                                                    pillColor.copy(alpha = (pillColor.alpha * 0.72f))
                                                )
                                            )
                                        )
                                        .border(
                                            width = 0.9.dp,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = if (isDark) 0.36f else 0.85f),
                                                    MaterialTheme.colorScheme.primary.copy(
                                                        alpha = if (isDark) 0.50f else 0.35f
                                                    )
                                                )
                                            ),
                                            shape = itemShape
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = MaterialTheme.colorScheme.primary),
                                onClick = item.onClick
                            )
                            .padding(vertical = 8.dp, horizontal = pillHorizontalPadding)
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating Liquid Glass navigation rail for tablets / landscape windows.
 */
@Composable
fun GlassNavRail(
    items: List<GlassNavItem>,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val railShape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(start = 12.dp, top = 16.dp, bottom = 16.dp, end = 4.dp)
    ) {
        GlassCard(
            shape = railShape,
            elevation = 14.dp,
            modifier = Modifier
                .width(98.dp)
                .fillMaxHeight()
                .background(
                    color = if (isDark) Color(0xA6061020) else Color(0xCCF5FAFF),
                    shape = railShape
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items.forEach { item ->
                    val pillColor by animateColorAsState(
                        targetValue = if (item.selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.16f)
                        } else {
                            Color.Transparent
                        },
                        label = "rail_pill_bg"
                    )
                    val contentColor = if (item.selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val itemShape = RoundedCornerShape(18.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(itemShape)
                            .then(
                                if (item.selected) {
                                    Modifier
                                        .background(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = if (isDark) 0.14f else 0.65f),
                                                    pillColor,
                                                    pillColor.copy(alpha = (pillColor.alpha * 0.72f))
                                                )
                                            )
                                        )
                                        .border(
                                            width = 0.9.dp,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.White.copy(alpha = if (isDark) 0.36f else 0.85f),
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
                                                )
                                            ),
                                            shape = itemShape
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = MaterialTheme.colorScheme.primary),
                                onClick = item.onClick
                            )
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Unified glowing circular glass icon badge used across cards, banners, and quick actions.
 */
@Composable
fun GlassIconBadge(
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    iconTint: Color = accentColor,
    contentDescription: String? = null
) {
    val isDark = LocalIsDarkTheme.current
    val fillBrush = remember(isDark, accentColor) {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = if (isDark) 0.28f else 0.20f),
                accentColor.copy(alpha = if (isDark) 0.12f else 0.08f)
            )
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(brush = fillBrush)
            .border(
                width = 0.9.dp,
                color = accentColor.copy(alpha = if (isDark) 0.48f else 0.32f),
                shape = CircleShape
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Refined glass status pill badge with subtle hairline border and optional leading icon.
 */
@Composable
fun GlassPillBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = if (isDark) 0.16f else 0.12f),
        border = androidx.compose.foundation.BorderStroke(
            width = 0.85.dp,
            color = color.copy(alpha = if (isDark) 0.42f else 0.30f)
        ),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Top-bar brand graphic showing a tower router sending a live wireless link to a smartphone.
 */
@Composable
fun RouterToPhoneLinkBadge(
    status: ProbeStatus,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isLightGlass = LocalGlassEffectMode.current == GlassEffectMode.LIGHT
    val linkColor = when (status) {
        ProbeStatus.ONLINE -> MaterialTheme.colorScheme.secondary
        ProbeStatus.CHECKING -> MaterialTheme.colorScheme.primary
        ProbeStatus.UNREACHABLE -> MaterialTheme.colorScheme.error
        ProbeStatus.NO_NETWORK -> MaterialTheme.colorScheme.tertiary
        ProbeStatus.IDLE -> MaterialTheme.colorScheme.primary
    }
    val deviceInk = if (isDark) Color(0xFFEAF3FF) else Color(0xFF0F2744)
    val deviceFill = if (isDark) Color(0x30A5D8FF) else Color(0x220EA5E9)
    val waveColor = if (status == ProbeStatus.UNREACHABLE) linkColor else AuroraCyan

    val pulseProgress = if (!isLightGlass && (status == ProbeStatus.ONLINE || status == ProbeStatus.CHECKING)) {
        val transition = rememberInfiniteTransition(label = "router_phone_link")
        val progress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (status == ProbeStatus.CHECKING) 950 else 1600,
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "signal_travel"
        )
        progress
    } else {
        0.55f
    }

    val towerPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f) }

    GlassCard(
        shape = RoundedCornerShape(999.dp),
        accentColor = linkColor,
        modifier = modifier
            .semantics { contentDescription = "Roteador torre conectado ao celular" }
            .testTag("topbar_router_phone_link")
    ) {
        Canvas(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .size(width = 92.dp, height = 26.dp)
        ) {
            val w = size.width
            val h = size.height

            // 1. Tower router silhouette on the left (sleek vertical chassis + glowing LED)
            towerPath.reset()
            towerPath.moveTo(w * 0.04f, h * 0.24f)
            towerPath.lineTo(w * 0.17f, h * 0.06f)
            towerPath.lineTo(w * 0.22f, h * 0.14f)
            towerPath.lineTo(w * 0.20f, h * 0.94f)
            towerPath.lineTo(w * 0.03f, h * 0.88f)
            towerPath.close()

            drawPath(path = towerPath, color = deviceFill)
            drawPath(
                path = towerPath,
                color = deviceInk,
                style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
            )
            // Inner sculptural fin line on tower router
            drawLine(
                color = deviceInk.copy(alpha = 0.65f),
                start = Offset(w * 0.135f, h * 0.13f),
                end = Offset(w * 0.125f, h * 0.90f),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Glowing power/status LED at tower base
            drawLine(
                color = linkColor,
                start = Offset(w * 0.065f, h * 0.76f),
                end = Offset(w * 0.105f, h * 0.77f),
                strokeWidth = 1.9.dp.toPx(),
                cap = StrokeCap.Round
            )

            // 2. Wireless call/link bridge in the center (tower -> phone)
            val linkStartX = w * 0.27f
            val linkEndX = w * 0.71f
            val centerY = h * 0.52f

            drawLine(
                color = linkColor.copy(alpha = 0.40f),
                start = Offset(linkStartX, centerY),
                end = Offset(linkEndX, centerY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = dashEffect
            )

            // Concentric radio wave arcs emanating from the tower
            val arcBaseX = w * 0.21f
            listOf(0.11f, 0.18f, 0.25f).forEachIndexed { idx, radiusFactor ->
                val radiusPx = w * radiusFactor
                val activeWaveAlpha = if (status == ProbeStatus.UNREACHABLE) {
                    0.28f
                } else {
                    0.85f - idx * 0.20f
                }
                drawArc(
                    color = waveColor.copy(alpha = activeWaveAlpha),
                    startAngle = -36f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(arcBaseX - radiusPx * 0.15f, centerY - radiusPx),
                    size = Size(radiusPx * 2f, radiusPx * 2f),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Traveling signal packet dot along the connection bridge
            if (status != ProbeStatus.UNREACHABLE) {
                val packetX = linkStartX + (linkEndX - linkStartX) * pulseProgress
                drawCircle(
                    color = linkColor.copy(alpha = 0.30f),
                    radius = 4.6.dp.toPx(),
                    center = Offset(packetX, centerY)
                )
                drawCircle(
                    color = linkColor,
                    radius = 2.3.dp.toPx(),
                    center = Offset(packetX, centerY)
                )
            }

            // 3. Smartphone silhouette on the right
            val phoneLeft = w * 0.75f
            val phoneTop = h * 0.10f
            val phoneWidth = w * 0.21f
            val phoneHeight = h * 0.82f
            val corner = CornerRadius(3.8.dp.toPx(), 3.8.dp.toPx())

            drawRoundRect(
                color = deviceFill,
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneWidth, phoneHeight),
                cornerRadius = corner
            )
            drawRoundRect(
                color = deviceInk,
                topLeft = Offset(phoneLeft, phoneTop),
                size = Size(phoneWidth, phoneHeight),
                cornerRadius = corner,
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Earpiece pill at top of phone
            drawLine(
                color = deviceInk.copy(alpha = 0.7f),
                start = Offset(phoneLeft + phoneWidth * 0.34f, phoneTop + phoneHeight * 0.17f),
                end = Offset(phoneLeft + phoneWidth * 0.66f, phoneTop + phoneHeight * 0.17f),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Active reception indicator dot on phone screen
            drawCircle(
                color = linkColor,
                radius = 1.9.dp.toPx(),
                center = Offset(phoneLeft + phoneWidth * 0.50f, phoneTop + phoneHeight * 0.54f)
            )
            // Home bar at bottom of phone
            drawLine(
                color = deviceInk.copy(alpha = 0.65f),
                start = Offset(phoneLeft + phoneWidth * 0.30f, phoneTop + phoneHeight * 0.84f),
                end = Offset(phoneLeft + phoneWidth * 0.70f, phoneTop + phoneHeight * 0.84f),
                strokeWidth = 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
