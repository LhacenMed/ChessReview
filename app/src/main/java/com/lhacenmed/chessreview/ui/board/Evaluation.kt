package com.lhacenmed.chessreview.ui.board

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lhacenmed.chessreview.review.Eval
import com.lhacenmed.chessreview.ui.design.BlackSide
import com.lhacenmed.chessreview.ui.design.Ink
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.WhiteSide
import com.lhacenmed.chessreview.ui.design.edged

/** White's part of the evaluation bar: half, and a ninth of it more for each pawn ahead, as on Chess.com. */
fun whiteShare(eval: Eval): Float = when {
    eval.mate != null -> if (eval.whiteAhead) 1f else 0f
    else -> (0.5f + 0.1125f * eval.cp / 100f).coerceIn(0.05f, 0.95f)
}

/** The evaluation across the screen, the bottom player's colour on the left, the score on the side ahead. */
@Composable
fun EvalBar(eval: Eval?, flipped: Boolean, modifier: Modifier = Modifier) {
    val white by animateFloatAsState(eval?.let(::whiteShare) ?: 0.5f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "evaluation")
    Box(modifier.fillMaxWidth().height(22.dp).edged(RectangleShape).semantics { contentDescription = eval?.let { "Evaluation ${it.text}" } ?: "No evaluation yet" }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(BlackSide)
            val width = size.width * white.coerceIn(0f, 1f)
            drawRect(WhiteSide, Offset(if (flipped) size.width - width else 0f, 0f), Size(width, size.height))
        }
        if (eval != null) {
            val left = eval.whiteAhead != flipped
            Text(eval.text, style = Type.label.copy(fontWeight = FontWeight.Bold), color = if (eval.whiteAhead) Ink else Color.White,
                modifier = Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 6.dp))
        }
    }
}

/** The same down the side of the board, the bottom player's colour at the bottom; without the score, which is told elsewhere. */
@Composable
fun EvalColumn(eval: Eval?, flipped: Boolean) {
    val white by animateFloatAsState(eval?.let(::whiteShare) ?: 0.5f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "evaluation")
    Canvas(Modifier.fillMaxSize().edged(RectangleShape).semantics { contentDescription = eval?.let { "Evaluation ${it.text}" } ?: "No evaluation yet" }) {
        drawRect(BlackSide)
        val height = size.height * white.coerceIn(0f, 1f)
        drawRect(WhiteSide, Offset(0f, if (flipped) 0f else size.height - height), Size(size.width, height))
    }
}

/** A score on the colour of the side ahead. */
@Composable
fun EvalChip(eval: Eval, modifier: Modifier = Modifier) {
    Text(eval.text, style = Type.strong.copy(fontSize = 14.sp), color = if (eval.whiteAhead) Ink else Color.White, maxLines = 1,
        textAlign = TextAlign.Center, modifier = modifier.clip(RoundedCornerShape(5.dp)).background(if (eval.whiteAhead) WhiteSide else BlackSide)
            .padding(horizontal = 9.dp, vertical = 3.dp))
}
