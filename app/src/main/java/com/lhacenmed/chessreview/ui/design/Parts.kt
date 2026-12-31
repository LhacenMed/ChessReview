package com.lhacenmed.chessreview.ui.design

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lhacenmed.chessreview.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

/** What every dialog stands on. */
@Composable
private fun Over(close: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Dialog(close ?: {}, DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.padding(12.dp).widthIn(max = 480.dp).fillMaxWidth().clip(Corners.large).background(palette.bar).border(1.dp, palette.hairline, Corners.large), content = content)
}

/** A dialog. close: null while it cannot be left. action: what it is for; cancel: the way out beside it. */
@Composable
fun Popup(title: String, close: (() -> Unit)?, action: Pair<String, () -> Unit>? = null, cancel: Pair<String, () -> Unit>? = if (action != null && close != null) "Cancel" to close else null,
          enabled: Boolean = true, danger: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Over(close) {
    Row(Modifier.fillMaxWidth().background(palette.top).heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Type.title, color = palette.textPrimary, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        if (close != null) IconAction(R.drawable.ic_close, "Close", onClick = close)
    }
    Divider()
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
    if (action != null || cancel != null) Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        if (cancel != null) SecondaryButton(cancel.first, Modifier.weight(1f).height(48.dp), onClick = cancel.second)
        if (action != null) PrimaryButton(action.first, Modifier.weight(1f).height(48.dp), enabled, danger, action.second)
    }
}

/** A list of things to do, over the screen. */
@Composable
fun Menu(close: () -> Unit, items: List<Pair<String, () -> Unit>>) = Over(close) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        for ((label, action) in items) Text(label, style = Type.strong, color = palette.textPrimary, modifier = Modifier.fillMaxWidth()
            .clickable { close(); action() }.padding(16.dp))
    }
}

/** An edge for what is white, where the theme is nearly that as well. */
@Composable
fun Modifier.edged(shape: Shape) = if (palette.light) border(1.dp, palette.hairline, shape) else this

/** Something small that says what it is when it is tapped. It keeps clear of what is beside it. */
@Composable
fun Hint(said: String, content: @Composable () -> Unit) = Tip(said) { show ->
    Box(Modifier.padding(horizontal = 3.dp).clip(Corners.small).clickable(onClickLabel = said, onClick = show).padding(horizontal = 3.dp, vertical = 1.dp)
        .heightIn(min = 16.dp), Alignment.Center) { content() }
}

/** `content` with words over it once it calls `show`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Tip(said: String, content: @Composable (show: () -> Unit) -> Unit) {
    val tip = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        { PlainTooltip(containerColor = palette.bar, contentColor = palette.textPrimary) { Text(said, style = Type.caption) } }, tip) { content { scope.launch { tip.show() } } }
}

/** A group of settings or facts with a title. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(title, style = Type.label, color = palette.textMuted, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().panel(), content = content)
    }
}

/** Taps on the tab that is open already, for the page it shows to go back to its top, as Android's tab bars do. */
val LocalTabTapped = staticCompositionLocalOf<Flow<Unit>> { emptyFlow() }

/** A page's scroll, back to its top at a tap on its tab. */
@Composable
fun rememberTabScrollState(): ScrollState {
    val scroll = rememberScrollState()
    val taps = LocalTabTapped.current
    LaunchedEffect(scroll, taps) { taps.collect { scroll.animateScrollTo(0) } }
    return scroll
}

/** A page's list, back to its top at a tap on its tab. */
@Composable
fun rememberTabListState(): LazyListState {
    val list = rememberLazyListState()
    val taps = LocalTabTapped.current
    LaunchedEffect(list, taps) { taps.collect { list.animateScrollToItem(0) } }
    return list
}

/** A page that scrolls under its title. foot: what stays under it, at the bottom of the screen. */
@Composable
fun Page(title: String, back: (() -> Unit)? = null, foot: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Screen(underTop = true) {
    val scroll = rememberTabScrollState()
    Barred({ scroll.value > 0 }, Modifier.weight(1f), bar = { TopBar(title, back) }) { room ->
        Column(Modifier.align(Alignment.TopCenter).fillMaxHeight().verticalScroll(scroll).padding(room).widthIn(max = 600.dp).fillMaxWidth()
            .padding(horizontal = 12.dp).padding(bottom = 24.dp), content = content)
    }
    foot()
}

/** A row of a section that leads somewhere. first: there is none above it. */
@Composable
fun Entry(icon: Int, title: String, about: String, first: Boolean = false, tint: Color = Green, onClick: () -> Unit) {
    if (!first) Divider(Modifier.padding(start = 54.dp))
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = tint)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = Type.strong, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(about, style = Type.caption, color = palette.textMuted)
        }
        Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = palette.textMuted)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

/** The app's text input, Material's. submit: what the keyboard's action does; without it there can be several lines. */
@Composable
fun Input(text: TextFieldState, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, problem: String? = null,
          action: ImeAction = ImeAction.Default, icon: Int? = null, lines: TextFieldLineLimits = TextFieldLineLimits.MultiLine(4, 8), submit: (() -> Unit)? = null) =
    OutlinedTextField(text, modifier, textStyle = Type.body, label = label?.let { { Text(it) } }, placeholder = hint?.let { { Text(it) } },
        leadingIcon = icon?.let { { Icon(painterResource(it), null, Modifier.size(20.dp)) } },
        trailingIcon = if (submit != null && text.text.isNotEmpty()) ({ IconAction(R.drawable.ic_close, "Clear") { text.clearText() } }) else null,
        supportingText = problem?.let { { Text(it) } }, isError = problem != null,
        keyboardOptions = if (submit != null) KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = action) else KeyboardOptions.Default,
        onKeyboardAction = submit?.let { done -> KeyboardActionHandler { done() } },
        lineLimits = if (submit != null) TextFieldLineLimits.SingleLine else lines,
        shape = Corners.large)

/** Of what lies over a list. */
@Composable
fun barColor() = if (palette.picture == null) palette.top else palette.bar

/** The background of what lies over a list: its rows shine through, blurred, once some are under it.
 *  offset: how far down the list it lies. */
@Composable
fun Modifier.blurring(rows: GraphicsLayer, offset: () -> Float = { 0f }, under: () -> Boolean): Modifier {
    val color = barColor()
    val blurred = rememberGraphicsLayer()
    return clipToBounds().drawBehind {
        drawRect(color)
        if (Build.VERSION.SDK_INT < 31 || !under()) return@drawBehind
        blurred.renderEffect = BlurEffect(20.dp.toPx(), 20.dp.toPx())
        blurred.alpha = 0.4f
        blurred.record { translate(top = -offset()) { drawLayer(rows) } }
        drawLayer(blurred)
    }
}

/** The card everything on a page is on. */
@Composable
fun Modifier.panel(): Modifier = clip(Corners.large).background(palette.raised)
