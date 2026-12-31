package com.lhacenmed.chessreview.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.games.Ended
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.GameFilter
import com.lhacenmed.chessreview.games.Games
import com.lhacenmed.chessreview.games.Order
import com.lhacenmed.chessreview.games.Outcome
import com.lhacenmed.chessreview.games.PAGE
import com.lhacenmed.chessreview.games.Sync
import com.lhacenmed.chessreview.games.Tally
import com.lhacenmed.chessreview.games.meant
import com.lhacenmed.chessreview.ui.design.Barred
import com.lhacenmed.chessreview.ui.design.Beaten
import com.lhacenmed.chessreview.ui.design.Chip
import com.lhacenmed.chessreview.ui.design.Corners
import com.lhacenmed.chessreview.ui.design.Danger
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.IconAction
import com.lhacenmed.chessreview.ui.design.Input
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.SecondaryButton
import com.lhacenmed.chessreview.ui.design.Sheet
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.barColor
import com.lhacenmed.chessreview.ui.design.barHeight
import com.lhacenmed.chessreview.ui.design.palette
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

// Looking for games, the same wherever there are some: what is typed is understood as it is said ("won against magnus last
// month"), and every part of it can be tapped instead. Both make one filter.

/** A side of a game that can be looked for. label: what a filter asks of it, null for nothing; clear: without that. */
internal enum class Facet(val label: (GameFilter) -> String?, val clear: (GameFilter) -> GameFilter) {
    OUTCOME({ it.outcome?.title }, { it.copy(outcome = null) }),
    ENDED({ it.ended?.title }, { it.copy(ended = null) }),
    TIME({ it.timeClass?.let { kind -> TIME_CLASSES[kind]?.name ?: kind } }, { it.copy(timeClass = null) }),
    COLOR({ it.white?.let { white -> if (white) "As White" else "As Black" } }, { it.copy(white = null) }),
    RATINGS({ it.ratings?.let(::told) }, { it.copy(ratings = null) }),
    DATES({ if (it.dated) told(it.from, it.to) else null }, { it.copy(from = null, to = null) }),
    RATED({ it.rated?.let { rated -> if (rated) "Rated" else "Casual" } }, { it.copy(rated = null) }),
    REVIEWED({ if (it.reviewed) "Reviewed" else null }, { it.copy(reviewed = false) }),
    ORDER({ it.order.takeIf { order -> order != Order.NEWEST }?.title }, { it.copy(order = Order.NEWEST) }),
}

private const val WEAKEST = 100
private const val STRONGEST = 3200 // on the slider; there it means any above as well
private const val HIGHEST = 4000

private fun told(ratings: IntRange) = when {
    ratings.last >= STRONGEST -> "${ratings.first}+"
    ratings.first <= WEAKEST -> "Up to ${ratings.last}"
    else -> "${ratings.first}–${ratings.last}"
}

private val DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
private val SHORT_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** Days in as few words as they can be told: a year, a month, or from one to the other. */
internal fun told(from: LocalDate?, to: LocalDate?, today: LocalDate = LocalDate.now()): String = when {
    from == null -> "Until ${DAY.format(to)}"
    to == null -> "Since ${DAY.format(from)}"
    from == to -> when (from) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> DAY.format(from) }
    from.dayOfYear == 1 && to == from.plusYears(1).minusDays(1) -> "${from.year}"
    from.dayOfMonth == 1 && to == from.plusMonths(1).minusDays(1) -> MONTH.format(from)
    to == today -> when (from) {
        today.withDayOfYear(1) -> "This year"
        today.withDayOfMonth(1) -> "This month"
        today.minusDays(6) -> "Last 7 days"
        today.minusDays(29) -> "Last 30 days"
        else -> "Since ${DAY.format(from)}"
    }
    from.year == to.year -> "${SHORT_DAY.format(from)} – ${DAY.format(to)}"
    else -> "${DAY.format(from)} – ${DAY.format(to)}"
}

/** What is looked for: chosen, by tapping, and typed. */
internal class Search(open: Boolean = false, chosen: GameFilter = GameFilter(), val text: TextFieldState = TextFieldState()) {
    var open by mutableStateOf(open)
        private set
    var chosen by mutableStateOf(chosen)
        private set
    private val typed by derivedStateOf { meant(this.text.text.toString()) }
    val filter by derivedStateOf { typed.fold(this.chosen) { all, one -> all + one.filter } }
    /** Something is asked, so not all games show. */
    val asks by derivedStateOf { filter != GameFilter() }
    /** The one name typed, and nothing else: that may be someone to look up. */
    val name by derivedStateOf { typed.singleOrNull()?.takeIf { it.filter == GameFilter(it.filter.words) }?.filter?.words?.singleOrNull()?.takeIf { ' ' !in it } }

