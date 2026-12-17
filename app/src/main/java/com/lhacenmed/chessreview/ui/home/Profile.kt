package com.lhacenmed.chessreview.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.games.About
import com.lhacenmed.chessreview.games.Badge
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Standing
import com.lhacenmed.chessreview.games.Sync
import com.lhacenmed.chessreview.look.rememberBoardLook
import com.lhacenmed.chessreview.settings.Settings
import com.lhacenmed.chessreview.ui.board.drawPiece
import com.lhacenmed.chessreview.ui.design.Hint
import com.lhacenmed.chessreview.ui.design.Tip
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.color
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.design.panel
import com.lhacenmed.chessreview.ui.game.TitleBadge
import com.lhacenmed.chessreview.ui.player.Avatar
import com.lhacenmed.chessreview.ui.player.Flag
import com.lhacenmed.chessreview.ui.player.Flair
import com.lhacenmed.chessreview.ui.player.MemberBadge
import com.lhacenmed.chessreview.ui.player.countryName
import com.lhacenmed.chessreview.ui.player.rememberPicture
import com.lhacenmed.chessreview.ui.player.rememberPlayer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

private val VALUE = Type.smallButton.copy(fontSize = 13.5.sp)
private val HEADING = Type.smallButton.copy(fontSize = 14.sp)

