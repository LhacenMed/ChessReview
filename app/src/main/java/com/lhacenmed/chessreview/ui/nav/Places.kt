package com.lhacenmed.chessreview.ui.nav

import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalFocusManager
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.lhacenmed.chessreview.ui.design.Backdrop
import kotlinx.coroutines.launch

/**
 * Shows the places open in [nav]. Navigation 3 keeps each one's saved state for as long as it is open; one [Stage] draws them,
 * live, through every move: opening, going back, and the system's back gesture, during which the place shrinks and follows the
 * finger over the one below, as Android's own preview does. The theme's background is behind them all.
 * [rootBack]: what back does on the first place, when it has something to go back to of its own, as Home's first tab.
 */
@Composable
fun Places(nav: Nav, rootBack: (() -> Unit)? = null, content: @Composable (String) -> Unit) {
    val entries = rememberDecoratedNavEntries(nav.screens, listOf(rememberSaveableStateHolderNavEntryDecorator())) { open ->
        NavEntry(open, contentKey = open.id) { content(open.place) }
    }
    val stage = remember { Stage() }
    stage.sync(entries, isArrival = nav.screens.last().isArrival)
    val motion = MaterialTheme.motionScheme
    val focusManager = LocalFocusManager.current
    val covered = nav.screens.size > 1
    // Composed ahead of the places, whose own handlers - a search, a game's result - answer a back first.
    BackGestureHandler(
        stage.back,
        isEnabled = covered || rootBack != null,
        canGoBack = { nav.screens.size > 1 }, // on the first place back does what it does, with nothing drawn
        onHold = stage::onHold,
        onBack = {
            if (nav.screens.size > 1) {
                stage.commit()
                focusManager.clearFocus()
                nav.back()
            } else rootBack?.invoke()
        },
    )
    val top = entries.last().contentKey
    // A field left keeps no keyboard up over the place gone to.
    LaunchedEffect(top) { focusManager.clearFocus() }
    LaunchedEffect(stage.move) {
        val move = stage.move ?: return@LaunchedEffect
        if (move.kind == MoveKind.COMMIT) {
            move.slide.animateTo(1f, tween(SETTLE_MILLIS, easing = StandardEasing))
        } else {
            launch { move.fade.animateTo(1f, motion.fastEffectsSpec()) }
            move.slide.animateTo(1f, motion.fastSpatialSpec())
        }
        stage.done(move)
    }
    val below = entries.getOrNull(entries.size - 2)?.contentKey
    Backdrop(shared = false) {
        for (entry in stage.drawn(entries)) key(entry.contentKey) {
            Page(stage, stage.paint(entry.contentKey), isTop = entry.contentKey == top, isBelow = entry.contentKey == below) { entry.Content() }
        }
    }
}
