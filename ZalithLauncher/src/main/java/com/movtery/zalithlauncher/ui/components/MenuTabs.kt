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

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.theme.glass.isGlassActive
import com.movtery.zalithlauncher.ui.theme.prism.isPrismStyle

data class MenuTab(
    @param:DrawableRes val icon: Int,
    val label: String? = null,
    val iconSize: Dp = 18.dp
)

//the leading edge of the pill hurries ahead and the trailing one follows, like a drop being pulled
private val LeadingEdge = spring<Float>(dampingRatio = 0.75f, stiffness = 900f)
private val TrailingEdge = spring<Float>(dampingRatio = 0.85f, stiffness = 260f)

/** Tabs that share the full width, so none of them is cut off */
@Composable
fun MenuTabs(
    tabs: List<MenuTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (isPrismStyle()) {
        FlatTabs(tabs, selected, onSelect, modifier)
        return
    }
    val glass = isGlassActive()
    val pillColor = MaterialTheme.colorScheme.secondaryContainer
    val leading by animateFloatAsState(selected.toFloat(), LeadingEdge, label = "LeadingEdge")
    val trailing by animateFloatAsState(selected.toFloat(), TrailingEdge, label = "TrailingEdge")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .drawBehind {
                val cell = size.width / tabs.size
                val from = minOf(leading, trailing).coerceIn(0f, tabs.lastIndex.toFloat()) * cell
                val to = (maxOf(leading, trailing).coerceIn(0f, tabs.lastIndex.toFloat()) + 1f) * cell
                val pill = Size(to - from, size.height)
                val topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - to else from, 0f)
                if (glass) {
                    drawGlassPill(pillColor, topLeft, pill, 1f)
                } else {
                    drawRoundRect(pillColor, topLeft, pill, CornerRadius(size.height / 2f))
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, tab ->
            TabContent(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(
                        selected = index == selected,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(index) }
                    ),
                tab = tab,
                color = if (index == selected) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Tabs of a desktop window: flat, the open one belongs to the page below it */
@Composable
private fun FlatTabs(
    tabs: List<MenuTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().height(36.dp)) {
            tabs.forEachIndexed { index, tab ->
                val open = index == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (open) colors.surfaceContainerLowest else Color.Transparent)
                        .selectable(selected = open, role = Role.Tab, onClick = { onSelect(index) })
                        .drawBehind {
                            if (open) drawRect(colors.primary, size = Size(size.width, 2.dp.toPx()))
                        }
                ) {
                    TabContent(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                        tab = tab,
                        color = if (open) colors.onSurface else colors.onSurfaceVariant,
                        iconColor = colors.primary
                    )
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun TabContent(
    tab: MenuTab,
    color: Color,
    modifier: Modifier = Modifier,
    iconColor: Color = Color.Unspecified
) {
    val tint by animateColorAsState(color, label = "TabColor")
    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            modifier = Modifier.size(tab.iconSize),
            painter = painterResource(tab.icon),
            contentDescription = null,
            tint = if (iconColor == Color.Unspecified) tint else iconColor
        )
        tab.label?.let { label ->
            Text(
                modifier = Modifier.weight(1f, fill = false),
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Title bar of a desktop-like panel */
@Composable
fun WindowTitleBar(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MarqueeText(
            modifier = Modifier.weight(1f),
            text = title,
            style = MaterialTheme.typography.labelLarge
        )
        Box(
            modifier = Modifier
                .size(width = 38.dp, height = 30.dp)
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.generic_close)
            )
        }
    }
}