/** The linked player on top of their games, as on their page on Chess.com. */
@Composable
fun Profile(library: Library, account: String, settings: Settings, standing: Standing?, sync: Sync) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val player = rememberPlayer(library, account)
    val about by library.about.collectAsStateWithLifecycle()
    val columns = maxOf(5, (maxWidth / 90.dp).toInt())
    val square = maxWidth / columns
    Banner(settings, columns, square)
    Column {
        Spacer(Modifier.height(square * 2 - 20.dp))
        Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp)) {
            Avatar(player?.avatar, 96.dp)
            // The less there is to say under the name, the larger it is.
            val under = listOfNotNull(player?.name, about?.location, about?.badges?.ifEmpty { null }).size
            Column(Modifier.heightIn(min = 96.dp), Arrangement.Center) {
                Row(Modifier.heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (about == null) { // else they are among the badges
                        MemberBadge(player, Modifier.padding(end = 4.dp))
                        player?.title?.let { TitleBadge(it) }
                    }
                    Text(player?.username ?: account, style = Type.smallButton.copy(fontSize = when (under) { 0 -> 22.sp; 1 -> 19.sp; else -> 16.sp }), color = palette.textPrimary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    player?.country?.let { Hint(countryName(it)) { Flag(it) } }
                    if (player?.flair?.contains("/System/") != true) Flair(player) // those everyone of a kind has, which the badges say
                }
                player?.name?.let {
                    Box(Modifier.padding(top = 2.dp).heightIn(min = 20.dp), Alignment.CenterStart) {
                        Text(it, style = Type.strong.copy(fontSize = 14.sp), color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                about?.location?.let {
                    Row(Modifier.heightIn(min = 17.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_place), "Location", Modifier.size(12.dp), tint = palette.textMuted)
                        Text(it, style = Type.strong.copy(fontSize = 14.sp), color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                about?.badges?.ifEmpty { null }?.let { badges ->
                    Row(Modifier.padding(top = 3.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { badges.forEach { Role(it) } }
                }
            }
        }
        about?.status?.let { Text(it, style = Type.body.copy(fontSize = 14.sp), color = palette.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp).padding(top = 12.dp)) }
        Row(Modifier.padding(horizontal = 12.dp).padding(top = 12.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Fact(player?.joined?.let { DATE.format(Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault())) }, "Joined")
            if (about == null) Fact(player?.followers?.let { "%,d".format(it) }, "Followers")
            about?.friends?.let { Fact("%,d".format(it), "Friends") }
            about?.views?.let { Fact("%,d".format(it), "Views") }
        }
        about?.let { Cards(it) }
        val ratings = about?.ratings?.ifEmpty { null } ?: standing?.ratings.orEmpty()
        if (ratings.isNotEmpty()) {
            Text("Stats", style = HEADING, color = palette.textPrimary, modifier = Modifier.padding(start = 12.dp, top = 28.dp, bottom = 12.dp))
            val shown = ratings.filter { (kind) -> kind in RATED }
            val few = square * columns >= 12.dp + 118.dp * shown.size // then they share the width
            Row((if (few) Modifier else Modifier.horizontalScroll(rememberScrollState())).padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp)) {
                for ((kind, rating) in shown) RATED[kind]?.let { (icon, name) -> Column((if (few) Modifier.weight(1f).height(106.dp) else Modifier.size(106.dp)).panel(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Image(painterResource(icon), null, Modifier.size(40.dp))
                    Text("$rating", style = Type.smallButton.copy(fontSize = 16.sp), color = palette.textPrimary.copy(alpha = 0.87f), modifier = Modifier.padding(top = 8.dp))
                    Text(name, style = Type.strong.copy(fontSize = 12.sp), color = palette.textMuted, modifier = Modifier.padding(top = 2.5.dp))
                } }
            }
        }
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 28.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Game History", style = HEADING, color = palette.textPrimary)
            if (standing != null) Text("%,d".format(standing.games), style = Type.strong.copy(fontSize = 11.sp), color = palette.textSecondary,
                modifier = Modifier.padding(start = 5.dp).clip(RoundedCornerShape(8.dp)).background(palette.textPrimary.copy(alpha = 0.1f)).padding(horizontal = 5.dp, vertical = 1.dp))
            Spacer(Modifier.weight(1f))
            Text("Accuracy", style = Type.body.copy(fontSize = 14.sp), color = palette.textSecondary)
        }
        SyncState(sync)
    }
}

private val DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

/** What Chess.com rates, as it draws it there. */
private val RATED = mapOf("rapid" to (R.drawable.stat_rapid to "Rapid"), "blitz" to (R.drawable.stat_blitz to "Blitz"), "bullet" to (R.drawable.stat_bullet to "Bullet"),
    "daily" to (R.drawable.stat_daily to "Daily"), "puzzles" to (R.drawable.stat_puzzles to "Puzzles"))

/** A corner of the board the player has chosen, with their pieces, going over into the background. */
@Composable
private fun Banner(settings: Settings, columns: Int, square: Dp) {
    val look = rememberBoardLook(settings)
    Canvas(Modifier.fillMaxWidth().height(square * 2.26f).graphicsLayer(alpha = 0.4f, compositingStrategy = CompositingStrategy.Offscreen).clipToBounds()) {
        val side = size.width / columns
        for (row in 0..2) for (column in 0 until columns) {
            val at = Offset(column * side, row * side)
            val image = look.theme.image
            if (image == null) drawRect(if ((row + column) % 2 == 0) look.theme.light else look.theme.dark, at, Size(side, side))
            else drawImage(image, IntOffset(column % 8 * image.width / 8, (6 + row) % 8 * image.height / 8), IntSize(image.width / 8, image.height / 8),
                IntOffset(at.x.roundToInt(), at.y.roundToInt()), IntSize(ceil(side).toInt(), ceil(side).toInt()))
            if (row < 2) drawPiece(look.pieces.getValue(if (row == 0) 'P' else "RQKBN"[column % 5]), at, side)
        }
        drawRect(Brush.verticalGradient(0.505f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }
}

/** How a badge looks: its icon, then its tile and the icon's colour in the dark, and in the light. */
private class RoleLook(val icon: Int, dark: Pair<Long, Long>, light: Pair<Long, Long>, val size: Dp = 16.dp) {
    val dark = Color(dark.first) to Color(dark.second)
    val light = Color(light.first) to Color(light.second)
}

private val STREAMER = RoleLook(R.drawable.role_streamer, 0xFF5E53D9 to 0xFFC9ACFF, 0xFFD5C6FF to 0xFF5E53D9)
private val ROLES = mapOf(
    "staff" to RoleLook(R.drawable.role_staff, 0xFF305730 to 0xFF81B64C, 0xFF5D9948 to 0xFFB2E068, 13.5.dp),
    "titled" to RoleLook(R.drawable.role_titled, 0xFF7C2929 to 0xFFFFB5B9, 0xFF7C2929 to 0xFFFFB5B9),
    "gold" to RoleLook(R.drawable.role_gold, 0xFF99580E to 0xFFF7C631, 0xFFFCE26A to 0xFFCF8D1B),
    "platinum" to RoleLook(R.drawable.role_platinum, 0xFF324660 to 0xFFAED0F0, 0xFFD0E6FB to 0xFF486688),
    "diamond" to RoleLook(R.drawable.role_diamond, 0xFF0069AB to 0xFF83DEFC, 0xFF009FD9 to 0xFF83DEFC),
    "moderator" to RoleLook(R.drawable.role_moderator, 0xFF324660 to 0xFF749BBF, 0xFFAED0F0 to 0xFF486688),
    "coach" to RoleLook(R.drawable.role_coach, 0xFF543426 to 0xFFCA9350, 0xFFFBEBC1 to 0xFF9D6C3E),
    "blogger" to RoleLook(R.drawable.role_blogger, 0xFF09505F to 0xFF26C2A3, 0xFFDDFFF5 to 0xFF109888),
    "twitch_streamer" to STREAMER, "youtube_streamer" to STREAMER,
)

/** What a player is on Chess.com; it says so when it is tapped. One that is not known here is left out. */
@Composable
private fun Role(badge: Badge) {
    val look = ROLES[badge.id] ?: return
    val (tile, icon) = if (palette.light) look.light else look.dark
    Tip(listOfNotNull(badge.name, badge.more).joinToString("\n")) { show ->
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(5.dp)).background(tile).clickable(onClickLabel = badge.name, onClick = show), Alignment.Center) {
            Icon(painterResource(look.icon), badge.name, Modifier.size(look.size), tint = icon)
        }
    }
}

/** How a puzzle tier looks: its piece, what its level is outlined with, and its card's colour in the dark and in the light. */
private class TierLook(val icon: Int, outline: Long, dark: Long, light: Long) {
    val outline = Color(outline)
    val dark = Color(dark)
    val light = Color(light)
}

private val TIERS = mapOf(
    "wood" to TierLook(R.drawable.tier_wood, 0xFF543426, 0xFFCA9350, 0xFF9D6C3E),
    "stone" to TierLook(R.drawable.tier_stone, 0xFF4B4847, 0xFFBEBDB9, 0xFF8B8987),
    "bronze" to TierLook(R.drawable.tier_bronze, 0xFF6A4632, 0xFFCF8D1B, 0xFFB27314),
    "silver" to TierLook(R.drawable.tier_silver, 0xFF324660, 0xFFAED0F0, 0xFF749BBF),
    "crystal" to TierLook(R.drawable.tier_crystal, 0xFF0B548C, 0xFF009FD9, 0xFF009FD9),
    "elite" to TierLook(R.drawable.tier_elite, 0xFF881822, 0xFFFF6352, 0xFFFA412D),
    "champion" to TierLook(R.drawable.tier_champion, 0xFF99580E, 0xFFF7C631, 0xFFCF8D1B),
    "legend" to TierLook(R.drawable.tier_legend, 0xFF4B4847, 0xFFF8F8F8, 0xFF4B4847),
)

private val LEAGUES = mapOf("wood" to R.drawable.league_wood, "stone" to R.drawable.league_stone, "bronze" to R.drawable.league_bronze, "silver" to R.drawable.league_silver,
    "crystal" to R.drawable.league_crystal, "emerald" to R.drawable.league_emerald, "amethyst" to R.drawable.league_amethyst, "elite" to R.drawable.league_elite,
    "champion" to R.drawable.league_champion, "legend" to R.drawable.league_legend)

/** The streak, the puzzle tier with its level, and the league. What is not known, or has no picture yet, has no card. */
@Composable
private fun Cards(about: About) {
    val flame = rememberPicture(about.streak?.flame)
    val tier = about.puzzles?.let { (tier, level) -> TIERS[tier]?.let { Triple(it, tier, level) } }
    val league = about.league?.let { (code, name) -> LEAGUES[code]?.let { it to name } }
    if (flame == null && tier == null && league == null) return
    Row(Modifier.padding(horizontal = 12.dp).padding(top = 12.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (about.streak != null && flame != null) Card("${about.streak.days} ${if (about.streak.days == 1) "day" else "days"}", "Streak", Color(0xFF000000 or about.streak.color.toLong())) {
            Image(flame.asImageBitmap(), null, Modifier.size(32.dp))
        }
        tier?.let { (look, name, level) ->
            Card(name.replaceFirstChar(Char::uppercase), "Puzzles, level $level", if (palette.light) look.light else look.dark) {
                Image(painterResource(look.icon), null, Modifier.size(28.7.dp))
                // Part of the picture, so as large as that whatever the size of text.
                val style = Type.smallButton.copy(fontSize = with(LocalDensity.current) { 13.5.dp.toSp() }, fontWeight = FontWeight.ExtraBold)
                val outline = with(LocalDensity.current) { 4.dp.toPx() }
                Box(Modifier.padding(bottom = 1.7.dp).clearAndSetSemantics {}) {
                    Text("$level", style = style.copy(drawStyle = Stroke(outline, join = StrokeJoin.Round)), color = look.outline)
                    Text("$level", style = style, color = Color.White)
                }
            }
        }
        league?.let { (cup, name) -> Card(name, "League", Color(0xFFCA9350)) { Image(painterResource(cup), null, Modifier.size(32.dp, 20.dp)) } }
    }
}

@Composable
private fun RowScope.Card(name: String, what: String, color: Color, picture: @Composable BoxScope.() -> Unit) = Column(Modifier.weight(1f).heightIn(min = 78.7.dp)
    .clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = 0.2f)).padding(top = 12.dp).semantics(mergeDescendants = true) { contentDescription = what }, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(32.dp), Alignment.Center, content = picture)
    Box(Modifier.padding(vertical = 5.dp).heightIn(min = 21.dp), Alignment.Center) { Text(name, style = HEADING, color = palette.textPrimary, maxLines = 1) }
}

@Composable
private fun RowScope.Fact(value: String?, name: String) = Column(Modifier.weight(1f)) {
    Text(value ?: "–", style = VALUE, color = palette.textPrimary, maxLines = 1)
    Text(name, style = Type.strong.copy(fontSize = 12.sp), color = palette.textMuted, modifier = Modifier.padding(top = 4.dp))
}
