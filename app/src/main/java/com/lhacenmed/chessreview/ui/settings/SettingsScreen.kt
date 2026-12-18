package com.lhacenmed.chessreview.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.settings.STRENGTHS
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.sound.Sounds
import com.lhacenmed.chessreview.ui.analysis.EngineDownload
import com.lhacenmed.chessreview.ui.coach.Coaches
import com.lhacenmed.chessreview.ui.design.Danger
import com.lhacenmed.chessreview.ui.design.Divider
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Hint
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.Section
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.game.TitleBadge
import com.lhacenmed.chessreview.ui.player.Avatar
import com.lhacenmed.chessreview.ui.player.Flag
import com.lhacenmed.chessreview.ui.player.Flair
import com.lhacenmed.chessreview.ui.player.MemberBadge
import com.lhacenmed.chessreview.ui.player.countryName
import com.lhacenmed.chessreview.ui.player.rememberPlayer
import kotlinx.coroutines.launch

/** The parts of the settings, each on a page of its own. */
enum class SettingsPage(val title: String, val about: String, val icon: Int) {
    THEME("Theme", "Board, pieces, background, sounds", R.drawable.ic_palette),
    REVIEW("Game Review", "Depth, arrows, key moves, coach", R.drawable.ic_star),
    ENGINE("Analysis Board", "Engine time and power, lines", R.drawable.ic_engine),
    UPDATES("Updates", "Version, channel, automatic updates", R.drawable.ic_update),
}

typealias Change = ((Settings) -> Settings) -> Unit

/** The list of pages, with the linked account on top. profile: shows it, or the way to link one. */
@Composable
fun ColumnScope.SettingsHome(settings: Settings, library: Library, profile: () -> Unit, open: (SettingsPage) -> Unit) {
    val scope = rememberCoroutineScope()
    var unlinking by remember { mutableStateOf(false) }
    Page {
        EngineDownload(Modifier.padding(top = 12.dp))
        Section("Account") { Account(settings.account, library, profile) { unlinking = true } }
        Section("Settings") {
            SettingsPage.entries.forEachIndexed { i, page ->
                if (i > 0) Divider(Modifier.padding(start = 54.dp))
                Entry(page.icon, page.title, page.about, Modifier.clickable(role = Role.Button) { open(page) }) {
                    Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = palette.textMuted)
                }
            }
        }
        Text("Positions are searched by Stockfish, on this phone. Chess Review is not affiliated with Chess.com.",
            style = Type.caption, color = palette.textMuted, modifier = Modifier.padding(horizontal = 4.dp, vertical = 20.dp))
    }
    if (unlinking) AlertDialog({ unlinking = false }, containerColor = palette.bar,
        title = { Text("Unlink ${settings.account}?", style = Type.title) },
        text = { Text("Their games and the reviews you made are removed from this phone. Nothing changes on Chess.com.", style = Type.body) },
        confirmButton = { TextButton({ unlinking = false; scope.launch { library.unlink() } }, colors = ButtonDefaults.textButtonColors(contentColor = Danger)) { Text("Unlink") } },
        dismissButton = { TextButton({ unlinking = false }) { Text("Cancel") } })
}

/** Who is linked, as their profile has them; a tap goes there. Without one, a place for them. */
@Composable
private fun Account(account: String?, library: Library, profile: () -> Unit, unlink: () -> Unit) {
    val player = account?.let { rememberPlayer(library, it) }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = profile).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(player?.avatar, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MemberBadge(player, Modifier.padding(end = 4.dp))
                player?.title?.let { TitleBadge(it) }
                Text(if (account == null) "Link your account" else player?.username ?: account, style = Type.smallButton, color = palette.textPrimary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                player?.country?.let { Hint(countryName(it)) { Flag(it) } }
                Flair(player)
            }
            Text(if (account == null) "Your Chess.com games, profile and theme" else player?.name ?: "Linked Chess.com player", style = Type.caption, color = palette.textMuted)
        }
        if (account != null) TextButton(unlink, colors = ButtonDefaults.textButtonColors(contentColor = Danger)) { Text("Unlink") }
        else Icon(painterResource(R.drawable.ic_next), null, Modifier.padding(end = 8.dp).size(18.dp), tint = palette.textMuted)
    }
}

@Composable
fun SettingsScreen(page: SettingsPage, settings: Settings, change: Change, sounds: Sounds, followLook: (Boolean) -> Unit, back: () -> Unit,
                   openChangelog: () -> Unit = {}, openCommits: () -> Unit = {}) = Screen(underBottom = page == SettingsPage.THEME) {
    TopBar(page.title, back)
    when (page) {
        SettingsPage.THEME -> ThemeSettings(settings, change, sounds, followLook)
        SettingsPage.REVIEW -> Page { ReviewSettings(settings, change) }
        SettingsPage.ENGINE -> Page { EngineSettings(settings, change) }
        SettingsPage.UPDATES -> Page { UpdatesSettings(openChangelog, openCommits) }
    }
}

