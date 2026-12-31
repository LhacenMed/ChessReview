package com.lhacenmed.chessreview

import com.lhacenmed.chessreview.ui.design.LocalTabTapped
import kotlinx.coroutines.flow.MutableSharedFlow
import android.Manifest
import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color.TRANSPARENT
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.capture.CaptureService
import com.lhacenmed.chessreview.chess.Explored
import com.lhacenmed.chessreview.chess.START_FEN
import com.lhacenmed.chessreview.chess.Tree
import com.lhacenmed.chessreview.chess.explore
import com.lhacenmed.chessreview.chess.legalFen
import com.lhacenmed.chessreview.chess.parsePgn
import com.lhacenmed.chessreview.games.OpenGame
import com.lhacenmed.chessreview.settings.Settings as AppSettings
import com.lhacenmed.chessreview.sound.Voice
import com.lhacenmed.chessreview.ui.nav.Nav
import com.lhacenmed.chessreview.ui.nav.Places
import com.lhacenmed.chessreview.ui.analysis.AnalysisActions
import com.lhacenmed.chessreview.ui.analysis.AnalysisHome
import com.lhacenmed.chessreview.ui.analysis.AnalysisScreen
import com.lhacenmed.chessreview.ui.analysis.CaptureControls
import com.lhacenmed.chessreview.ui.analysis.LocalNetwork
import com.lhacenmed.chessreview.ui.analysis.SavedList
import com.lhacenmed.chessreview.ui.analysis.SetupScreen
import com.lhacenmed.chessreview.ui.coach.LocalCoach
import com.lhacenmed.chessreview.ui.coach.coachPicture
import com.lhacenmed.chessreview.ui.design.Backdrop
import com.lhacenmed.chessreview.ui.design.ChessReviewTheme
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.TabItem
import com.lhacenmed.chessreview.ui.design.isDark
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.game.GameScreen
import com.lhacenmed.chessreview.ui.home.GamesScreen
import com.lhacenmed.chessreview.ui.home.HistoryScreen
import com.lhacenmed.chessreview.play.Setup
import com.lhacenmed.chessreview.analysis.SavedAnalysis
import com.lhacenmed.chessreview.ui.play.BotSetup
import com.lhacenmed.chessreview.ui.play.FriendSetup
import com.lhacenmed.chessreview.ui.play.PlayHome
import com.lhacenmed.chessreview.ui.play.PlayScreen
import com.lhacenmed.chessreview.ui.player.PlayerScreen
import com.lhacenmed.chessreview.ui.player.readPictures
import com.lhacenmed.chessreview.ui.nav.rememberNav
import com.lhacenmed.chessreview.ui.review.ReviewActions
import com.lhacenmed.chessreview.ui.review.ReviewScreen
import com.lhacenmed.chessreview.ui.settings.SettingsHome
import com.lhacenmed.chessreview.ui.settings.SettingsPage
import com.lhacenmed.chessreview.ui.settings.SettingsScreen
import com.lhacenmed.chessreview.ui.settings.ChangelogScreen
import com.lhacenmed.chessreview.ui.settings.CommitsScreen
import com.lhacenmed.chessreview.update.support.UpdateNotifications
import com.lhacenmed.chessreview.update.ui.UpdateGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.layout.onSizeChanged

private const val OPENING = 500L // milliseconds, at most

