package org.btcmap.ui.map

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import org.btcmap.ui.MaterialSymbol

/** Test tag for the map's add FAB. */
internal const val ADD_LOCATION_FAB_TAG = "map-add-location"

/**
 * The map's dedicated add FAB: a single icon that acts directly when only one
 * kind of location is offered, or opens a Material 3-style FAB menu above it
 * with the place, event and note actions when more than one is. The menu floats
 * over the controls above the FAB instead of pushing them down, and toggles the
 * FAB icon between add and close while it is open.
 */
@Composable
internal fun AddLocationAction(
    onAddPlace: (() -> Unit)?,
    onAddEvent: (() -> Unit)?,
    onAddNote: (() -> Unit)?,
    labels: AddLocationLabels,
    menuLabel: String,
    closeLabel: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val items = addLocationItems(onAddPlace, onAddEvent, onAddNote, labels)
    if (items.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val menuVisible = remember { MutableTransitionState(false) }
    menuVisible.targetState = expanded
    val gapPx = with(LocalDensity.current) { MAP_CONTROLS_GAP.roundToPx() }
    val positionProvider = remember(gapPx) { AboveAnchorPositionProvider(gapPx) }

    val fabColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = containerColor,
        contentColor = contentColor,
    )

    Box {
        FilledTonalIconButton(
            onClick = {
                if (items.size == 1) items.single().onClick() else expanded = !expanded
            },
            colors = fabColors,
            modifier = modifier
                .testTag(ADD_LOCATION_FAB_TAG)
                .mapCircleControlChrome(),
        ) {
            AnimatedContent(
                targetState = expanded,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(100)) + scaleOut(targetScale = 0.6f))
                },
            ) { open ->
                MaterialSymbol(
                    glyph = if (open) "close" else "add_location_alt",
                    contentDescription = if (open) closeLabel else items.singleOrNull()?.label ?: menuLabel,
                )
            }
        }

        if (menuVisible.currentState || menuVisible.targetState) {
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { expanded = false },
                properties = PopupProperties(
                    focusable = true,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = true,
                ),
            ) {
                AnimatedVisibility(
                    visibleState = menuVisible,
                    enter = fadeIn(tween(160)) +
                        scaleIn(
                            animationSpec = tween(200),
                            initialScale = 0.8f,
                            transformOrigin = TransformOrigin(1f, 1f),
                        ) +
                        slideInVertically(tween(200)) { it / 4 },
                    exit = fadeOut(tween(120)) +
                        scaleOut(
                            animationSpec = tween(150),
                            targetScale = 0.85f,
                            transformOrigin = TransformOrigin(1f, 1f),
                        ) +
                        slideOutVertically(tween(150)) { it / 4 },
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(MAP_CONTROLS_GAP),
                    ) {
                        items.forEach { item ->
                            FilledTonalButton(
                                onClick = {
                                    expanded = false
                                    item.onClick()
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = containerColor,
                                    contentColor = contentColor,
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .mapControlChrome(),
                            ) {
                                MaterialSymbol(glyph = item.glyph, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = item.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Places a popup above its anchor, aligned to the anchor's trailing edge so a
 * right-side FAB menu grows upward and stays on screen.
 */
private class AboveAnchorPositionProvider(private val gapPx: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val x = (anchorBounds.right - popupContentSize.width).coerceIn(0, maxX)
        val y = (anchorBounds.top - gapPx - popupContentSize.height).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/** The add-location chooser's rows for the kinds the host offers, in order. */
internal fun addLocationItems(
    onAddPlace: (() -> Unit)?,
    onAddEvent: (() -> Unit)?,
    onAddNote: (() -> Unit)?,
    labels: AddLocationLabels,
): List<MapContextMenuItem> = buildList {
    onAddPlace?.let { add(MapContextMenuItem(labels.addPlace, "place", it)) }
    onAddEvent?.let { add(MapContextMenuItem(labels.addEvent, "event", it)) }
    onAddNote?.let { add(MapContextMenuItem(labels.addNote, "notes", it)) }
}
