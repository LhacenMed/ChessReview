package com.lhacenmed.chessreview.ui.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.ui.design.Corners
import com.lhacenmed.chessreview.ui.design.Input
import com.lhacenmed.chessreview.ui.design.Popup
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Asks for a game or a position as text. Which of the two it is shows in the text itself: the choice on top only makes
 *  room for it. load: says what is wrong with the text, or null. */
@Composable
fun PasteDialog(dismiss: () -> Unit, load: suspend (String) -> String?) {
    val scope = rememberCoroutineScope()
    val text = rememberTextFieldState()
    var game by rememberSaveable { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(text.text) { problem = null } // another text, another try
    fun submit() {
        if (text.text.isBlank() || busy) return
        busy = true
        scope.launch {
            problem = try {
                load(text.text.toString())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (wrong: Exception) {
                (wrong as? IllegalArgumentException)?.message ?: "This cannot be read"
            }
            busy = false
        }
    }
    Popup("Paste PGN or FEN", dismiss, "Load" to ::submit, enabled = text.text.isNotBlank() && !busy) {
        Row(Modifier.fillMaxWidth().height(48.dp).clip(Corners.large).background(palette.top).border(1.dp, palette.hairline, Corners.large).padding(4.dp).selectableGroup()) {
            for ((name, on) in listOf("FEN" to !game, "PGN" to game)) Box(Modifier.weight(1f).fillMaxHeight().clip(Corners.medium)
                .background(if (on) palette.selected else Color.Transparent).selectable(on, role = Role.Tab) { game = name == "PGN" }, Alignment.Center) {
                Text(name, style = Type.strong, color = if (on) palette.textPrimary else palette.textMuted)
            }
        }
        Input(text, Modifier.fillMaxWidth(), hint = if (game) "PGN or Chess.com game link" else "FEN", problem = problem,
            lines = if (game) TextFieldLineLimits.MultiLine(4, 8) else TextFieldLineLimits.MultiLine(1, 3))
    }
}