    fun show() { open = true }
    fun close() { open = false; reset() }
    fun reset() { chosen = GameFilter(); text.clearText() }

    /** Asks nothing of that side of a game any more, whether that was chosen or typed. */
    fun clear(facet: Facet) {
        chosen = facet.clear(chosen)
        val said = typed.filter { facet.label(it.filter) != null }
        if (said.isNotEmpty()) text.edit { for (one in said.asReversed()) replace(one.at.first, minOf(length, one.at.last + 2), "") } // the space after it too
    }

    /** Asks that of it, or nothing if that is asked already. */
    fun toggle(facet: Facet, to: GameFilter) {
        val same = facet.label(filter) == facet.label(to)
        clear(facet)
        if (!same) chosen += to
    }
}

@Composable
internal fun rememberSearch(): Search = rememberSaveable(saver = listSaver({ search -> search.chosen.run {
    listOf(search.open, search.text.text.toString(), outcome?.name, ended?.name, timeClass, white, rated, ratings?.first, ratings?.last, from?.toString(), to?.toString(), reviewed, order.name)
} }, { saved ->
    Search(saved[0] as Boolean, GameFilter(emptyList(), (saved[2] as String?)?.let(Outcome::valueOf), (saved[3] as String?)?.let(Ended::valueOf), saved[4] as String?, saved[5] as Boolean?, saved[6] as Boolean?,
        (saved[7] as Int?)?.rangeTo(saved[8] as Int), (saved[9] as String?)?.let(LocalDate::parse), (saved[10] as String?)?.let(LocalDate::parse), saved[11] as Boolean, Order.valueOf(saved[12] as String)),
        TextFieldState(saved[1] as String))
})) { Search() }

/** What was found so far. games: null until something was looked for; filter: what they are of; near: whether the list is
 *  close to its end; short: it has all there is. */
internal class Found(val games: List<Game>?, val tally: Tally?, val filter: GameFilter, private val near: () -> Boolean, val short: Boolean) { val nearEnd get() = near() }

private class Loaded(val filter: GameFilter, val games: List<Game>)
/** A row of a list, how far it is from the top, and how many games there were. */
private class Spot(val key: Any, val offset: Int, val games: Int)

// The items of a list before the games, see GamesPage.
private const val HEAD = 1 // the field and the choices, after the profile
private const val LEAD = 3

/** The games there are of a filter, more of them as the list nears its end. It is one list, whatever is asked: something new to
 *  ask shows from the top; with nothing asked any more, the game at the top stays where it is, or if that was the first one, the
 *  list goes back to where it was. changes: they are read again when it changes; known: those there are already, for the first
 *  frame. */
@Composable
internal fun rememberFound(games: Games?, search: Search, list: LazyListState, changes: Int, known: (GameFilter, Int) -> List<Game>? = { _, _ -> null }): Found {
    val filter = search.filter
    var limit by rememberSaveable { mutableIntStateOf(PAGE) }
    val left = remember { arrayOfNulls<Spot>(1) }
    val loaded by produceState(known(filter, limit)?.let { Loaded(filter, it) }, games, filter, limit, changes) {
        if (filter.words.isNotEmpty()) delay(120) // while typing
        val before = value
        if (games == null || before == null || before.filter == filter) { value = games?.games(filter, limit)?.let { Loaded(filter, it) }; return@produceState }
        val head = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == HEAD }?.size ?: 0
        fun top(row: (LazyListItemInfo) -> Boolean) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index >= LEAD && it.offset + it.size > head && row(it) }
        val all = GameFilter()
        val deep = list.firstVisibleItemIndex >= LEAD
        if (before.filter == all) left[0] = if (deep) top { true }?.let { Spot(it.key, it.offset, limit) } else null
        val urls = before.games.associateBy { it.url }
        val spot = if (filter != all) null else if (!deep) left[0] else top { it.key in urls }?.let { row ->
            val day = Instant.ofEpochSecond(urls.getValue(row.key as String).endTime).atZone(ZoneId.systemDefault()).toLocalDate()
            Spot(row.key, row.offset, games.tally(GameFilter(from = day)).games + PAGE)
        }
        val most = spot?.games ?: PAGE
        val found = games.games(filter, most)
        val at = spot?.let { rows(found, dated = true).indexOfFirst { (key) -> key == it.key } } ?: -1
        // Under the field, that is; where it is not at the top yet, nothing needs to move.
        if (at >= 0) list.requestScrollToItem(LEAD + at, -spot!!.offset) else if (list.firstVisibleItemIndex >= HEAD && !list.docked) list.requestScrollToItem(HEAD)
        value = Loaded(filter, found)
        limit = most
    }
    val tally by produceState<Tally?>(null, games, filter, changes) { value = if (search.asks) games?.tally(filter) else null }
    val nearEnd = remember(list) { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) > list.layoutInfo.totalItemsCount - 12 } }
    val count = loaded?.takeIf { it.filter == filter }?.games?.size
    LaunchedEffect(nearEnd.value, count) { if (nearEnd.value && (count ?: 0) >= limit) limit += PAGE }
    return Found(loaded?.games, tally, loaded?.filter ?: filter, { nearEnd.value }, (count ?: limit) < limit)
}

