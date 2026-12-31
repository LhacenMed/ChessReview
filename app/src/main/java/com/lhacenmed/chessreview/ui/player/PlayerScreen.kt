package com.lhacenmed.chessreview.ui.player

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.GameFilter
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Sync
import com.lhacenmed.chessreview.games.Visit
import com.lhacenmed.chessreview.platform.told
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.home.GameRow
import com.lhacenmed.chessreview.ui.home.GamesPage
import com.lhacenmed.chessreview.ui.home.HistoryTitle
import com.lhacenmed.chessreview.ui.home.NoGames
import com.lhacenmed.chessreview.ui.home.Profile
import com.lhacenmed.chessreview.ui.home.found
import com.lhacenmed.chessreview.ui.home.rememberFound
import com.lhacenmed.chessreview.ui.home.rememberSearch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Anyone's profile, as the linked player's own is shown, with their games: opened, one is kept to go through and review as
 *  any other. Older ones load as the list nears its end, or while they are looked for. review / open: a kept game by its
 *  address; openPlayer: another profile, from one of the games. */
@Composable
fun PlayerScreen(library: Library, username: String, settings: Settings, review: (String) -> Unit, open: (String) -> Unit,
                 openPlayer: (String) -> Unit, back: () -> Unit) = Screen(underTop = true) {
    var visit by remember(username) { mutableStateOf<Visit?>(null) }
    var problem by remember(username) { mutableStateOf<String?>(null) }
    LaunchedEffect(username) {
        try { visit = library.visit(username) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { problem = error.told(settings.platform) }
    }
    DisposableEffect(visit) { val seen = visit; onDispose { seen?.close() } }
    val scope = rememberCoroutineScope()
    fun kept(game: Game, then: (String) -> Unit) { scope.launch { visit?.game(game.url)?.let { (whole, pgn) -> library.keep(whole, pgn); then(game.url) } } }
    val search = rememberSearch()
    val changes by produceState(0, visit) { visit?.changes?.collect { value = it } }
    val list = rememberLazyListState()
    val found = rememberFound(visit, search, list, changes)
    // Months are asked for one at a time, only while there is room for more: at the end of the list, or for what is looked for.
    var loading by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(visit, search.filter, found.nearEnd, found.short, changes) {
        val visited = visit ?: return@LaunchedEffect
        if (!found.nearEnd || !found.short) return@LaunchedEffect
        val month = visited.next(search.filter) ?: return@LaunchedEffect
        delay(if (search.filter == GameFilter()) 0 else 400) // while typing
        loading = month
        try { visited.load(month); problem = null }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { problem = error.told(settings.platform) }
        finally { loading = null }
    }
    fun another(name: String) { if (!name.equals(username, ignoreCase = true)) openPlayer(name) }
    val older = if (visit == null || problem != null) null else loading
    GamesPage(username, search, list, found, Sync(running = visit == null || visit?.next(search.filter) != null, error = problem), ::another, back, visit != null,
        heading = { HistoryTitle(null) }, profile = { Profile(library, username, settings, null, visit?.about) }, more = {
            if (visit == null && problem == null) item("loading") { NoGames("Loading games…") }
            older?.let { month -> item("older") { NoGames("Looking through ${monthName(month)}…") } }
        }) { game -> GameRow(game, username, library, { kept(game, review) }, ::another) { kept(game, open) } }
}

/** "March 2025" of a platform's "2025/03". */
private fun monthName(month: String) = YearMonth.parse(month.replace('/', '-')).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
