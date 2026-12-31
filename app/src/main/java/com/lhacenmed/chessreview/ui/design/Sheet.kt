package com.lhacenmed.chessreview.ui.design

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** What a sheet's content can do to the sheet it sits in. */
@Stable
class SheetScope internal constructor(private val dismissAnimated: () -> Unit) {
    /** Slides the sheet away, then reports it closed: how a button in the sheet closes it. */
    fun dismiss() = dismissAnimated()
}

/** A sheet under a plain title. */
@Composable
fun Sheet(title: String, close: () -> Unit, footer: (@Composable SheetScope.() -> Unit)? = null, content: @Composable SheetScope.() -> Unit) =
    Sheet(close, { Text(title, style = Type.title, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp)) }, footer, content)

/**
 * The one sheet of the app, as Sona has it: the header and the footer stand still while the content between them scrolls. It
 * opens fully rather than half-way, and grows and shrinks to what it holds.
 *
 * Its height never changes while it is dragged. Material's own gap at the top is the status bar less however far the sheet has
 * been dragged down, so one as high as the screen would grow and shrink with every pixel of a drag, and with its height the
 * place it rests at, pulling itself back under the finger. It is held below the status bar by a fixed gap instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(close: () -> Unit, header: @Composable () -> Unit, footer: (@Composable SheetScope.() -> Unit)? = null, content: @Composable SheetScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val closeNow by rememberUpdatedState(close)
    val sheet = remember(state, scope) { SheetScope { scope.launch { state.hide() }.invokeOnCompletion { closeNow() } } }
    val statusBar = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }
    ModalBottomSheet(close, Modifier.padding(top = statusBar), state, containerColor = palette.bar, contentColor = palette.textPrimary,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom) }) {
        Column(Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
            header()
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) { sheet.content() }
            footer?.invoke(sheet)
        }
    }
}
