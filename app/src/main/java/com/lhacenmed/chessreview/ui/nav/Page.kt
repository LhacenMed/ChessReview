package com.lhacenmed.chessreview.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.layout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * One open screen, placed and drawn as [stage] says. Off the top it stays composed and unplaced - it costs nothing to draw and
 * takes no touch - with a lifecycle of its own that stops, as an activity's did: what it follows is let go of, and its back
 * handlers hear nothing. It starts again as a back gesture shows it, and resumes on top.
 */
@Composable
internal fun Page(stage: Stage, frame: PagePaint?, isTop: Boolean, isBelow: Boolean, content: @Composable () -> Unit) {
    val state = when {
        isTop -> Lifecycle.State.RESUMED
        isBelow && stage.back.isHeld -> Lifecycle.State.STARTED
        else -> Lifecycle.State.CREATED
    }
    PageBox(
        corner = { stage.back.corner },
        paint = frame,
        shade = if (isTop) stage.move?.kind == MoveKind.COMMIT else isBelow && stage.back.isActive,
    ) {
        CompositionLocalProvider(LocalLifecycleOwner provides rememberPageLifecycle(state), content = content)
    }
}

private fun GraphicsLayerScope.draw(paint: Paint, corner: Float) {
    scaleX = paint.scale
    scaleY = paint.scale
    translationX = paint.x
    translationY = paint.y
    alpha = paint.alpha
    // The layer is scaled after it is clipped, so the corner is made larger to come out at the window's own.
    if (paint.shaped) shape = RoundedCornerShape(corner / paint.scale)
    clip = paint.shaped
}

/** [content], drawn each frame as [paint] says - not at all for null - with the window's [corner] where it is shaped. */
@Composable
private fun PageBox(corner: () -> Float, paint: PagePaint?, shade: Boolean, content: @Composable () -> Unit) {
    val background = remember { PageBackdrop() }
    Box(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                if (!shade || paint == null) return@drawWithCache onDrawWithContent { drawContent() }
                val outline = Path()
                onDrawWithContent {
                    drawContent()
                    val page = paint(size.width, size.height)
                    if (page.scrim <= 0f) return@onDrawWithContent
                    // The page's own background goes on in the window it leaves free, so that they are one.
                    background.artwork?.let { artwork ->
                        val x = center.x * (1 - page.scale) + page.x
                        val y = center.y * (1 - page.scale) + page.y
                        outline.reset()
                        outline.addRoundRect(RoundRect(x, y, x + size.width * page.scale, y + size.height * page.scale, CornerRadius(corner())))
                        clipPath(outline, ClipOp.Difference) { drawLayer(artwork) }
                    }
                    drawRect(Color.Black.copy(alpha = page.scrim))
                }
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    // Not placed is not drawn: the screen below waits composed, unseen.
                    if (paint != null) placeable.placeWithLayer(0, 0) { draw(paint(size.width, size.height), corner()) }
                }
            },
    ) { CompositionLocalProvider(LocalPageBackdrop provides background, content = content) }
}
