package com.lhacenmed.chessreview.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.lhacenmed.chessreview.ui.design.palette

/** Where the app is: a stack of places, each a word and what it is about ("review https://..."). The first stays. */
class Nav(places: List<String>) {
    private val stack = mutableStateListOf<String>().apply { addAll(places) }
    val places: List<String> get() = stack
    val top get() = stack.last()

    fun open(place: String) { if (top != place) stack += place }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Back to `place` if it is open already, else on to it. */
    fun backTo(place: String) {
        val at = stack.lastIndexOf(place)
        if (at < 0) return open(place)
        while (stack.lastIndex > at) stack.removeAt(stack.lastIndex)
    }
}

@Composable
fun rememberNav(first: String) = rememberSaveable(saver = listSaver({ it.places.toList() }, ::Nav)) { Nav(listOf(first)) }

/** Shows the place on top, sliding over the one below it. Each keeps its state until it is left for good. */
@Composable
fun Places(nav: Nav, content: @Composable (String) -> Unit) {
    BackHandler(nav.places.size > 1) { nav.back() }
    val states = rememberSaveableStateHolder()
    val open = nav.places.mapIndexed { i, place -> "${i + 1} $place" }
    val kept = remember { mutableSetOf<String>() }
    LaunchedEffect(open) {
        (kept - open.toSet()).forEach(states::removeState)
        kept.clear()
        kept += open
    }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(nav.places.size to nav.top, Modifier.background(palette.bottom), transitionSpec = {
        val on = if (targetState.first >= initialState.first) 1 else -1
        (slideInHorizontally(motion.defaultSpatialSpec()) { on * it / 4 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
            (slideOutHorizontally(motion.defaultSpatialSpec()) { -on * it / 4 } + fadeOut(motion.defaultEffectsSpec()))
    }, label = "places") { (depth, place) ->
        states.SaveableStateProvider("$depth $place") { content(place) }
    }
}
