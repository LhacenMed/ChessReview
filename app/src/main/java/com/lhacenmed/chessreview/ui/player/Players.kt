package com.lhacenmed.chessreview.ui.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.games.Game
import com.lhacenmed.chessreview.games.Library
import com.lhacenmed.chessreview.games.Player
import com.lhacenmed.chessreview.ui.design.Hint
import java.io.File
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A player's picture, or a pawn until it is there. */
@Composable
fun Avatar(url: String?, size: Dp, corners: Dp = 4.dp) {
    val shown = rememberPicture(url)
    Box(Modifier.size(size).clip(RoundedCornerShape(corners)).background(Color(0xFFE6E5E3)), contentAlignment = Alignment.Center) {
        if (shown != null) Image(shown.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Image(painterResource(R.drawable.avatar_pawn), null, Modifier.fillMaxSize(0.778f))
    }
}

/** The picture a player chose to have by their name, if they did. */
@Composable
fun Flair(player: Player?) {
    val picture = rememberPicture(player?.flair ?: return) ?: return
    Hint(player.flairName ?: "Flair") { Image(picture.asImageBitmap(), null, Modifier.size(16.dp)) }
}

/** The badge of a paying member. */
@Composable
fun MemberBadge(player: Player?, modifier: Modifier = Modifier) {
    val (badge, said) = when (player?.membership) {
        "gold" -> R.drawable.member_gold to "Gold member"
        "platinum" -> R.drawable.member_platinum to "Platinum member"
        "diamond" -> R.drawable.member_diamond to "Diamond member"
        else -> return
    }
    Image(painterResource(badge), said, modifier.size(16.dp))
}

@Composable
fun rememberPlayer(library: Library, name: String, game: Game? = null): Player? =
    if (game?.imported == true && !library.isLinked(name)) null // someone on Chess.com with that name need not be them
    else produceState(library.knownPlayer(name), name) { library.player(name).collect { value = it } }.value

/** A picture from the web, kept on the phone; null until it is there. */
@Composable
fun rememberPicture(url: String?): Bitmap? {
    val cache = LocalContext.current.cacheDir
    return produceState(url?.let(pictures::get), url) { value = url?.let { picture(it, cache) } }.value
}

private val pictures = LruCache<String, Bitmap>(120)

/** Reads those of the pictures that are on the phone, for showing them from the first frame on. */
suspend fun readPictures(urls: List<String>, cache: File) = urls.forEach { if (pictures.get(it) == null && pictureFile(it, cache).exists()) picture(it, cache) }

private fun pictureFile(url: String, cache: File) = File(cache, "avatar-${url.hashCode()}")

/** The picture at `url`, from the cache folder once it has been loaded; null if it cannot be. */
private suspend fun picture(url: String, cache: File): Bitmap? = withContext(Dispatchers.IO) {
    val file = pictureFile(url, cache)
    runCatching {
        if (!file.exists()) {
            val partial = File.createTempFile("avatar", null, cache)
            URL(url).openStream().use { from -> partial.outputStream().use(from::copyTo) }
            partial.renameTo(file)
        }
        BitmapFactory.decodeFile(file.path).also { it.setHasMipMap(true); pictures.put(url, it) } // smooth where it is shown small
    }.getOrNull()
}

/** The flag of one of Chess.com's country codes; nothing for the few that have none. */
@Composable
fun Flag(country: String, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val image = remember(country) { runCatching { assets.open("flags/${country.uppercase()}.webp").use(BitmapFactory::decodeStream).asImageBitmap() }.getOrNull() }
    if (image != null) Image(image, null, modifier.size(16.dp, 12.dp))
}

// The codes that are Chess.com's own.
private val OWN_COUNTRIES = mapOf("XA" to "Canary Islands", "XB" to "Basque Country", "XC" to "Catalonia", "XE" to "England", "XG" to "Galicia", "XK" to "Kosovo",
    "XO" to "Olympic", "XP" to "Paralympic", "XS" to "Scotland", "XT" to "Chinese Taipei", "XW" to "Wales", "XX" to "International")

fun countryName(code: String): String = OWN_COUNTRIES[code.uppercase()] ?: Locale.forLanguageTag("und-$code").getDisplayCountry(Locale.ENGLISH)