/** The field is right under the bar, with the first of the games under it. */
private val LazyListState.docked get() = firstVisibleItemIndex == HEAD && firstVisibleItemScrollOffset == 0

/** The page is scrolled for the search by GamesPage alone, not a second time for the keyboard. */
@OptIn(ExperimentalFoundationApi::class)
private val STILL = object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f }

/**
 * A list of games to look through, the same wherever there is one. Looking for some, the page scrolls until the title of the games
 * is under the bar, and the field opens under that on the way; all of it goes one way, and back again. Farther down nothing
 * moves: the field comes over the rows.
 * profile: over the games, the bar being a surface only once it has been scrolled away; refresh: what pulling the list down does,
 * and whether it is at it; more: what follows the games.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun GamesPage(title: String, search: Search, list: LazyListState, found: Found, sync: Sync, openPlayer: (String) -> Unit, back: (() -> Unit)? = null, searchable: Boolean = true,
                       heading: @Composable () -> Unit = {}, profile: (@Composable () -> Unit)? = null, refresh: Pair<Boolean, () -> Unit>? = null,
                       more: LazyListScope.() -> Unit = {}, row: @Composable (Game) -> Unit) {
    val motion = MaterialTheme.motionScheme
    val past = with(LocalDensity.current) { 190.dp.toPx() }
    fun solid() = if (profile == null || list.firstVisibleItemIndex > 0) 1f else ((list.firstVisibleItemScrollOffset - past) / (past / 4)).coerceIn(0f, 1f)
    val disc = if (profile == null) Color.Transparent else palette.bottom.copy(alpha = 0.75f) // over the banner's pieces
    val top by remember { derivedStateOf { list.firstVisibleItemIndex >= HEAD } } // the title is under the bar
    val field = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val over = remember { intArrayOf(0) } // how high the profile is
    val from = remember { intArrayOf(-1) } // how far it was scrolled as the search began, if it was in view
    val opened = remember { mutableFloatStateOf(if (search.open) 1f else 0f) } // how much of the field there is
    val there by remember { derivedStateOf { search.open || opened.floatValue > 0f } }
    val spec = motion.slowEffectsSpec<Float>() // without a bounce
    /** Opens or closes the field, and scrolls the page by so much along with it: one move. */
    suspend fun go(to: Float, distance: Int) {
        val began = opened.floatValue
        if (distance != 0) try {
            list.scroll {
                var gone = 0f
                animate(began, to, animationSpec = spec) { now, _ ->
                    opened.floatValue = now
                    gone += scrollBy(distance * (now - began) / (to - began) - gone)
                }
            }
        } catch (taken: CancellationException) { currentCoroutineContext().ensureActive() } // by the finger: the field goes on alone
        if (opened.floatValue != to) animate(opened.floatValue, to, animationSpec = spec) { now, _ -> opened.floatValue = now }
    }
    val was = remember { booleanArrayOf(search.open) }
    LaunchedEffect(search.open) {
        if (was[0] == search.open) return@LaunchedEffect // come back to: it is as it was left
        was[0] = search.open
        if (search.open) {
            val inView = list.firstVisibleItemIndex < HEAD
            from[0] = if (inView) list.firstVisibleItemScrollOffset else -1
            withFrameNanos {} // the field is there from now on
            field.requestFocus()
            go(1f, if (inView) over[0] - from[0] else 0)
        } else {
            focus.clearFocus()
            go(0f, if (from[0] >= 0 && list.docked) from[0] - over[0] else 0)
        }
    }
    BackHandler(search.open) { search.close() }
    Barred({ top }, solid = ::solid, edged = false, bar = {
        TopBar(title, back, titled = { if (profile == null) 1f else solid() }, disc = disc) {
            if (searchable) IconAction(if (search.open) R.drawable.ic_close else R.drawable.ic_search, if (search.open) "Close search" else "Search", disc = disc) { if (search.open) search.close() else search.show() }
        }
    }) { _ ->
        val rows = @Composable {
            BoxWithConstraints { CompositionLocalProvider(LocalBringIntoViewSpec provides STILL) {
                val high = maxHeight
                LazyColumn(Modifier.fillMaxSize(), list) {
                    item("profile") { Box(Modifier.heightIn(min = 1.dp).onSizeChanged { over[0] = it.height }) { profile?.invoke() } }
                    stickyHeader("search") { Head(search, found.tally, top, there, { opened.floatValue }, field, if (profile == null) null else heading) }
                    item("told") {
                        Column(Modifier.fillMaxWidth().heightIn(min = 1.dp)) {
                            // What is typed may be someone to look up, as chess.com's search finds members as well as games.
                            search.name?.let { name -> VisitRow(name) { openPlayer(name) } }
                            found.tally?.takeIf { it.games > 0 }?.let { Summed(it) }
                            SyncState(sync)
                        }
                    }
                    if (found.games?.isEmpty() == true && (!sync.running || refresh != null)) item("none") {
                        NoGames(if (sync.running) "Your games will show here as they load" else if (found.filter == GameFilter()) "No games yet" else "No games match")
                    }
                    found(found, row)
                    more()
                    // However few there are, the page can scroll that far.
                    if (there) item("room") { Spacer(Modifier.height((high - barHeight() - 110.dp - rowsHeight(found)).coerceAtLeast(0.dp))) }
                }
            } }
        }
        if (refresh == null) return@Barred rows()
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(refresh.first, refresh.second, Modifier.fillMaxSize(), pull, indicator = {
            PullToRefreshDefaults.Indicator(pull, refresh.first, Modifier.align(Alignment.TopCenter).padding(top = barHeight()), containerColor = palette.raised, color = Green)
        }) { rows() }
    }
}