class MainActivity : ComponentActivity() {
    /** An update notification was tapped: the Updates page is to be opened. */
    private var opensUpdates by mutableStateOf(false)
    /** What another app shared: a game or a position, for the analysis board. */
    private var shared by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) opensUpdates = UpdateNotifications.opensUpdates(intent)
        if (savedInstanceState == null) shared = sharedText(intent)
        enableEdgeToEdge()
        // The system's opening screen stays until what the phone has of the profile can be shown, rather than an empty page.
        runBlocking { withTimeoutOrNull(OPENING) { app.library.opened.join(); readPictures(app.library.knownPictures(), cacheDir) } }
        setContent {
            val settings by app.store.settings.collectAsStateWithLifecycle()
            val dark = isDark(settings.mode)
            SystemBars(dark)
            LaunchedEffect(settings.mode) { // for what the system draws for the app, such as the screen while it opens
                if (Build.VERSION.SDK_INT >= 31) getSystemService(UiModeManager::class.java).setApplicationNightMode(when (settings.mode) {
                    "light" -> UiModeManager.MODE_NIGHT_NO
                    "dark" -> UiModeManager.MODE_NIGHT_YES
                    else -> UiModeManager.MODE_NIGHT_AUTO
                })
            }
            ChessReviewTheme(settings.background, dark, settings.expressive) {
                CompositionLocalProvider(LocalCoach provides if (settings.coach) coachPicture(settings.coachImage) else null, LocalNetwork provides app.network) { App(settings) }
            }
        }
    }

    @Composable
    private fun App(settings: AppSettings) {
        val app = app
        val nav = rememberNav(HOME)
        val tabs = rememberPagerState { 4 }
        val board by app.session.state.collectAsStateWithLifecycle()
        val analysis by app.analyst.analysis.collectAsStateWithLifecycle()
        val match by app.match.state.collectAsStateWithLifecycle()
        LaunchedEffect(settings) { app.match.setHelped(settings.run { playEvalBar || playThreats || playSuggestions || playFeedback || playEngine || playHints }) }
        val change = app.store::changeSettings
        val capture = captureControls { nav.open(SETUP) }
        val voice = remember { Voice(this) }
        // Where each game's review was left: the position, for coming back to it.
        val places = rememberSaveable(saver = mapSaver({ it.toMap() }, { saved -> mutableStateMapOf<String, Int>().apply { saved.forEach { (url, at) -> put(url, at as Int) } } })) { mutableStateMapOf<String, Int>() }
        DisposableEffect(Unit) { onDispose { voice.close() } }
        LifecycleStartEffect(Unit) {
            app.sounds.setVisible(true)
            onStopOrDispose { app.sounds.setVisible(false) }
        }

        /** The opened game; after the app was closed by the system it is read again. */
        @Composable
        fun opened(url: String): OpenGame {
            // One game is open at a time: covered by another's page, this one's is opened again as it is come back to.
            LifecycleStartEffect(url) {
                app.reviews.open(url)
                onStopOrDispose {}
            }
            val open by app.reviews.open.collectAsStateWithLifecycle()
            // Until it is read again, the page is as it was left.
            val shown = remember(url) { arrayOf(OpenGame(url)) }
            open?.takeIf { it.url == url && (it.parsed != null || it.error != null || shown[0].parsed == null) }?.let { shown[0] = it }
            return shown[0]
        }
        /** tried: moves from there that are not the game's, to have on the board as well. */
        fun analyse(open: OpenGame, index: Int, flipped: Boolean, tried: List<Explored> = emptyList()) {
            val (game, parsed) = (open.game ?: return) to (open.parsed ?: return)
            val (tree, at) = tried.fold(Tree.of(parsed.positions) to index) { (tree, at), position -> tree.add(at, position) }
            val evals = open.report?.let { it.positions.map(Explored::fen).zip(it.evals).toMap() }.orEmpty()
            app.session.open(tree, at, flipped, evals, game.title, game.url)
            nav.open(ANALYSIS)
        }
        /** Puts a kept game on the analysis board, at its end, with what its review found. */
        suspend fun putOnBoard(url: String) {
            val (game, pgn) = app.library.game(url) ?: return
            val positions = withContext(Dispatchers.Default) { parsePgn(pgn).positions }
            val evals = app.library.review(url, settings.depth)?.second?.takeIf { it.size == positions.size }.orEmpty()
            app.session.open(Tree.of(positions), positions.lastIndex, game.black.equals(settings.account, ignoreCase = true),
                positions.map(Explored::fen).zip(evals).toMap(), game.title, url)
        }
        /** Puts a pasted FEN or PGN on the analysis board. Throws IllegalArgumentException if it is neither. */
        suspend fun paste(text: String) {
            if (text.trim().substringBefore(' ').count { it == '/' } == 7) app.session.open(Tree.of(listOf(explore(legalFen(text)))), 0)
            else putOnBoard(app.library.import(text))
        }
        fun settingsPage(page: SettingsPage) = nav.open("$SETTINGS ${page.name}")
        fun openPlayer(username: String) = nav.open("$PLAYER $username")

        LaunchedEffect(opensUpdates) {
            if (!opensUpdates) return@LaunchedEffect
            nav.arriveAt("$SETTINGS ${SettingsPage.UPDATES.name}")
            opensUpdates = false
        }
        LaunchedEffect(shared) {
            val text = shared ?: return@LaunchedEffect
            shared = null
            try {
                paste(text)
                nav.arriveAt(ANALYSIS)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (wrong: Exception) {
                Toast.makeText(this@MainActivity, (wrong as? IllegalArgumentException)?.message ?: "This cannot be read", Toast.LENGTH_LONG).show()
            }
        }
        // A newer version found, offered over whatever is open - see UpdateGate.
        val autoPrompt by app.updateSettings.autoPrompt.flow.collectAsStateWithLifecycle(app.updateSettings.autoPrompt.value)
        UpdateGate(isAutoPromptEnabled = autoPrompt)

        // Back on Home's other tabs goes to its first, as Android's tab bars do.
        val tabScope = rememberCoroutineScope()
        val toFirst = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val firstTab: () -> Unit = { tabScope.launch { tabs.animateScrollToPage(0, animationSpec = toFirst) } }
        Places(nav, rootBack = firstTab.takeIf { tabs.targetPage != 0 }) { place ->
            val about = place.substringAfter(' ', "")
            when (place.substringBefore(' ')) {
                GAME -> {
                    val open = opened(about)
                    GameScreen(open, nav.top == place, places[about], settings, app.library, app.sounds, nav::back, { nav.open("$REVIEW $about") },
                        { index, flipped -> analyse(open, index, flipped) }, { settingsPage(SettingsPage.THEME) },
                        glance = app.reviews::glance, calm = app.reviews::release, openPlayer = ::openPlayer)
                }
                REVIEW -> {
                    val open = opened(about)
                    ReviewScreen(open, places[about] ?: 0, { places[about] = it }, settings, app.library, app.sounds, ReviewActions(
                        back = { app.reviews.stop(); nav.back() }, allGames = { app.reviews.stop(); tabs.requestScrollToPage(0); nav.backTo(HOME) },
                        openSettings = { nav.open("$SETTINGS ${SettingsPage.REVIEW.name} $about") }, review = app.reviews::review, stop = app.reviews::stop,
                        analyse = { index, flipped, tried -> analyse(open, index, flipped, tried) },
                        evaluate = app.reviews::evaluate, warmUp = app.reviews::warmUp, release = app.reviews::release,
                        say = voice::say, quiet = voice::stop, openPlayer = ::openPlayer,
                    ))
                }
                ANALYSIS -> AnalysisScreen(board, settings, analysis, app.session, app.sounds, app.analyses, capture, AnalysisActions(
                    change, { settingsPage(SettingsPage.ENGINE) }, { nav.backTo("$REVIEW $it") }, nav::back))
                HISTORY -> {
                    val scope = rememberCoroutineScope()
                    HistoryScreen(app.library, settings.account, { nav.open("$REVIEW $it") }, ::openPlayer, { scope.launch { putOnBoard(it); nav.open(ANALYSIS) } }, nav::back)
                }
                SETUP -> SetupScreen(remember { if (about == NEW) START_FEN else app.session.setupStart() }, settings.bottom == 'b', settings, { position, side, flipped ->
                    app.session.setUp(position, side, flipped).also { if (it == null) { nav.back(); nav.open(ANALYSIS) } }
                }, { text -> paste(text); nav.back(); nav.open(ANALYSIS) }, nav::back)
                SETTINGS -> SettingsScreen(SettingsPage.valueOf(about.substringBefore(' ')), about.substringAfter(' ', "").ifEmpty { null }?.let { opened(it).game }, settings, change, app.sounds, app.library::followLook, nav::back,
                    openChangelog = { nav.open(CHANGELOG) }, openCommits = { nav.open(COMMITS) })
                PLAYER -> PlayerScreen(app.library, about, settings, { nav.open("$REVIEW $it") }, { nav.open("$GAME $it") }, ::openPlayer, nav::back)
                BOTS, FRIEND -> {
                    val you = settings.account ?: "You"
                    val begin = { setup: Setup -> app.match.start(setup); nav.back(); nav.open(PLAYING) }
                    if (place == BOTS) BotSetup(settings, change, you, begin, nav::back) else FriendSetup(settings, change, you, begin, nav::back)
                }
                PLAYING -> {
                    val scope = rememberCoroutineScope()
                    PlayScreen(match, app.match, settings, change, app.sounds,
                        { tree, at, flipped -> app.session.open(tree, at, flipped, title = match?.setup?.let { "${it.white} – ${it.black}" }); nav.open(ANALYSIS) },
                        { tree -> match?.setup?.let { scope.launch { app.analyses.save(SavedAnalysis(System.currentTimeMillis(), "${it.white} – ${it.black}", null, tree, tree.nodes.lastIndex)) } } },
                        nav::back)
                }
                CHANGELOG -> ChangelogScreen(nav::back)
                COMMITS -> CommitsScreen(nav::back)
                else -> Home(settings, nav, tabs, { PlayHome(match, { nav.open(PLAYING) }, { nav.open(BOTS) }, { nav.open(FRIEND) }) }) {
                    val capturing by app.capturing.collectAsStateWithLifecycle()
                    val unsaved = board.capture != null || board.savedAs == null && (board.url != null || (board.tree?.nodes?.size ?: 0) > 1)
                    AnalysisHome(if (capturing) "Positions from your screen show here" else if (unsaved) board.title ?: if (board.savedAs != null) "The position from your screen" else "Not saved yet" else null, { nav.open(ANALYSIS) }, { text -> paste(text); nav.open(ANALYSIS); null }, { nav.open("$SETUP $NEW") }, { app.session.reset(); nav.open(ANALYSIS) },
                        { nav.open(HISTORY) }) { close ->
                        SavedList(app.analyses, app.session, close) { nav.open(ANALYSIS) }
                    }
                }
            }
        }
    }

    @Composable
    private fun Home(settings: AppSettings, nav: Nav, tabs: PagerState, play: @Composable () -> Unit, analysis: @Composable () -> Unit) {
        val scope = rememberCoroutineScope()
        val slide = MaterialTheme.motionScheme.defaultEffectsSpec<Float>() // comes to rest soon: until then the pager takes the taps on a page
        fun show(tab: Int) { scope.launch { tabs.animateScrollToPage(tab, animationSpec = slide) } }
        // A tap on the tab that is open already takes its page back to the top.
        val tapped = remember { List(4) { MutableSharedFlow<Unit>(extraBufferCapacity = 1) } }
        fun tap(tab: Int) { if (tabs.targetPage == tab) tapped[tab].tryEmit(Unit) else show(tab) }
        Column(Modifier.fillMaxSize().background(palette.bar)) {
            // The tab bar is below the pages: none of the system bars at the bottom is theirs to clear, a floating window's own included.
            // The keyboard covers it, and leaves the pages only as much shorter as it is higher.
            var bar by remember { mutableIntStateOf(0) }
            Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)).consumeWindowInsets(WindowInsets(bottom = bar))) {
                // They move over one background.
                Backdrop { HorizontalPager(tabs) { tab -> CompositionLocalProvider(LocalTabTapped provides tapped[tab]) {
                    when (tab) {
                        0 -> Screen(underTop = true) { GamesScreen(app.library, settings, { show(2) }, { nav.open("$REVIEW $it") }, { nav.open("$PLAYER $it") }) { nav.open("$GAME $it") } }
                        1 -> play()
                        2 -> analysis()
                        else -> SettingsHome(settings, app.library, { show(0) }) { nav.open("$SETTINGS ${it.name}") }
                    }
                } } }
            }
            Row(Modifier.fillMaxWidth().onSizeChanged { bar = it.height }.navigationBarsPadding().selectableGroup()) {
                TabItem(R.drawable.ic_home, "Home", tabs.targetPage == 0, Modifier.weight(1f)) { tap(0) }
                TabItem(R.drawable.ic_knight, "Play", tabs.targetPage == 1, Modifier.weight(1f)) { tap(1) }
                TabItem(R.drawable.ic_analysis, "Analysis", tabs.targetPage == 2, Modifier.weight(1f)) { tap(2) }
                TabItem(R.drawable.ic_settings, "Settings", tabs.targetPage == 3, Modifier.weight(1f)) { tap(3) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (UpdateNotifications.opensUpdates(intent)) opensUpdates = true
        sharedText(intent)?.let { shared = it }
    }

    private fun sharedText(intent: Intent) = intent.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)

    @Composable
    private fun captureControls(setUp: () -> Unit): CaptureControls {
        val capturing by app.capturing.collectAsStateWithLifecycle()
        var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(this)) }
        LifecycleResumeEffect(Unit) {
            canOverlay = Settings.canDrawOverlays(this@MainActivity) // back from the system's settings
            onPauseOrDispose {}
        }
        val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data?.takeIf { result.resultCode == RESULT_OK }?.let { CaptureService.start(this, result.resultCode, it) }
        }
        val startCapture = { projection.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            startCapture() // the button works either way; the permission only shows its notification
        }
        return CaptureControls(
            capturing = capturing,
            canOverlay = canOverlay,
            start = { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) else startCapture() },
            stop = { CaptureService.stop(this@MainActivity) },
            allowOverlay = { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
            setUp = setUp,
        )
    }

    /** The system bars' icons, dark on a light theme. */
    @Composable
    private fun SystemBars(dark: Boolean) {
        LaunchedEffect(dark) {
            val style = if (dark) SystemBarStyle.dark(TRANSPARENT) else SystemBarStyle.light(TRANSPARENT, TRANSPARENT)
            enableEdgeToEdge(style, style)
        }
    }

    private companion object {
        // Places, see Nav.
        const val HOME = "home"
        const val GAME = "game"
        const val REVIEW = "review"
        const val ANALYSIS = "analysis"
        const val HISTORY = "history"
        const val SETUP = "setup"
        const val NEW = "new"
        const val SETTINGS = "settings"
        const val CHANGELOG = "changelog"
        const val COMMITS = "commits"
        const val PLAYER = "player"
        const val BOTS = "bots"
        const val FRIEND = "friend"
        const val PLAYING = "playing"
    }
}
