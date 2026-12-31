package com.lhacenmed.chessreview.ui.design

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.look.background
import com.lhacenmed.chessreview.review.ArrowKind
import com.lhacenmed.chessreview.review.MoveClass

// The design system: every colour and text style the screens use comes from here.

/** The colours of a theme by day or by night. bar: behind the top bar and sheets; background fades from top to bottom. */
class Palette(
    val light: Boolean,
    val bar: Color, val top: Color, val bottom: Color, val raised: Color, val selected: Color, val hairline: Color,
    val textPrimary: Color, val textSecondary: Color, val textMuted: Color, val icon: Color,
    val picture: ImageBitmap? = null, val wash: Color = Color.Transparent, // over the two colours, with a colour over it that keeps what is on top readable
)

/** The colours that go with a picture: shades of what it is on average. By night it is dimmed,
 *  and a bright one more, for white text; by day it is made pale. */
private fun over(picture: ImageBitmap, dark: Boolean): Palette {
    val pixels = IntArray(256).also { Bitmap.createScaledBitmap(picture.asAndroidBitmap(), 16, 16, true).getPixels(it, 0, 16, 0, 0, 16, 16) }
    fun mean(shift: Int) = pixels.map { it shr shift and 255 }.average().toFloat() / 255
    val mean = Color(mean(16), mean(8), mean(0))
    val wash = washOver(maxOf(mean.red, mean.green, mean.blue), minOf(mean.red, mean.green, mean.blue), dark)
    val shown = lerp(mean, if (dark) Color.Black else Color.White, wash)
    fun shade(by: Float) = lerp(shown, if (dark) Color.White else Color.Black, by)
    return if (dark) Palette(false, lerp(shown, Color.Black, 0.25f), shown, shown, shade(0.1f), shade(0.18f), Color(0x24FFFFFF),
        Color.White, Color(0xFFD6D4D1), Color(0xFFBAB7B3), Color(0xFFBAB7B3), picture = picture, wash = Color.Black.copy(alpha = wash))
    else Palette(true, lerp(shown, Color.White, 0.5f), shown, shown, lerp(shown, Color.White, 0.6f), shade(0.12f), Color(0x1F000000),
        Color(0xFF262421), Color(0xFF45423F), Color(0xFF5A5652), Color(0xFF5A5652), picture = picture, wash = Color.White.copy(alpha = wash))
}

/** How much black, or by day white, to put over a picture whose mean colour's strongest and weakest parts are these. */
internal fun washOver(strongest: Float, weakest: Float, dark: Boolean): Float =
    if (dark) maxOf(0.3f, 1 - 0.28f / strongest) else maxOf(0.3f, 1 - 0.18f / (1 - weakest))

/** Those of the plain background. */
private val DARK = Palette(false, Color(0xFF252422), Color(0xFF22211F), Color(0xFF312D2A), Color(0xFF3C3A38), Color(0xFF45423F),
    Color(0xFF3E3D3B), Color(0xFFFFFFFF), Color(0xFFC6C5C3), Color(0xFF969593), Color(0xFF969593))
private val LIGHT = Palette(true, Color(0xFFFFFFFF), Color(0xFFF7F6F5), Color(0xFFEDEBE9), Color(0xFFFFFFFF), Color(0xFFE0DDDA),
    Color(0x1F000000), Color(0xFF262421), Color(0xFF45423F), Color(0xFF64605C), Color(0xFF64605C))

/** The colours of a background by its id. */
internal fun paletteOf(context: Context, id: String, dark: Boolean, smaller: Int = 1): Palette =
    background(context, id, smaller)?.let { over(it, dark) } ?: if (dark) DARK else LIGHT

private val LocalPalette = staticCompositionLocalOf { DARK }
val palette: Palette @Composable get() = LocalPalette.current

/** Whether it is night in a setting's mode: "light", "dark", or as the system has it. */
@Composable
fun isDark(mode: String) = if (mode == "system") isSystemInDarkTheme() else mode == "dark"

val Green = Color(0xFF81B64C)
val Danger = Color(0xFFFA5A48)
val Beaten = Color(0xFF8B8987) // the side that did not win, beside the winner's green
val WhiteSide = Color(0xFFF1F1F1) // White's part of bars and graphs, and Black's
val BlackSide = Color(0xFF4C4847)
val Ink = Color(0xFF312D2A) // text on white

val Display = FontFamily(Font(R.font.montserrat_bold, FontWeight.Bold), Font(R.font.montserrat_extrabold, FontWeight.ExtraBold))

/** The chess pieces that stand in moves. */
val Figures = FontFamily(Font(R.font.figures, FontWeight.Bold))

