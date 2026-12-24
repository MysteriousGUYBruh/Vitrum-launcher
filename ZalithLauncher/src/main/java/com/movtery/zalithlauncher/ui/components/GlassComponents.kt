/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu as MaterialDropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.screens.content.elements.backgroundGlass
import com.movtery.zalithlauncher.ui.theme.glass.LocalGlassRail
import com.movtery.zalithlauncher.ui.theme.glass.LocalOnGlassOverlay
import com.movtery.zalithlauncher.ui.theme.glass.OVERLAY_TINT_ALPHA
import com.movtery.zalithlauncher.ui.theme.glass.RailSpot
import com.movtery.zalithlauncher.ui.theme.glass.isGlassActive
import com.movtery.zalithlauncher.ui.theme.prism.isPrismStyle

/** Bouncy, like a drop settling into place */
internal val PillSpring = spring<Float>(dampingRatio = 0.6f, stiffness = 420f)

/** Glass behind a dialog or menu. Falls back to nothing where no launcher background exists, e.g. in game */
@Composable
internal fun Modifier.overlayGlass(color: Color, shape: Shape): Modifier = backgroundGlass(
    blur = LauncherSettings.backgroundBlur.state,
    color = color.copy(alpha = OVERLAY_TINT_ALPHA),
    shape = shape
)

/** A [Surface] for dialog content that turns into glass together with the rest of the launcher */
@Composable
fun DialogSurface(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    contentColor: Color = contentColorFor(color),
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    if (!isGlassActive()) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
            shadowElevation = shadowElevation,
            content = content
        )
        return
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = Color.Transparent,
        contentColor = contentColor,
        shadowElevation = shadowElevation
    ) {
        Box(
            modifier = Modifier.overlayGlass(color, shape),
            propagateMinConstraints = true
        ) {
            CompositionLocalProvider(LocalOnGlassOverlay provides true, content = content)
        }
    }
}

/** Material's dropdown menu with a glass container */
@Composable
fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    scrollState: ScrollState = rememberScrollState(),
    properties: PopupProperties = PopupProperties(focusable = true),
    shape: Shape = MenuDefaults.shape,
    containerColor: Color = MenuDefaults.containerColor,
    tonalElevation: Dp = MenuDefaults.TonalElevation,
    shadowElevation: Dp = MenuDefaults.ShadowElevation,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = isGlassActive()
    MaterialDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        //the first modifier of the menu covers its whole container
        modifier = if (glass) Modifier.overlayGlass(containerColor, shape).then(modifier) else modifier,
        offset = offset,
        scrollState = scrollState,
        properties = properties,
        shape = shape,
        containerColor = if (glass) Color.Transparent else containerColor,
        tonalElevation = if (glass) 0.dp else tonalElevation,
        shadowElevation = shadowElevation,
        border = border,
        content = content
    )
}

/** Navigation rail item whose selection is a small glass pill */
@Composable
fun GlassNavigationRailItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isPrismStyle()) {
        PageListItem(selected, onClick, icon, label, modifier)
        return
    }
    if (!isGlassActive()) {
        NavigationRailItem(
            modifier = modifier,
            selected = selected,
            onClick = onClick,
            icon = icon,
            label = label
        )
        return
    }
    val defaults = NavigationRailItemDefaults.colors()
    val progress by animateFloatAsState(if (selected) 1f else 0f, PillSpring, label = "RailPill")
    val rail = LocalGlassRail.current
    val key = remember { Any() }
    val select by rememberUpdatedState(onClick)
    DisposableEffect(rail) {
        onDispose { rail?.spots?.remove(key) }
    }
    NavigationRailItem(
        modifier = modifier,
        selected = selected,
        onClick = onClick,
        icon = {
            Box(
                modifier = Modifier.onGloballyPositioned { icon ->
                    val parent = rail?.coordinates?.takeIf { it.isAttached } ?: return@onGloballyPositioned
                    val spot = RailSpot(parent.localBoundingBoxOf(icon, clipBounds = false), selected) { select() }
                    if (rail.spots[key]?.let { it.bounds == spot.bounds && it.selected == selected } != true) rail.spots[key] = spot
                }.drawBehind {
                    //the lens is on its way somewhere
                    if (progress <= 0.01f || rail?.dragAt != null) return@drawBehind
                    val pill = Size(56.dp.toPx() * progress, 32.dp.toPx())
                    drawGlassPill(
                        color = defaults.selectedIndicatorColor,
                        topLeft = Offset((size.width - pill.width) / 2f, (size.height - pill.height) / 2f),
                        size = pill,
                        progress = progress
                    )
                }
            ) {
                icon()
            }
        },
        label = label,
        colors = defaults.copy(selectedIndicatorColor = Color.Transparent)
    )
}

/** Entry of a page list as in desktop settings windows */
@Composable
private fun PageListItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.width(132.dp),
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.primary else Color.Transparent,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        selected = selected,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            icon()
            Box(modifier = Modifier.weight(1f)) { label() }
        }
    }
}

/** Translucent capsule with a lit rim: glass on glass, where another refraction would only add cost */
internal fun DrawScope.drawGlassPill(color: Color, topLeft: Offset, size: Size, progress: Float) {
    if (size.width <= 0f || size.height <= 0f) return
    val visible = progress.coerceIn(0f, 1f)
    val radius = CornerRadius(size.minDimension / 2f)
    drawRoundRect(color.copy(alpha = 0.55f * visible), topLeft, size, radius)
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.20f * visible),
            0.55f to Color.White.copy(alpha = 0.02f * visible),
            1f to Color.White.copy(alpha = 0.08f * visible),
            startY = topLeft.y,
            endY = topLeft.y + size.height
        ),
        topLeft = topLeft,
        size = size,
        cornerRadius = radius
    )
    val stroke = 1.dp.toPx()
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.70f * visible),
            0.5f to Color.White.copy(alpha = 0.12f * visible),
            1f to Color.White.copy(alpha = 0.42f * visible),
            start = topLeft,
            end = Offset(topLeft.x + size.width, topLeft.y + size.height)
        ),
        topLeft = Offset(topLeft.x + stroke / 2f, topLeft.y + stroke / 2f),
        size = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f)),
        cornerRadius = radius,
        style = Stroke(stroke)
    )
}
