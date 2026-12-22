package com.lhacenmed.chessreview.ui.player

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Sync
import com.lhacenmed.chessreview.games.Visit
import com.lhacenmed.chessreview.platform.told
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.home.GameRow
import com.lhacenmed.chessreview.ui.home.NoGames
import com.lhacenmed.chessreview.ui.home.Profile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Anyone's profile, as the linked player's own is shown, with their latest games: opened, one is kept to go through and
 *  review as any other. review / open: a kept game by its address; openPlayer: another profile, from one of the games. */
@Composable
fun PlayerScreen(library: Library, username: String, settings: Settings, review: (String) -> Unit, open: (String) -> Unit,
                 openPlayer: (String) -> Unit, back: () -> Unit) = Screen {
    var visit by remember(username) { mutableStateOf<Visit?>(null) }
    var problem by remember(username) { mutableStateOf<String?>(null) }
    LaunchedEffect(username) {
        try { visit = library.visit(username) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { problem = error.told(settings.platform) }
    }
    val scope = rememberCoroutineScope()
    fun kept(game: Game, pgn: String, then: (String) -> Unit) { scope.launch { library.keep(game, pgn); then(game.url) } }
    TopBar(username, back)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        item("profile") { Profile(library, username, settings, null, Sync(error = problem), visit?.about) }
        val games = visit?.games
        when {
            problem != null -> {}
            games == null -> item { NoGames("Loading games…") }
            games.isEmpty() -> item { NoGames("No recent games") }
        }
        items(games.orEmpty(), { it.first.url }) { (game, pgn) ->
            GameRow(game, username, library, { kept(game, pgn, review) }, { if (!it.equals(username, ignoreCase = true)) openPlayer(it) }) { kept(game, pgn, open) }
        }
    }
}
