package com.lhacenmed.chessreview.ui.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.games.Game
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** disc: behind it, where it lies over a picture. */
@Composable
fun IconAction(icon: Int, label: String, modifier: Modifier = Modifier, disc: Color = Color.Transparent, onClick: () -> Unit) {
    IconButton(onClick, modifier, colors = IconButtonDefaults.iconButtonColors(containerColor = disc)) {
        Swapped(icon to label) { (icon, label) -> Icon(painterResource(icon), label, Modifier.size(24.dp), tint = palette.icon) }
    }
}

/** Something small in a place of its own: another gives way to it, fading and growing in. */
@Composable
fun <T> Swapped(what: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(what, modifier, label = "swap", contentAlignment = Alignment.Center, transitionSpec = {
        (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), 0.7f)) togetherWith
            (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), 0.7f)) using SizeTransform(clip = false)
    }) { content(it) }
}

/** An arrow through the moves: held down, it goes on. */
@Composable
fun StepAction(icon: Int, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).repeating(onClick = onClick), Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(24.dp), tint = palette.icon)
    }
}

/** Clickable; held down it clicks again and again, and is at full speed within a few. */
@Composable
fun Modifier.repeating(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val action by rememberUpdatedState(onClick)
    val touches = remember { MutableInteractionSource() }
    val held = remember { booleanArrayOf(false) } // then letting go is not a click of its own
    val longPress = LocalViewConfiguration.current.longPressTimeoutMillis
    LaunchedEffect(touches) {
        touches.interactions.collectLatest {
            if (it !is PressInteraction.Press) return@collectLatest
            held[0] = false
            delay(longPress * 5 / 8) // sooner than a long press, and still longer for those who set that longer
            held[0] = true
            var pause = 130L
            while (true) {
                action()
                delay(pause)
                pause = maxOf(55L, pause * 3 / 4)
            }
        }
    }
    return clickable(touches, LocalIndication.current, enabled, role = Role.Button) { if (!held[0]) action(); held[0] = false }
}

val GREEN = listOf(Color(0xFF85BA4F), Color(0xFF5F9A48)) to Color(0xFF457A34)

private val RED = listOf(Color(0xFFE5554A), Color(0xFFC83F35)) to Color(0xFF8F2C25)

/** The button of the one thing to do next: raised, and pressed in when touched. danger: it cannot be taken back. */
@Composable
fun PrimaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) =
    RaisedButton(if (danger) RED else GREEN, modifier, enabled, onClick) { Text(label, style = Type.button, color = Color.White, maxLines = 1) }

/** The same for anything else: only the colour differs. */
@Composable
fun SecondaryButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = if (palette.light) listOf(Color(0xFFFFFFFF), Color(0xFFF3F1EF)) to Color(0xFFCFCBC7)
        else listOf(Color(0xFF4A4845), Color(0xFF403D3B)) to Color(0xFF282523)
    RaisedButton(colors, modifier, enabled, onClick) { Text(label, style = Type.button, color = palette.textPrimary, maxLines = 1) }
}

@Composable
fun RaisedButton(colors: Pair<List<Color>, Color>, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit, edge: Dp = 3.dp, corners: Dp = 12.dp, content: @Composable RowScope.() -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val shape = RoundedCornerShape(corners)
    // Pressed, it goes down onto its edge: that is gone, with nothing left where the top was.
    Box(modifier.height(56.dp).alpha(if (enabled) 1f else 0.45f).clickable(touches, null, enabled, role = Role.Button, onClick = onClick)
        .padding(top = if (pressed) edge else 0.dp).clip(shape).background(colors.second)) {
        Row(Modifier.fillMaxSize().padding(bottom = if (pressed) 0.dp else edge).clip(shape)
            .background(Brush.verticalGradient(colors.first)).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

private val REVIEW = listOf(0xFF8ABE52, 0xFF7AB14B, 0xFF77AD4B, 0xFF73A94A, 0xFF6FA649, 0xFF6AA349, 0xFF66A049, 0xFF619C48, 0xFF589045).map { Color(it) } to Color(0xFF447639)

/** The square button with the star that leads to a game's review. */
@Composable
fun ReviewButton(size: Dp, star: Dp, corners: Dp, onClick: () -> Unit) = RaisedButton(REVIEW, Modifier.size(size), onClick = onClick, edge = 1.dp, corners = corners) {
    Box(Modifier.offset(y = 0.5.dp)) {
        Icon(painterResource(R.drawable.ic_star), null, Modifier.requiredSize(star).offset(y = 0.7.dp), tint = Color.Black.copy(alpha = 0.2f))
        Icon(painterResource(R.drawable.ic_star), "Game Review", Modifier.requiredSize(star), tint = Color.White)
    }
}

/** One of the app's tabs. Pressed, its icon gives way, and springs back. */
@Composable
fun TabItem(icon: Int, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.8f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
    val tint = if (selected) palette.textPrimary else palette.icon
    Column(modifier.heightIn(min = 56.dp).selectable(selected, touches, null, role = Role.Tab, onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale }, tint = tint)
        Text(label, style = Type.label, color = tint, maxLines = 1)
    }
}

/** The controls at the bottom of a screen, with the same room between all of them. */
@Composable
fun ControlBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically, content)

/** A labelled icon of a screen's controls. low: as low as it can be and still be hit. */
@Composable
fun BarItem(icon: Int, label: String, modifier: Modifier = Modifier, enabled: Boolean = true,
            repeats: Boolean = false, low: Boolean = false, onClick: () -> Unit) {
    val tint = palette.icon
    Column(modifier.widthIn(min = if (low) 48.dp else 56.dp).heightIn(min = if (low) 48.dp else 56.dp).clip(Corners.large)
        .then(if (repeats) Modifier.repeating(enabled, onClick) else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick))
        .alpha(if (enabled) 1f else 0.4f).padding(horizontal = if (low) 2.dp else 4.dp, vertical = if (low) 2.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 1.dp else 3.dp, Alignment.CenterVertically)) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = tint)
        Text(label, style = Type.label, color = tint, maxLines = 1)
    }
}

/** A small choice that is on or off. role: RadioButton for one out of several. end: an icon after its name. */
@Composable
fun Chip(label: String, selected: Boolean, icon: Int? = null, role: Role = Role.Checkbox, modifier: Modifier = Modifier, end: Int? = null, onClick: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val text by animateColorAsState(if (selected) Color.White else palette.textSecondary, motion.fastEffectsSpec(), label = "chip")
    val ground by animateColorAsState(if (selected) Green else palette.selected, motion.fastEffectsSpec(), label = "chip")
    Row(modifier.height(36.dp).clip(Corners.medium).background(ground)
        .selectable(selected, role = role, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(15.dp), tint = text)
        Text(label, style = Type.label, color = text, maxLines = 1)
        if (end != null) Icon(painterResource(end), null, Modifier.size(13.dp), tint = text)
    }
}
