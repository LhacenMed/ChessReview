package com.lhacenmed.chessreview.ui.analysis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.ui.design.Entry
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.Page
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.Section
import com.lhacenmed.chessreview.ui.design.TopBar
import com.lhacenmed.chessreview.ui.design.palette

/** The ways to start an analysis. last: what is said of the board there is to go on with, null if there is none. load: puts a pasted text on the board; says what is wrong with it, or null.
 *  previous: the list of earlier ones, closed by what it is given. */
@Composable
fun AnalysisHome(last: String?, resume: () -> Unit, load: suspend (String) -> String?, setUp: () -> Unit, new: () -> Unit, history: () -> Unit, previous: @Composable (() -> Unit) -> Unit) {
    var pasting by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Screen {
        TopBar("Analysis")
        Page {
            if (last != null) Section("On the board") {
                Entry(R.drawable.ic_analysis, "Continue Analysis", last, first = true, Green, resume)
            }
            Section("New") {
                Entry(R.drawable.ic_clipboard, "Paste PGN or FEN", "Import any game or position", first = true, Color.Unspecified) { pasting = true }
                Entry(R.drawable.ic_board_pencil, "Set Up Position", "Start analysis from any position", tint = Color.Unspecified, onClick = setUp)
                Entry(R.drawable.ic_magnifier, "New Analysis", "Start with a new board", tint = Color.Unspecified, onClick = new)
            }
            Section("Earlier") {
                Entry(R.drawable.ic_folder, "Game History", "Select a completed game to analyse", first = true, Color.Unspecified, history)
                Entry(R.drawable.ic_history, "Load Previous", "Your saved analyses", tint = palette.icon) { choosing = true }
            }
        }
    }
    if (pasting) PasteDialog({ pasting = false }) { text -> load(text).also { if (it == null) pasting = false } }
    if (choosing) previous { choosing = false }
}
