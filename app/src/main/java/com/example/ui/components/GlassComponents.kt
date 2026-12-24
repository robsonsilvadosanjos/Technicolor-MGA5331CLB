package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.GlassEffectMode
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
                        listOf(AuroraCyan.copy(alpha = 0.24f), Color.Transparent)
                    } else {
                        listOf(AuroraCyan.copy(alpha = 0.18f), Color.Transparent)
                    },
                    center = Offset(w * 0.12f, h * 0.06f),
                    radius = maxOf(w, h) * 0.58f
                )
                val midRightBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraBlue.copy(alpha = 0.22f), Color.Transparent)
                    } else {
                        listOf(AuroraBlue.copy(alpha = 0.14f), Color.Transparent)
                    },
                    center = Offset(w * 0.94f, h * 0.34f),
                    radius = maxOf(w, h) * 0.54f
                )
                val bottomTealBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraTeal.copy(alpha = 0.18f), Color.Transparent)
                    } else {
                        listOf(AuroraTeal.copy(alpha = 0.13f), Color.Transparent)
                    },
                    center = Offset(w * 0.24f, h * 0.88f),
                    radius = maxOf(w, h) * 0.56f
                )
                val deepCornerBloom = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(AuroraIndigo.copy(alpha = 0.16f), Color.Transparent)
                    } else {
                        listOf(AuroraIndigo.copy(alpha = 0.08f), Color.Transparent)
                    },
                    center = Offset(w * 0.86f, h * 0.92f),
                    radius = maxOf(w, h) * 0.45f
                )
                onDrawBehind {
                    drawRect(brush = topLeftBloom)
                    drawRect(brush = midRightBloom)
                    drawRect(brush = bottomTealBloom)
                    drawRect(brush = deepCornerBloom)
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
                    accentColor.copy(alpha = 0.22f),
                    Color(0xB80E1B33),
                    accentColor.copy(alpha = 0.10f)
                )
            )
            accentColor != null && !isDark -> Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.16f),
                    Color(0xD8FFFFFF),
                    accentColor.copy(alpha = 0.07f)
                )
            )
            isDark -> Brush.linearGradient(
                colors = listOf(
                    Color(0x36FFFFFF),
                    Color(0x16A8D8FF),
                    Color(0x140A152B)
                )
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    Color(0xE8FFFFFF),
                    Color(0xCCEEF6FF),
                    Color(0xB8E2EEF9)
                )
            )
        }
    }

    val rimBrush = remember(isDark, accentColor) {
        val topHighlight = when {
            accentColor != null -> accentColor.copy(alpha = if (isDark) 0.65f else 0.55f)
            isDark -> Color.White.copy(alpha = 0.34f)
            else -> Color.White.copy(alpha = 0.95f)
        }
        val bottomEdge = when {
            accentColor != null -> accentColor.copy(alpha = 0.16f)
            isDark -> Color(0xFF7DD3FC).copy(alpha = 0.10f)
            else -> Color(0xFF64748B).copy(alpha = 0.18f)
        }
        Brush.linearGradient(
            colors = listOf(
                topHighlight,
                if (isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.55f),
                bottomEdge
            )
        )
    }

    val sheenColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.55f)
    val baseModifier = modifier
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = if (isDark) Color(0xFF000000) else Color(0xFF334155).copy(alpha = 0.25f),
                    spotColor = (accentColor ?: AuroraCyan).copy(alpha = if (isDark) 0.28f else 0.18f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(brush = fillBrush)
        .drawBehind {
            // Subtle curved top specular highlight simulating liquid glass refraction
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(sheenColor, Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.32f
                )
            )
        }
        .border(width = 1.dp, brush = rimBrush, shape = shape)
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
            elevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .background(
                    color = if (isDark) Color(0x99061020) else Color(0xBDF5FAFF),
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
                        targetValue = if (item.selected) 10.dp else 4.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "dock_pill_pad"
                    )

                    val itemShape = RoundedCornerShape(22.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(itemShape)
                            .background(pillColor)
                            .then(
                                if (item.selected) {
                                    Modifier.border(
                                        width = 0.8.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(
                                            alpha = if (isDark) 0.45f else 0.30f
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
            elevation = 10.dp,
            modifier = Modifier
                .width(84.dp)
                .fillMaxHeight()
                .background(
                    color = if (isDark) Color(0x88061020) else Color(0xBBF5FAFF),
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
                            .background(pillColor)
                            .then(
                                if (item.selected) {
                                    Modifier.border(
                                        0.8.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                                        itemShape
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