/**
 * All the text there is in the app, in one of these as it is, and never in a size of its own; only what is drawn as part of
 * a picture grows with that. Display is for the titles of screens, dialogs and parts of a page, for buttons and for scores.
 * The rest is in the system's font: what a row, a player or a move is called is `strong`, with a `caption` under it.
 */
object Type {
    val headline = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp)
    val title = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    val button = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    val heading = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    val score = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
    val strong = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 20.sp)
    val caption = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val label = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp)
    val tiny = TextStyle(fontWeight = FontWeight.Bold, fontSize = 10.sp) // in marks beside a name

    /** For Material's own parts. */
    val material = Typography(headlineSmall = title, titleLarge = title, titleMedium = strong, titleSmall = strong, bodyLarge = body, bodyMedium = body, bodySmall = caption,
        labelLarge = strong, labelMedium = label, labelSmall = label)
}

/** How round things are: cards, dialogs, buttons and fields; what is inside those; and marks beside text. */
object Corners {
    val large = RoundedCornerShape(12.dp)
    val medium = RoundedCornerShape(8.dp)
    val small = RoundedCornerShape(5.dp)

    /** For Material's own parts. */
    val material = Shapes(extraSmall = medium, small = medium, medium = large, large = large, extraLarge = large)
}

/** A verdict's colour and mark. */
class ClassLook(val color: Color, val badge: Int)

val MoveClass.look get() = LOOKS.getValue(this)
private val LOOKS = mapOf(
    MoveClass.BRILLIANT to ClassLook(Color(0xFF26C2A3), R.drawable.badge_brilliant),
    MoveClass.GREAT to ClassLook(Color(0xFF749BBF), R.drawable.badge_great),
    MoveClass.TRICKY to ClassLook(Color(0xFF7967F5), R.drawable.badge_tricky),
    MoveClass.BEST to ClassLook(Color(0xFF81B64C), R.drawable.badge_best),
    MoveClass.EXCELLENT to ClassLook(Color(0xFF81B64C), R.drawable.badge_excellent),
    MoveClass.GOOD to ClassLook(Color(0xFF95B776), R.drawable.badge_good),
    MoveClass.BOOK to ClassLook(Color(0xFFD5A47D), R.drawable.badge_book),
    MoveClass.FORCED to ClassLook(Color(0xFF96AF8B), R.drawable.badge_forced),
    MoveClass.INACCURACY to ClassLook(Color(0xFFF7C631), R.drawable.badge_inaccuracy),
    MoveClass.MISTAKE to ClassLook(Color(0xFFFFA459), R.drawable.badge_mistake),
    MoveClass.MISS to ClassLook(Color(0xFFFF7769), R.drawable.badge_miss),
    MoveClass.BLUNDER to ClassLook(Color(0xFFFA412D), R.drawable.badge_blunder),
)

val ArrowKind.color get() = when (this) {
    ArrowKind.BEST -> Color(0xCC9CCC4F) // as Chess.com draws them, measured over both colours of square
    ArrowKind.IDEA -> Color(0xCCFFAA00)
    ArrowKind.REPLY -> Color(0xCC38B6F5)
    ArrowKind.THREAT -> Color(0xCCF8553F)
    ArrowKind.TEST -> Color.Red
    ArrowKind.NEXT -> Color(0xE65BC0EF)
}
val ReplySquare = Color(0xE6FFB428)
val ChanceSquare = Color(0xE6A6CD47) // where the user's answer to the opponent's mistake goes, as Chess.com marks it under the blue arrow
val TargetSquare = Color(0xCCF85540)
val DrawnSquare = Color(0xCCEB6150) // a square the user marked, as chess.com marks it

@Composable
fun ChessReviewTheme(background: String, dark: Boolean = true, expressive: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val chosen = remember(background, dark) { paletteOf(context, background, dark) }
    val base = if (chosen.light) lightColorScheme() else darkColorScheme()
    MaterialTheme(
        typography = Type.material,
        shapes = Corners.material,
        motionScheme = if (expressive) MotionScheme.expressive() else MotionScheme.standard(), // the springs every animation takes
        colorScheme = base.copy(
            primary = Green, onPrimary = Color.White, background = chosen.bottom, onBackground = chosen.textPrimary,
            surface = chosen.bar, onSurface = chosen.textPrimary, surfaceVariant = chosen.raised, onSurfaceVariant = chosen.textSecondary,
            surfaceContainer = chosen.bar, surfaceContainerHigh = chosen.raised, surfaceContainerHighest = chosen.raised,
            outline = chosen.textMuted, outlineVariant = chosen.hairline, error = Danger,
        ),
    ) {
        // Ripples take the content colour, which is black unless something sets it.
        CompositionLocalProvider(LocalPalette provides chosen, LocalContentColor provides chosen.textPrimary, content = content)
    }
}
