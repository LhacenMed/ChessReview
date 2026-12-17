package com.lhacenmed.chessreview.ui.design

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lhacenmed.chessreview.R
import kotlinx.coroutines.launch

/** A list of things to do, over the screen. */
@Composable
fun Menu(close: () -> Unit, items: List<Pair<String, () -> Unit>>) {
    Dialog(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.bar)
            .border(1.dp, palette.hairline, RoundedCornerShape(12.dp)).verticalScroll(rememberScrollState())) {
            for ((label, action) in items) {
                Text(label, style = Type.strong, color = palette.textSecondary, modifier = Modifier.fillMaxWidth()
                    .clickable { close(); action() }.padding(horizontal = 20.dp, vertical = 16.dp))
            }
        }
    }
}

/** An edge for what is white, where the theme is nearly that as well. */
@Composable
fun Modifier.edged(shape: Shape) = if (palette.light) border(1.dp, palette.hairline, shape) else this

/** Something small that says what it is when it is tapped. It keeps clear of what is beside it. */
@Composable
fun Hint(said: String, content: @Composable () -> Unit) = Tip(said) { show ->
    Box(Modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(5.dp)).clickable(onClickLabel = said, onClick = show).padding(horizontal = 3.dp, vertical = 1.dp)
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
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.raised), content = content)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(palette.hairline))

/** The app's text input, Material's. submit: what the keyboard's action does; without it there can be several lines. */
@Composable
fun Input(text: TextFieldState, modifier: Modifier = Modifier, label: String? = null, hint: String? = null, problem: String? = null,
          action: ImeAction = ImeAction.Default, icon: Int? = null, submit: (() -> Unit)? = null) =
    OutlinedTextField(text, modifier, textStyle = Type.body, label = label?.let { { Text(it) } }, placeholder = hint?.let { { Text(it) } },
        leadingIcon = icon?.let { { Icon(painterResource(it), null, Modifier.size(20.dp)) } },
        trailingIcon = if (submit != null && text.text.isNotEmpty()) ({ IconAction(R.drawable.ic_close, "Clear") { text.clearText() } }) else null,
        supportingText = problem?.let { { Text(it) } }, isError = problem != null,
        keyboardOptions = if (submit != null) KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = action) else KeyboardOptions.Default,
        onKeyboardAction = submit?.let { done -> KeyboardActionHandler { done() } },
        lineLimits = if (submit != null) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(4, 8),
        shape = RoundedCornerShape(16.dp))

/** The background of what lies over a list: its rows shine through, blurred, once some are under it.
 *  offset: how far down the list it lies. */
@Composable
fun Modifier.blurring(rows: GraphicsLayer, offset: () -> Float = { 0f }, under: () -> Boolean): Modifier {
    val color = if (palette.picture == null) palette.top else palette.bar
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

/** A slightly raised area with a lit upper edge. */
@Composable
fun Modifier.panel(): Modifier {
    val color = palette.textPrimary
    return clip(RoundedCornerShape(5.dp)).background(Brush.verticalGradient(listOf(color.copy(alpha = 0.12f), color.copy(alpha = 0.085f)))).drawBehind { drawRect(color.copy(alpha = 0.1f), size = Size(size.width, 1.dp.toPx())) }
}
