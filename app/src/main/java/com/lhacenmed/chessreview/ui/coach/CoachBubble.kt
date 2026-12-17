package com.lhacenmed.chessreview.ui.coach

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.review.MoveClass
import com.lhacenmed.chessreview.ui.board.Badge
import com.lhacenmed.chessreview.ui.board.EvalChip
import com.lhacenmed.chessreview.ui.design.Ink
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.edged
import com.lhacenmed.chessreview.ui.design.look

/** The coach's picture as the settings have it, null for none. Set at the root of the app. */
val LocalCoach = staticCompositionLocalOf<Painter?> { null }

private data class Said(val text: String?, val verdict: MoveClass?, val title: AnnotatedString?, val eval: Eval?)

const val MARK = "\u0001"

/** What the coach says, next to their picture. Null: nothing yet. It grows up from the bottom as far as there is room,
 *  then scrolls. Without a title, the verdict's mark goes where the text has a MARK. Something new takes the place of the last at once: one may be sliding through the moves. */
@Composable
fun CoachBubble(text: String?, modifier: Modifier = Modifier, verdict: MoveClass? = null, title: AnnotatedString? = null,
                eval: Eval? = null, margin: Dp = 8.dp, onClick: (() -> Unit)? = null) = BoxWithConstraints(modifier) {
    val roomy = maxWidth > 320.dp // a narrow column is for the words
    val coach = LocalCoach.current.takeIf { roomy }
    val appear = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    Row(Modifier.fillMaxWidth().padding(horizontal = margin), verticalAlignment = Alignment.Bottom) {
        if (coach != null) Image(coach, null, Modifier.size(76.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
        AnimatedContent(Said(text, verdict, title, eval), Modifier.weight(1f), contentAlignment = Alignment.BottomStart, label = "coach",
            contentKey = { if (it.text == null) null else it.title ?: it.text }, transitionSpec = {
                fadeIn(appear) togetherWith ExitTransition.KeepUntilTransitionsFinished using // over the last one, for the bubble to stay white
                    SizeTransform(clip = false) { _, _ -> snap() }
            }) { said ->
            if (said.text != null) Row(verticalAlignment = Alignment.Bottom) {
                if (coach != null) Canvas(Modifier.padding(bottom = 22.dp).size(10.dp, 20.dp)) { // the bubble's tail, pointing at the coach
                    drawPath(Path().apply {
                        moveTo(size.width + 1, 0f)
                        quadraticTo(size.width * 0.8f, size.height * 0.7f, 0f, size.height * 0.75f)
                        quadraticTo(size.width * 0.6f, size.height, size.width + 1, size.height)
                        close()
                    }, Color.White)
                }
                CompositionLocalProvider(LocalContentColor provides Ink) { // it is white in every theme
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.White).edged(RoundedCornerShape(10.dp))
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).heightIn(min = 54.dp, max = 320.dp) // at least, for the tail to be clear of the corner
                        .verticalScroll(key(said.title, said.text) { rememberScrollState() }).padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.Center) {
                        if (said.title != null) {
                            Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (said.verdict != null) Badge(said.verdict, 25.dp, Modifier.padding(end = 8.dp))
                                Text(said.title, style = Type.strong, color = Ink, modifier = Modifier.weight(1f))
                                if (said.eval != null) EvalChip(said.eval, Modifier.padding(start = 8.dp))
                            }
                        }
                        Text(buildAnnotatedString {
                            append(said.text.substringBefore(MARK))
                            if (MARK in said.text) { appendInlineContent(MARK, said.verdict!!.title); append(said.text.substringAfter(MARK)) }
                        }, style = Type.body, color = Ink, inlineContent = if (MARK !in said.text) emptyMap() else mapOf(MARK to
                            InlineTextContent(Placeholder(17.sp, 17.sp, PlaceholderVerticalAlign.TextCenter)) { Image(painterResource(said.verdict!!.look.badge), null, Modifier.fillMaxSize()) }))
                    }
                }
            }
        }
    }
}
