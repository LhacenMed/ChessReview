package com.lhacenmed.chessreview.ui.analysis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lhacenmed.chessreview.R
import com.lhacenmed.chessreview.engine.EngineNetwork
import com.lhacenmed.chessreview.engine.NetworkState
import com.lhacenmed.chessreview.ui.design.Green
import com.lhacenmed.chessreview.ui.design.PrimaryButton
import com.lhacenmed.chessreview.ui.design.Type
import com.lhacenmed.chessreview.ui.design.palette
import com.lhacenmed.chessreview.ui.design.panel

val LocalNetwork = staticCompositionLocalOf<EngineNetwork> { error("No engine network") }

/** Whether the engine has all it needs to think. */
@Composable
fun engineReady(): Boolean {
    val state by LocalNetwork.current.state.collectAsStateWithLifecycle()
    return state == NetworkState.Ready
}

/** The way to the part of the engine that is not in the app; nothing once it is there. */
@Composable
fun EngineDownload(modifier: Modifier = Modifier) {
    val network = LocalNetwork.current
    val state by network.state.collectAsStateWithLifecycle()
    if (state == NetworkState.Ready) return
    Column(modifier.fillMaxWidth().panel().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_engine), null, Modifier.size(24.dp), tint = Green)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                val now = state
                Text(if (now is NetworkState.Loading) "Downloading the engine" else "Download the engine", style = Type.smallButton, color = palette.textPrimary)
                Text(when (now) {
                    is NetworkState.Loading -> if (now.total > 0) "${megabytes(now.done)} of ${megabytes(now.total)} MB" else "Connecting…"
                    is NetworkState.Failed -> now.reason
                    else -> "What Stockfish judges moves with: ${EngineNetwork.MEGABYTES} MB, only once. It then works without a connection."
                }, style = Type.caption, color = palette.textMuted)
            }
            if (state is NetworkState.Loading) TextButton(network::cancel) { Text("Cancel", color = palette.textSecondary) }
        }
        when (val now = state) {
            is NetworkState.Loading ->
                if (now.total > 0) LinearProgressIndicator({ now.done.toFloat() / now.total }, Modifier.fillMaxWidth(), color = Green, trackColor = palette.raised, drawStopIndicator = {})
                else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green, trackColor = palette.raised)
            is NetworkState.Failed -> PrimaryButton("Try again", Modifier.fillMaxWidth().height(48.dp), onClick = network::load)
            else -> PrimaryButton("Download", Modifier.fillMaxWidth().height(48.dp), onClick = network::load)
        }
    }
}

private fun megabytes(bytes: Long) = (bytes + 500_000) / 1_000_000
