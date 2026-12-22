package org.btcmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun AddSheetContainer(
    closing: Boolean,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    BackHandler(onBack = onClose)
    LaunchedEffect(closing) {
        if (closing) {
            sheet.hide()
        } else {
            snapshotFlow { sheet.hasExpandedState }.first { it }
            sheet.show()
            // Swiping down hides the sheet without invoking a close button.
            snapshotFlow { sheet.isVisible }.first { !it }
        }
        onDismiss()
    }

    // Only the content above the navigation bar participates in the sheet's drag.
    Box(
        Modifier.fillMaxSize().background(Color(0x43132237))
            .clickable(interactionSource = null, indication = null, onClick = onClose)
            .clearAndSetSemantics {},
    )
    BottomSheetScaffold(
        modifier = Modifier.fillMaxSize().clipToBounds().statusBarsPadding(),
        scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheet),
        containerColor = Color.Transparent,
        sheetContainerColor = MapMenuColors.surface,
        sheetPeekHeight = 0.dp,
        sheetSwipeEnabled = sheet.isVisible && !closing,
        sheetDragHandle = null,
        sheetContent = { content() },
    ) {}
}
