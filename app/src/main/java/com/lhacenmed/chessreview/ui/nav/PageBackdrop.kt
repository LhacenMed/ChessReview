package com.lhacenmed.chessreview.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer

/** What a page's background looks like, for the window around it while it is pulled aside. */
internal class PageBackdrop {
    var artwork by mutableStateOf<GraphicsLayer?>(null)
}

internal val LocalPageBackdrop = staticCompositionLocalOf<PageBackdrop?> { null }

/** Shares just the background this is on, before any controls or text are drawn. */
@Composable
fun Modifier.pageArtwork(): Modifier {
    val page = LocalPageBackdrop.current ?: return this
    val layer = rememberGraphicsLayer()
    DisposableEffect(page, layer) {
        page.artwork = layer
        onDispose { if (page.artwork === layer) page.artwork = null }
    }
    return drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}
