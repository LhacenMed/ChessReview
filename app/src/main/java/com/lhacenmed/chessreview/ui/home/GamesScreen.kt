package com.lhacenmed.chessreview.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Sync
import com.lhacenmed.chessreview.platform.PLATFORMS
import com.lhacenmed.chessreview.platform.told
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.ui.design.Corners
import com.lhacenmed.chessreview.ui.design.Danger
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Input
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.ReviewButton
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.SecondaryButton
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.design.rememberTabListState
import com.lhacenmed.chessreview.ui.game.TitleBadge
import com.lhacenmed.chessreview.ui.player.Avatar
import com.lhacenmed.chessreview.ui.player.Flair
import com.lhacenmed.chessreview.ui.player.MemberBadge
import com.lhacenmed.chessreview.ui.player.rememberPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The linked player's games, or the way to link one. */
@Composable
fun GamesScreen(library: Library, settings: Settings, analyse: () -> Unit, review: (String) -> Unit, openPlayer: (String) -> Unit, open: (String) -> Unit) {
    if (settings.account == null) LinkAccount(library, analyse) else GameList(library, settings.account, settings, review, openPlayer, open)
}

/** The linked player's games alone, to pick one to analyse. */
@Composable
fun HistoryScreen(library: Library, account: String?, review: (String) -> Unit, openPlayer: (String) -> Unit, open: (String) -> Unit, back: () -> Unit) {
    if (account == null) return Screen {
        TopBar("Game History", back)
        LinkAccount(library)
    }
    val search = rememberSearch()
    val changes by library.changes.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val found = rememberFound(library, search, list, changes, library::knownGames)
    Screen(underTop = true) {
        GamesPage("Game History", search, list, found, Sync(), openPlayer, back) { GameRow(it, account, library, { review(it.url) }, openPlayer) { open(it.url) } }
    }
}

@Composable
internal fun NoGames(said: String) =
    Text(said, style = Type.body, color = palette.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(48.dp))

@Composable
private fun LinkAccount(library: Library, analyse: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val platform = PLATFORMS.first() // shortcut: there is one; let the user choose once there are more
    val username = rememberTextFieldState()
    var linking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(username.text) { problem = null }
    fun link() {
        if (username.text.isBlank() || linking) return
        linking = true
        problem = null
        scope.launch {
            try {
                library.link(platform, username.text.toString())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                problem = error.told(platform)
            }
            linking = false
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 24.dp),
        Arrangement.Center, Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.logo_pawn), null, Modifier.size(84.dp))
        Text("Chess Review", style = Type.title, color = palette.textPrimary, modifier = Modifier.padding(top = 16.dp))
        Text("Enter your ${platform.name} username to load your games.",
            style = Type.body, color = palette.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).widthIn(max = 420.dp))
        Input(username, Modifier.padding(top = 24.dp).widthIn(max = 420.dp).fillMaxWidth(), "${platform.name} username", problem = problem, action = ImeAction.Go) { link() }
        PrimaryButton(if (linking) "Connecting…" else "Load My Games", Modifier.padding(top = 16.dp).widthIn(max = 420.dp).fillMaxWidth(),
            enabled = username.text.isNotBlank() && !linking, onClick = { link() })
        if (analyse != null) SecondaryButton("Analyse a Game", Modifier.padding(top = 12.dp).widthIn(max = 420.dp).fillMaxWidth(), onClick = analyse)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GameList(library: Library, account: String, settings: Settings, review: (String) -> Unit, openPlayer: (String) -> Unit, open: (String) -> Unit) {
    val sync by library.sync.collectAsStateWithLifecycle()
    val changes by library.changes.collectAsStateWithLifecycle()
    val search = rememberSearch()
    val list = rememberTabListState()
    val found = rememberFound(library, search, list, changes, library::knownGames)
    val standing by produceState(library.knownStanding, account, changes) { value = library.standing() }
    val about by library.about.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { library.refresh() } // new games since last time
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(pulled) {
        if (!pulled) return@LaunchedEffect
        library.refresh(asked = true)
        delay(500) // seen to do something, also where it fails at once
        library.sync.first { !it.running }
        pulled = false
    }

    GamesPage(account, search, list, found, sync, openPlayer, heading = { HistoryTitle(standing) }, profile = { Profile(library, account, settings, standing, about) }, refresh = pulled to { pulled = true }) {
        GameRow(it, account, library, { review(it.url) }, openPlayer) { open(it.url) }
    }
}

