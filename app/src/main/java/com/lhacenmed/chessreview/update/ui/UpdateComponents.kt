package com.lhacenmed.chessreview.update.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.lhacenmed.chessreview.ui.design.palette
import kotlinx.coroutines.launch

// Sona's dialog and sheet, as the updater uses them, drawn in Chess Review's own colours and type.

/** What a sheet's content can do to the sheet it sits in. */
@Stable
class UpdateSheetScope internal constructor(private val dismissAnimated: () -> Unit) {

    /** Slides the sheet away, then reports it dismissed - how a button inside the sheet closes it. */
    fun dismiss() = dismissAnimated()
}

/**
 * Sona's bottom sheet: [header] standing still while the content beneath it scrolls, opened fully rather
 * than half-way, and closed from inside through [UpdateSheetScope.dismiss], which lets it slide away before
 * [onDismissRequest] removes it. The content is held below the status bar by a gap fixed at the bar's height,
 * so the sheet's height never changes while it is dragged.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateBottomSheet(
    onDismissRequest: () -> Unit,
    header: @Composable () -> Unit,
    content: @Composable UpdateSheetScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val sheetScope = remember(sheetState, coroutineScope) {
        UpdateSheetScope {
            coroutineScope.launch { sheetState.hide() }.invokeOnCompletion { latestOnDismissRequest() }
        }
    }
    val statusBarGap = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.padding(top = statusBarGap),
        sheetState = sheetState,
        containerColor = palette.bar,
        contentColor = palette.textPrimary,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) },
    ) {
        Column(modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            header()
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                sheetScope.content()
            }
        }
    }
}
