package com.lhacenmed.chessreview.ui.home

import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lhacenmed.chessreview.ui.design.Input
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import kotlinx.coroutines.launch

/** Asks for a text to import; `import` says what is wrong with it, or null. */
@Composable
fun ImportDialog(title: String, dismiss: () -> Unit, import: suspend (String) -> String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val text = rememberTextFieldState()
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(text.text) { problem = null } // another text, another try
    Dialog(onDismissRequest = dismiss) {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(palette.bar).padding(20.dp)) {
            Text(title, style = Type.title, color = palette.textPrimary)
            Input(text, Modifier.fillMaxWidth().padding(top = 12.dp), hint = "1. e4 e5 2. Nf3 …", problem = problem)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TextButton({
                    context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(context)?.let { text.setTextAndPlaceCursorAtEnd(it.toString()) }
                }) { Text("Paste") }
                Spacer(Modifier.weight(1f))
                TextButton(dismiss) { Text("Cancel") }
                TextButton({ busy = true; scope.launch { problem = import(text.text.toString()); busy = false } }, enabled = text.text.isNotBlank() && !busy) { Text("Import") }
            }
        }
    }
}

/** What `import` finds wrong, null if nothing. */
suspend fun importProblem(import: suspend () -> Unit): String? = try {
    import()
    null
} catch (wrong: IllegalArgumentException) {
    wrong.message ?: "This cannot be read"
}