/** About how high the games are, months and all. */
private fun rowsHeight(found: Found) = rows(found.games.orEmpty().take(20), found.filter.order != Order.STRONGEST).fold(0.dp) { sum, (_, what) -> sum + if (what is Game) 57.dp else 34.dp }

/** The title of the games, and under it the field and the choices, as much of them as is open. At the top the title is what lies
 *  under the bar, which stands in for it. */
@Composable
private fun Head(search: Search, tally: Tally?, top: Boolean, there: Boolean, opened: () -> Float, field: FocusRequester, title: (@Composable () -> Unit)?) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val surface by animateFloatAsState(if (top) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "head")
    val (color, edge) = barColor() to palette.hairline
    val bar = with(LocalDensity.current) { barHeight().toPx() }
    Column(Modifier.fillMaxWidth().then(if (top) Modifier.pointerInput(Unit) { detectTapGestures {} } else Modifier).drawBehind {
        drawRect(color, Offset(0f, bar), Size(size.width, size.height - bar), alpha = surface) // no row shows through the field
        drawRect(color, size = Size(size.width, bar), alpha = surface * opened()) // closed they do through the bar over this
        drawRect(edge, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()), alpha = surface)
    }) {
        Box(Modifier.fillMaxWidth().height(barHeight()).graphicsLayer { alpha = 1 - surface }, Alignment.BottomStart) { title?.invoke() }
        if (there) Column(Modifier.clipToBounds().layout { measurable, limits ->
            val whole = measurable.measure(limits)
            layout(whole.width, (whole.height * opened()).roundToInt()) { whole.placeWithLayer(0, 0) { alpha = opened() } }
        }) {
            Input(search.text, Modifier.fillMaxWidth().padding(horizontal = 12.dp).focusRequester(field), hint = "Name, opening, “won last month”…",
                action = ImeAction.Search, icon = R.drawable.ic_search) { focus.clearFocus() }
            Choices(search) { focus.clearFocus(); filtering = true }
        }
    }
    if (filtering) Filters(search, tally) { filtering = false }
}

