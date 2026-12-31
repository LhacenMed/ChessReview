package com.lhacenmed.chessreview.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** One opening of a place, told from any other - the same [place] can be open twice - by its [id], which it keeps as those under
 *  it close. [isArrival]: the app arrived on it from outside, so it is there at once, nothing moving in. */
internal data class OpenScreen(val id: Int, val place: String, val isArrival: Boolean = false)

/** Where the app is: a stack of places, each a word and what it is about ("review https://..."). The first stays. Drawn by
 *  [Places]. */
class Nav internal constructor(screens: List<OpenScreen>) {
    // One value, replaced whole: every reader sees one stack or the next.
    internal var screens: List<OpenScreen> by mutableStateOf(screens)
        private set
    val top get() = screens.last().place

    private fun next(place: String, isArrival: Boolean = false) = OpenScreen(screens.maxOf { it.id } + 1, place, isArrival)

    /** The one on top is not stacked on itself: a double tap opens once. */
    fun open(place: String) { if (top != place) screens += next(place) }
    fun back() { if (screens.size > 1) screens = screens.dropLast(1) }
    /** Back to `place` if it is open already, else on to it. */
    fun backTo(place: String) {
        val at = screens.indexOfLast { it.place == place }
        if (at < 0) open(place) else screens = screens.take(at + 1)
    }
    /** Opens `place` as the app arriving on it from outside: over the first place alone, already there. */
    fun arriveAt(place: String) { screens = screens.take(1) + next(place, isArrival = true) }
}

@Composable
fun rememberNav(first: String) = rememberSaveable(saver = listSaver({ nav -> nav.screens.map { "${it.id} ${it.place}" } },
    { saved -> Nav(saved.map { OpenScreen(it.substringBefore(' ').toInt(), it.substringAfter(' ')) }) })) { Nav(listOf(OpenScreen(0, first))) }