/** How loading the games goes, while there is something to say. */
@Composable
fun SyncState(sync: Sync) {
    sync.error?.let { Text(it, style = Type.caption, color = Danger, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
    if (sync.running && sync.total > 1) LinearProgressIndicator({ sync.done.toFloat() / sync.total }, Modifier.fillMaxWidth().height(2.dp), color = Green, trackColor = palette.raised, drawStopIndicator = {})
}

/** The way to someone's profile by the name typed. */
@Composable
internal fun VisitRow(username: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Profile", onClick = onClick).padding(horizontal = 12.dp).height(56.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(24.dp), tint = palette.icon)
        Text(username, style = Type.strong, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("Profile", style = Type.label, color = palette.textMuted)
        Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = palette.textMuted)
    }
    Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(1.dp).background(palette.textPrimary.copy(alpha = 0.055f)))
}

class TimeClass(val name: String, val icon: Int, val color: Color)

val TIME_CLASSES = linkedMapOf("rapid" to TimeClass("Rapid", R.drawable.ic_rapid, Green), "blitz" to TimeClass("Blitz", R.drawable.ic_blitz, Color(0xFFFAD541)),
    "bullet" to TimeClass("Bullet", R.drawable.ic_bullet, Color(0xFFA48944)), "daily" to TimeClass("Daily", R.drawable.ic_daily, Color(0xFFF0AB22)))

@Composable
fun TimeIcon(timeClass: String, size: Dp) {
    val look = TIME_CLASSES[timeClass] ?: TIME_CLASSES.getValue("rapid")
    Icon(painterResource(look.icon), look.name, Modifier.size(size), tint = look.color)
}

/** A game against someone: how it went for the player whose list this is, how accurate they were, or else its review. */
@Composable
internal fun GameRow(game: Game, account: String, library: Library, review: () -> Unit, openPlayer: (String) -> Unit, open: () -> Unit) {
    val white = game.isWhite(account)
    val name = if (white) game.black else game.white
    val rating = if (white) game.blackRating else game.whiteRating
    val player = rememberPlayer(library, name, game)
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 12.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        TimeIcon(game.timeClass, 24.dp)
        Spacer(Modifier.width(4.dp))
        // The picture leads to the opponent's profile, the rest of the row to the game; only someone there is a profile of.
        val profile = if (player != null) Modifier.clip(Corners.small).clickable(onClickLabel = "Profile") { openPlayer(player.username) } else Modifier
        Box(Modifier.size(48.dp).then(profile), Alignment.Center) { Avatar(player?.avatar, 32.dp, corners = 3.dp) }
        Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MemberBadge(player, Modifier.padding(end = 4.dp))
            player?.title?.let { TitleBadge(it) }
            Text(name, style = Type.strong, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (rating > 0) Text("($rating)", style = Type.body, color = palette.textPrimary.copy(alpha = 0.73f),
                maxLines = 1, modifier = Modifier.padding(start = 4.dp))
            Flair(player)
        }
        val (mark, said) = when {
            game.winner == null -> R.drawable.result_drawn to "Drawn"
            game.winner == (if (white) 'w' else 'b') -> R.drawable.result_won to "Won"
            else -> R.drawable.result_lost to "Lost"
        }
        Image(painterResource(mark), said)
        // The platform's own until the game is reviewed here; none where it was reviewed nowhere.
        val accuracy = (game.accuracy ?: game.platformAccuracy)?.let { if (white) it.first else it.second }
        Spacer(Modifier.width(12.dp))
        if (accuracy == null) ReviewButton(40.dp, 20.7.dp, 4.5.dp, review)
        else Box(Modifier.height(48.dp).widthIn(min = 40.dp).clip(Corners.small).clickable(onClickLabel = "Game Review", role = Role.Button, onClick = review), Alignment.Center) {
            Text("%.1f".format(accuracy), style = Type.body, color = palette.textPrimary.copy(alpha = 0.86f), maxLines = 1)
        }
    }
    Box(Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(1.dp).background(palette.textPrimary.copy(alpha = 0.055f)))
}