/** What can be asked with a tap, in the row under the field. */
private val QUICK = listOf(
    Facet.OUTCOME to GameFilter(outcome = Outcome.WON), Facet.OUTCOME to GameFilter(outcome = Outcome.LOST), Facet.OUTCOME to GameFilter(outcome = Outcome.DRAWN),
    Facet.TIME to GameFilter(timeClass = "rapid"), Facet.TIME to GameFilter(timeClass = "blitz"), Facet.TIME to GameFilter(timeClass = "bullet"), Facet.TIME to GameFilter(timeClass = "daily"),
    Facet.COLOR to GameFilter(white = true), Facet.COLOR to GameFilter(white = false), Facet.ENDED to GameFilter(ended = Ended.RESIGNED), Facet.ENDED to GameFilter(ended = Ended.MATE),
    Facet.REVIEWED to GameFilter(reviewed = true),
)

/** The filters button, then what is asked, each part to be taken away with a tap, then what else could be. What is tapped moves
 *  to the front. */
@Composable
private fun Choices(search: Search, openFilters: () -> Unit) {
    val filter = search.filter
    val asked = Facet.entries.mapNotNull { facet -> facet.label(filter)?.let { facet to it } }
    val rest = QUICK.filter { (facet) -> facet.label(filter) == null }
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(asked) { if (asked.isNotEmpty()) row.animateScrollToItem(0) }
    LazyRow(Modifier.fillMaxWidth(), row, PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item("filters") { Chip("Filters", false, R.drawable.ic_options, Role.Button, onClick = openFilters) }
        items(asked, { (facet, label) -> "$facet $label" }) { (facet, label) -> Chip(label, true, end = R.drawable.ic_close) { search.clear(facet) } }
        items(rest, { (facet, to) -> "$facet ${facet.label(to)}" }) { (facet, to) ->
            Chip(facet.label(to)!!, false, to.timeClass?.let { TIME_CLASSES[it]?.icon }) { search.toggle(facet, to) }
        }
    }
}

/** How many games there are and how they went, with a bar of the parts. */
@Composable
internal fun Summed(tally: Tally, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp, bottom = 10.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text("%,d %s".format(tally.games, if (tally.games == 1) "game" else "games"), style = Type.strong, color = palette.textPrimary, modifier = Modifier.weight(1f))
        for ((count, name, color) in listOf(Triple(tally.won, "won", Green), Triple(tally.drawn, "drawn", palette.textMuted), Triple(tally.lost, "lost", Danger)))
            Text("%,d %s".format(count, name), style = Type.label, color = color)
    }
    val motion = MaterialTheme.motionScheme
    val all = maxOf(1, tally.games).toFloat()
    val won by animateFloatAsState(tally.won / all, motion.defaultEffectsSpec(), label = "won")
    val drawn by animateFloatAsState(tally.drawn / all, motion.defaultEffectsSpec(), label = "drawn")
    val lost by animateFloatAsState(tally.lost / all, motion.defaultEffectsSpec(), label = "lost")
    Row(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(Corners.small).background(palette.selected)) {
        for ((part, color) in listOf(won to Green, drawn to Beaten, lost to Danger)) if (part > 0.001f) Box(Modifier.weight(part).fillMaxHeight().background(color))
    }
}

/** The rows of the games by their keys, each a game or the month those after it are of, where they are `dated`. */
private fun rows(games: List<Game>, dated: Boolean): List<Pair<String, Any>> = buildList {
    var month: YearMonth? = null
    for (game in games) {
        if (dated) YearMonth.from(Instant.ofEpochSecond(game.endTime).atZone(ZoneId.systemDefault())).let { if (it != month) { month = it; add("$it" to it) } }
        add(game.url to game)
    }
}

/** The games, under the month each is of where they are in order of time. Others are simply there: sliding or fading rows would lie over
 *  each other, or leave gaps. */
internal fun LazyListScope.found(found: Found, row: @Composable (Game) -> Unit) =
    items(rows(found.games.orEmpty(), found.filter.order != Order.STRONGEST), { (key) -> key }, { (_, what) -> if (what is Game) "game" else "month" }) { (_, what) ->
        if (what is Game) Column { row(what) }
        else Text(MONTH.format(what as YearMonth), style = Type.label, color = palette.textMuted, modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 14.dp, bottom = 4.dp))
    }