@Composable
private fun ColumnScope.Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f).align(Alignment.CenterHorizontally).verticalScroll(rememberScrollState()).widthIn(max = 600.dp).fillMaxWidth()
        .padding(horizontal = 16.dp).padding(bottom = 24.dp), content = content)
}

@Composable
private fun ReviewSettings(settings: Settings, change: Change) {
    Section("Analysis") {
        Choice("Strength", STRENGTHS, settings.depth,
            "Deeper finds more and takes longer. The open game is reviewed again; each strength is kept") { value -> change { it.copy(depth = value) } }
    }
    Section("Arrows") {
        Toggle("Best move", settings.bestArrows) { on -> change { it.copy(bestArrows = on) } }
        Toggle("Coach", settings.coachArrows, "Threats, targets and the opponent’s answer") { on -> change { it.copy(coachArrows = on) } }
    }
    Section("Moves") {
        Choice("Key moves of", listOf("both" to "Both", "me" to "Myself", "opponent" to "Opponent"), settings.keyMoves,
            "Whose moves Next stops at") { value -> change { it.copy(keyMoves = value) } }
        Toggle("Verdicts on the board", settings.badges) { on -> change { it.copy(badges = on) } }
        Choice("Evaluation bar", listOf("above" to "Above the board", "beside" to "Beside it", "" to "Off"),
            if (!settings.evalBar) "" else if (settings.evalBeside) "beside" else "above") { value -> change { it.copy(evalBar = value != "", evalBeside = value == "beside") } }
    }
    Section("Show moves") {
        Toggle("Play by itself", settings.autoplay) { on -> change { it.copy(autoplay = on) } }
        Choice("Time between moves", listOf(500 to "0.5 s", 900 to "0.9 s", 1500 to "1.5 s", 2500 to "2.5 s"), settings.autoplayDelay) { value -> change { it.copy(autoplayDelay = value) } }
    }
    Section("Coach") {
        Toggle("Coach’s picture", settings.coach) { on -> change { it.copy(coach = on) } }
        if (settings.coach) Coaches(settings, change)
        Toggle("Voice", settings.voice, "Read the coach’s words aloud") { on -> change { it.copy(voice = on) } }
    }
}

@Composable
private fun EngineSettings(settings: Settings, change: Change) {
    Section("Engine") {
        Toggle("Engine on", settings.engineOn) { on -> change { it.copy(engineOn = on) } }
        Choice("Keep thinking", listOf(10 to "10 s", 30 to "30 s", 120 to "2 min", 0 to "No limit"), settings.seconds) { value -> change { it.copy(seconds = value) } }
        Choice("Power", listOf(1 to "Light", 2 to "Balanced", 0 to "Full"), settings.power,
            "More power thinks deeper and warms the phone more. Reviews use it too") { value -> change { it.copy(power = value) } }
    }
    Section("Board") {
        Toggle("Judge moves as I play", settings.liveVerdicts, "Best, mistake, blunder… on every move you try") { on -> change { it.copy(liveVerdicts = on) } }
        Toggle("Engine lines", settings.engineLines) { on -> change { it.copy(engineLines = on) } }
    }
}

@Composable
internal fun Entry(icon: Int, title: String, about: String, modifier: Modifier = Modifier, end: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Green)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = Type.strong, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(about, style = Type.caption, color = palette.textMuted)
        }
        end()
    }
}

@Composable
fun Toggle(title: String, on: Boolean, about: String? = null, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change).alpha(if (enabled) 1f else 0.45f).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = Type.body, color = palette.textPrimary)
            if (about != null) Text(about, style = Type.caption, color = palette.textMuted)
        }
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Green, checkedThumbColor = Color.White,
            uncheckedTrackColor = palette.selected, uncheckedThumbColor = palette.textMuted, uncheckedBorderColor = palette.selected))
    }
}

/** One of a few short values, as chips under their name. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, about: String? = null, choose: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = Type.body, color = palette.textPrimary)
        if (about != null) Text(about, style = Type.caption, color = palette.textMuted)
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for ((value, name) in options) Text(name, style = Type.label, color = if (value == selected) Color.White else palette.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (value == selected) Green else palette.selected)
                    .selectable(value == selected, role = Role.RadioButton) { choose(value) }.padding(horizontal = 14.dp, vertical = 9.dp))
        }
    }
}
