package com.lhacenmed.chessreview.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.app
import com.lhacenmed.chessreview.ui.design.Barred
import com.lhacenmed.chessreview.ui.design.Divider
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.player.Avatar
import com.lhacenmed.chessreview.update.github.Commit
import com.lhacenmed.chessreview.update.github.Commits
import com.lhacenmed.chessreview.update.github.Release
import com.lhacenmed.chessreview.update.github.Releases
import com.lhacenmed.chessreview.update.support.NetworkMonitor
import com.lhacenmed.chessreview.update.ui.ReleaseNotes
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Where a list read from GitHub stands - Sona's `SettingsLoad`. */
private sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data object Empty : Load<Nothing>
    data object Failed : Load<Nothing>
    data class Loaded<T>(val items: List<T>) : Load<T>
}

private fun <T> loadOf(items: List<T>): Load<T> = if (items.isEmpty()) Load.Empty else Load.Loaded(items)

/**
 * A list a page reads from GitHub - Sona's `RemoteList`: the one kept from last time at once, then asked for again
 * each time the device is online while the page is open - and outright on [retry]. A failure never takes away a
 * list already shown; offline with nothing kept, it says so rather than waiting.
 */
private class RemoteList<T>(
    private val scope: CoroutineScope,
    networkMonitor: NetworkMonitor,
    cached: () -> List<T>?,
    private val fetch: suspend (force: Boolean) -> Result<List<T>>,
) {
    private val _load = MutableStateFlow(cached()?.let(::loadOf) ?: Load.Loading)
    val load: StateFlow<Load<T>> = _load.asStateFlow()

    init {
        scope.launch {
            networkMonitor.isOnline.collectLatest { isOnline ->
                when {
                    isOnline -> refresh(force = false)
                    _load.value == Load.Loading -> _load.value = Load.Failed
                }
            }
        }
    }

    /** Asks GitHub now - the Retry row. */
    fun retry() {
        if (_load.value !is Load.Loaded) _load.value = Load.Loading
        scope.launch { refresh(force = true) }
    }

    private suspend fun refresh(force: Boolean) {
        fetch(force)
            .onSuccess { _load.value = loadOf(it) }
            .onFailure { if (_load.value !is Load.Loaded) _load.value = Load.Failed }
    }
}

/** A page of one of these lists: its title over the rows, which [rows] draws once they have loaded. */
@Composable
private fun <T> ListPage(title: String, back: () -> Unit, list: RemoteList<T>, rows: LazyListScope.(List<T>) -> Unit) = Screen(underTop = true) {
    val load by list.load.collectAsStateWithLifecycle()
    val state = rememberLazyListState()
    Barred({ state.canScrollBackward }, bar = { TopBar(title, back) }) { room -> LazyColumn(
        Modifier.align(Alignment.TopCenter).fillMaxHeight().widthIn(max = 600.dp).fillMaxWidth(), state,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = room.calculateTopPadding() + 12.dp, bottom = 12.dp),
    ) {
        when (val current = load) {
            is Load.Loaded -> rows(current.items)
            // Never a status row that draws nothing: the list would take itself to be scrolled past it.
            else -> item(key = "status") { LoadStatus(current, list::retry) }
        }
    } }
}

@Composable
private fun LoadStatus(load: Load<*>, retry: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp)
    when (load) {
        Load.Loading -> Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.load_loading), style = Type.strong, color = palette.textPrimary, modifier = Modifier.weight(1f))
            CircularProgressIndicator(Modifier.size(22.dp), color = Green, strokeWidth = 2.5.dp)
        }
        Load.Empty, Load.Failed -> Column(Modifier.clickable(role = Role.Button, onClick = retry).then(modifier)) {
            Text(stringResource(if (load == Load.Empty) R.string.load_empty else R.string.load_failed), style = Type.strong, color = palette.textPrimary)
            Text(stringResource(R.string.load_retry), style = Type.caption, color = palette.textMuted)
        }
        is Load.Loaded -> Unit
    }
}

/**
 * Every release on the chosen channel, newest first, with its notes - Sona's Changelog: each release titled by
 * its version and the day it came out.
 */
@Composable
fun ChangelogScreen(back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = remember {
        val app = context.app
        val channel = app.updateSettings.channel.value
        RemoteList(
            scope = scope,
            networkMonitor = app.networkMonitor,
            cached = { Releases.cached(context, channel).ifEmpty { null } },
            fetch = { force -> Releases.all(context, channel, force) },
        )
    }
    ListPage(stringResource(R.string.changelog_title), back, list) { releases ->
        releases.forEachIndexed { index, release -> item(key = release.tagName) { ReleaseRow(release, hasDividerAbove = index > 0) } }
    }
}

@Composable
private fun ReleaseRow(release: Release, hasDividerAbove: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        if (hasDividerAbove) Divider()
        Text(
            listOf(release.versionName, formatReleaseDate(release.publishedAt)).joinToString(" · "),
            style = Type.strong, color = palette.textPrimary, modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
        )
        release.notes?.let { notes ->
            ReleaseNotes(markdown = notes, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 16.dp))
        }
    }
}

/** "September 26, 2026", or the date as GitHub wrote it when it cannot be read. */
private fun formatReleaseDate(isoDate: String): String =
    runCatching {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate.substring(0, 10))!!
        SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(date)
    }.getOrDefault(isoDate)

/** What is coming next: the development branch's latest commits, each opening on GitHub - Sona's commit history. */
@Composable
fun CommitsScreen(back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = remember {
        RemoteList(
            scope = scope,
            networkMonitor = context.app.networkMonitor,
            cached = { Commits.cached(context) },
            fetch = { force -> Commits.recent(context, force) },
        )
    }
    ListPage(stringResource(R.string.updates_recent_commits), back, list) { commits ->
        items(commits, key = Commit::sha) { commit -> CommitRow(commit) }
    }
}

@Composable
private fun CommitRow(commit: Commit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(commit.url))) } }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(commit.authorAvatarUrl, 36.dp, corners = 18.dp)
        Column(Modifier.weight(1f)) {
            Text(commit.message, style = Type.strong, color = palette.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(commit.byline(), style = Type.caption, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "a1b2c3d · LhacenMed · Sep 26": which commit, whose, and when. */
private fun Commit.byline(): String =
    listOf(sha, author, formatCommitDate(date)).filter { it.isNotEmpty() }.joinToString(" · ")

/** "Sep 26" - Sona's commit date. */
private fun formatCommitDate(isoDate: String): String =
    runCatching {
        val input = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        SimpleDateFormat("MMM d", Locale.getDefault()).format(input.parse(isoDate)!!)
    }.getOrElse { isoDate.take(10) }
