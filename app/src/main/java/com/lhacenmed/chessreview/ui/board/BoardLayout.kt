package com.lhacenmed.chessreview.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.lhacenmed.chessreview.ui.design.Screen
import com.lhacenmed.chessreview.ui.design.palette

/** How a screen shares out the room its board leaves. */
enum class BoardSpace {
    COACH, // most of it over the board, for what the coach says; below sits in the middle of the rest
    PLAYERS, // the board in the middle, with note and below in the middle of the rest
}

/**
 * A screen around a board, for any window: one above the other, or the board beside the rest where the window is wider
 * than tall. Where everything is depends on the window and on top, below and bottom, which must keep their heights; never on
 * note, which gets the room there is, so nothing moves when what it says changes. note: ends right above the board.
 * gauge: a narrow strip along the board's left edge, as tall as the board.
 */
@Composable
fun BoardLayout(space: BoardSpace, top: @Composable () -> Unit, board: @Composable () -> Unit, below: @Composable () -> Unit,
                bottom: @Composable () -> Unit, gauge: (@Composable () -> Unit)? = null, note: @Composable () -> Unit = {}) = Screen(flat = space == BoardSpace.PLAYERS) {
    val bar = palette.bar
    val behind = if (space != BoardSpace.PLAYERS || palette.picture != null) Modifier
        else Modifier.drawBehind { drawRect(bar, Offset(0f, -size.height), Size(size.width, size.height * 2)) } // the status bar's part too
    Layout(listOf({ Column(behind) { top() } }, { Box(contentAlignment = Alignment.BottomCenter) { note() } }, { Box(propagateMinConstraints = true) { board() } },
        { Box(propagateMinConstraints = true) { below() } }, { Column { bottom() } },
        { Box(propagateMinConstraints = true) { gauge?.invoke() } }), Modifier.fillMaxSize()) { measurables, window ->
        val (tops, notes, boards, belows, bottoms) = measurables
        val (width, height) = window.maxWidth to window.maxHeight
        val wide = width > height
        // Beside the board the rest keeps a readable width.
        val strip = if (gauge == null) 0 else 16.dp.roundToPx()
        val beside = minOf(height + strip, width - 260.dp.roundToPx())
        val column = Constraints.fixedWidth(if (wide) width - beside else width)
        val over = tops[0].measure(column)
        val under = bottoms[0].measure(column)
        val low = belows[0].measure(column)
        val players = space == BoardSpace.PLAYERS && !wide // then the rest is for both of them
        val free = maxOf(0, height - over.height - under.height - if (players) 0 else low.height)
        val least = if (players) minOf(2 * low.height, free / 2)
            else minOf((if (space == BoardSpace.COACH) 112.dp else 56.dp).roundToPx(), free * 3 / 10)
        val side = if (wide) beside - strip else minOf(width - strip, free - least)
        val spare = if (wide) free else free - side
        val gap = if (players) 0 else 8.dp.roundToPx()
        val noteRoom = when {
            wide -> spare
            space == BoardSpace.COACH -> maxOf(least, spare * 2 / 3)
            else -> maxOf(least, spare / 2)
        }
        val said = notes[0].measure(Constraints(column.minWidth, column.maxWidth, 0, maxOf(0, noteRoom - 2 * gap)))
        val squares = boards[0].measure(Constraints.fixed(side, side))
        val gauged = measurables[5][0].measure(Constraints.fixed(strip, side))
        layout(width, height) {
            val x = if (wide) beside else 0
            over.place(x, 0)
            under.place(x, height - under.height)
            val left = if (wide) 0 else (width - side - strip) / 2
            val boardTop = if (wide) (height - side) / 2 else over.height + noteRoom
            gauged.place(left, boardTop)
            squares.place(left + strip, boardTop)
            said.place(x, over.height + if (players) (noteRoom - said.height) / 2 else noteRoom - gap - said.height)
            val belowAt = over.height + noteRoom + if (wide) 0 else side
            low.place(x, belowAt + if (players) (spare - noteRoom - low.height) / 2 else if (space == BoardSpace.COACH && !wide) (spare - noteRoom) / 2 else 0)
        }
    }
}