/** Everything there is to ask, in one place. The number of games on its button goes along with every choice. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Filters(search: Search, tally: Tally?, close: () -> Unit) {
    val filter = search.filter
    val today = LocalDate.now()
    var choosing by rememberSaveable { mutableStateOf(false) } // days

    @Composable
    fun Group(title: String, facet: Facet, choices: List<GameFilter>, more: @Composable () -> Unit = {}) {
        Text(title, style = Type.label, color = palette.textMuted, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in choices) facet.label(choice)?.let { label -> Chip(label, facet.label(filter) == label, choice.timeClass?.let { TIME_CLASSES[it]?.icon }) { search.toggle(facet, choice) } }
            more()
        }
    }

    Sheet("Filters", close, footer = {
        Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Clear", Modifier.weight(0.6f).height(48.dp), enabled = filter != GameFilter()) { search.reset() }
            PrimaryButton(tally?.let { "Show %,d %s".format(it.games, if (it.games == 1) "Game" else "Games") } ?: "Show Games", Modifier.weight(1f).height(48.dp), onClick = ::dismiss)
        }
    }) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp)) {
            Group("Result", Facet.OUTCOME, Outcome.entries.map { GameFilter(outcome = it) })
            Group("Ended by", Facet.ENDED, Ended.entries.map { GameFilter(ended = it) })
            Group("Time", Facet.TIME, TIME_CLASSES.keys.map { GameFilter(timeClass = it) })
            Group("Played", Facet.COLOR, listOf(true, false).map { GameFilter(white = it) })
            Group("Date", Facet.DATES, listOf(today to today, today.minusDays(6) to today, today.minusDays(29) to today, today.withDayOfYear(1) to today).map { (from, to) -> GameFilter(from = from, to = to) }) {
                val own = filter.dated && listOf(0L, 6L, 29L).none { filter.to == today && filter.from == today.minusDays(it) } && !(filter.to == today && filter.from == today.withDayOfYear(1))
                Chip(if (own) told(filter.from, filter.to) else "Choose days…", own, role = Role.Button) { choosing = true }
            }
            val ratings = filter.ratings
            Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                Text("Opponent’s rating", style = Type.label, color = palette.textMuted, modifier = Modifier.weight(1f))
                Text(ratings?.let(::told) ?: "Any", style = Type.label, color = if (ratings == null) palette.textMuted else Green)
            }
            RangeSlider((ratings?.first ?: WEAKEST).toFloat()..(ratings?.last ?: STRONGEST).coerceAtMost(STRONGEST).toFloat(), { range ->
                fun near(rating: Float) = (rating / 50).roundToInt() * 50
                val (low, high) = near(range.start) to near(range.endInclusive)
                search.clear(Facet.RATINGS)
                if (low > WEAKEST || high < STRONGEST) search.toggle(Facet.RATINGS, GameFilter(ratings = low..if (high >= STRONGEST) HIGHEST else high))
            }, valueRange = WEAKEST.toFloat()..STRONGEST.toFloat())
            Group("Kind", Facet.RATED, listOf(true, false).map { GameFilter(rated = it) }) {
                Chip("Reviewed", filter.reviewed, R.drawable.ic_star) { search.toggle(Facet.REVIEWED, GameFilter(reviewed = true)) }
            }
            Text("Order", style = Type.label, color = palette.textMuted, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (order in Order.entries) Chip(order.title, filter.order == order, role = Role.RadioButton) { search.clear(Facet.ORDER); search.toggle(Facet.ORDER, GameFilter(order = order)) }
            }
        }
    }
    if (choosing) Days(filter.from, filter.to, { choosing = false }) { from, to -> search.clear(Facet.DATES); search.toggle(Facet.DATES, GameFilter(from = from, to = to)) }
}

/** The first and the last day, on a calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Days(from: LocalDate?, to: LocalDate?, close: () -> Unit, chosen: (LocalDate, LocalDate) -> Unit) {
    // Its days are in UTC, whatever the user's time zone.
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
    val state = rememberDateRangePickerState(from?.millis(), to?.takeIf { from != null }?.millis(), yearRange = 2005..LocalDate.now().year)
    val colors = DatePickerDefaults.colors(containerColor = palette.bar)
    DatePickerDialog(close, {
        val first = state.selectedStartDateMillis
        TextButton({ first?.let { chosen(day(it), day(state.selectedEndDateMillis ?: it)) }; close() }, enabled = first != null) { Text("OK") }
    }, dismissButton = { TextButton(close) { Text("Cancel") } }, colors = colors) {
        DateRangePicker(state, Modifier.weight(1f), title = null, colors = colors, showModeToggle = true)
    }
}
