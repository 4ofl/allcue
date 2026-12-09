package com.music.bitchord.ui.player.morph

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Stable
internal class PlayerSheet(private val scope: CoroutineScope) {
    var fraction by mutableFloatStateOf(0f)
        private set
    var mounted by mutableStateOf(false)
        private set
    var heightPx by mutableFloatStateOf(1f)
    private var settling: Job? = null
    private var flightPill: Rect? = null
    var miniCoordinates: LayoutCoordinates? = null
    var miniChrome: GraphicsLayer? = null
    var miniForeground: GraphicsLayer? = null
    var foregroundCoordinates: LayoutCoordinates? = null
    var controlsCoordinates: LayoutCoordinates? = null
    var foregroundOffset = Offset.Zero
    var controlsStart = 0f

    val visible get() = fraction > 0f

    private fun livePillBounds(): Rect? = miniCoordinates
        ?.takeIf { it.isAttached }
        ?.boundsInRoot()
        ?.takeUnless { it.isEmpty }

    fun pillBounds(): Rect? {
        val origin = flightPill ?: return livePillBounds()
        // Align to the actual dock at the very end if its layout changed in flight.
        if (fraction >= 0.025f) return origin
        val landing = livePillBounds() ?: return origin
        return lerp(landing, origin, smoothFade(fraction / 0.025f))
    }

    fun moveBy(delta: Float) {
        settling?.cancel()
        val next = (fraction - delta / heightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        if (next > 0f) {
            if (!visible && flightPill == null) flightPill = livePillBounds()
            mounted = true
        }
        fraction = next
    }

    fun finishDrag(velocity: Float) {
        setOpen(
            open = shouldOpenPlayerSheet(fraction, velocity, heightPx),
            initialVelocity = (-velocity / heightPx.coerceAtLeast(1f)).coerceIn(-4f, 4f),
        )
    }

    fun previewBack(progress: Float) {
        settling?.cancel()
        fraction = 1f - 0.28f * progress.coerceIn(0f, 1f)
    }

    fun setOpen(open: Boolean, immediate: Boolean = false, initialVelocity: Float = 0f) {
        settling?.cancel()
        val target = if (open) 1f else 0f
        if (immediate || fraction == target) {
            fraction = target
            mounted = open
            if (!open) flightPill = null
            return
        }
        val warmUp = open && !visible
        if (open) mounted = true
        settling = scope.launch {
            if (warmUp) {
                // Give the full player a layout frame while the live mini is still visible.
                withFrameNanos { }
                withFrameNanos { }
            }
            if (flightPill == null) flightPill = livePillBounds()
            animate(
                initialValue = fraction,
                targetValue = target,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 360f,
                    visibilityThreshold = 0.0005f,
                ),
            ) { value, _ -> fraction = value.coerceIn(0f, 1f) }
            if (!open) {
                flightPill = null
                mounted = false
            }
        }
    }
}

internal fun shouldOpenPlayerSheet(fraction: Float, velocity: Float, heightPx: Float): Boolean =
    (fraction - velocity * 0.14f / heightPx.coerceAtLeast(1f)) >= 0.42f

internal fun playerShellFrame(pill: Rect, viewport: Rect, progress: Float): Rect =
    lerp(pill, viewport, progress.coerceIn(0f, 1f))

private fun smoothFade(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun fullPlayerAlpha(phase: Float): Float = smoothFade((phase - 0.035f) / 0.28f)

/** Capture the glass while idle, then reuse it for the entire gesture. */
@Composable
internal fun Modifier.playerSheetSource(sheet: PlayerSheet?): Modifier {
    if (sheet == null) return this
    val chrome = rememberGraphicsLayer()
    val live by remember(sheet) { derivedStateOf { !sheet.visible } }
    DisposableEffect(sheet, chrome) {
        onDispose {
            if (sheet.miniChrome === chrome) sheet.miniChrome = null
        }
    }
    return onGloballyPositioned { sheet.miniCoordinates = it }
        .graphicsLayer {
            // Hide the stationary source, including its glass, while the host draws the morph.
            alpha = if (live) 1f else 0f
        }
        .drawWithContent {
            if (live) {
                chrome.record { this@drawWithContent.drawContent() }
                sheet.miniChrome = chrome
                chrome.alpha = 1f
                drawLayer(chrome)
                val source = sheet.miniCoordinates
                val foreground = sheet.foregroundCoordinates
                val controls = sheet.controlsCoordinates
                if (source?.isAttached == true && foreground?.isAttached == true) {
                    sheet.foregroundOffset = source.localPositionOf(foreground, Offset.Zero)
                    sheet.controlsStart = if (controls?.isAttached == true) {
                        val edge = foreground.localPositionOf(controls, Offset.Zero).x
                        if (layoutDirection == LayoutDirection.Rtl) edge + controls.size.width else edge
                    } else {
                        if (layoutDirection == LayoutDirection.Rtl) 0f else foreground.size.width.toFloat()
                    }
                    sheet.miniForeground?.let { layer ->
                        layer.alpha = 1f
                        val offset = sheet.foregroundOffset
                        translate(offset.x, offset.y) { drawLayer(layer) }
                    }
                }
            }
        }
}

/** Record the row separately so its text and transport never stretch with the glass. */
@Composable
internal fun Modifier.playerSheetForeground(sheet: PlayerSheet?): Modifier {
    if (sheet == null) return this
    val foreground = rememberGraphicsLayer()
    DisposableEffect(sheet, foreground) {
        onDispose {
            if (sheet.miniForeground === foreground) sheet.miniForeground = null
        }
    }
    return onGloballyPositioned { sheet.foregroundCoordinates = it }
        .drawWithContent {
            foreground.record { this@drawWithContent.drawContent() }
            sheet.miniForeground = foreground
        }
}

internal fun Modifier.playerSheetControls(sheet: PlayerSheet?): Modifier =
    if (sheet == null) this else onGloballyPositioned { sheet.controlsCoordinates = it }

@Composable
internal fun PlayerSheetHost(
    sheet: PlayerSheet,
    handlesBack: Boolean,
    reduceMotion: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!sheet.mounted) return
    PredictiveBackHandler(enabled = handlesBack && sheet.visible) { events ->
        try {
            events.collect { event -> if (!reduceMotion) sheet.previewBack(event.progress) }
            sheet.setOpen(false, immediate = reduceMotion)
        } catch (cancelled: CancellationException) {
            sheet.setOpen(true, immediate = reduceMotion)
            throw cancelled
        }
    }
    val drag = rememberDraggableState(sheet::moveBy)
    val plate = MaterialTheme.colorScheme.surface
    val titleLayer = rememberGraphicsLayer()
    val controlsLayer = rememberGraphicsLayer()
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val aperture = Path()
            val viewport = Rect(Offset.Zero, size)
            var recordedForeground: GraphicsLayer? = null
            onDrawWithContent {
                val phase = sheet.fraction
                val pill = sheet.pillBounds()
                if (phase <= 0f) {
                    return@onDrawWithContent
                }
                if (phase >= 1f || pill == null || reduceMotion) {
                    drawContent()
                } else {
                    val frame = playerShellFrame(pill, viewport, phase)
                    val radius = pill.height * 0.5f * (1f - phase)
                    val glassAlpha = 1f - smoothFade(phase / 0.32f)
                    val titleAlpha = 1f - smoothFade(phase / 0.38f)
                    val controlsAlpha = 1f - smoothFade(phase / 0.28f)
                    drawRect(Color.Black, alpha = phase * 0.28f)
                    aperture.reset()
                    aperture.addRoundRect(RoundRect(frame, CornerRadius(radius)))
                    clipPath(aperture) {
                        drawRect(plate, frame.topLeft, frame.size, alpha = smoothFade(phase / 0.10f))
                        this@onDrawWithContent.drawContent()
                    }
                    // Only the glass widens. The foreground keeps its recorded size and insets.
                    val miniTop = frame.top
                    sheet.miniChrome?.takeIf { glassAlpha > 0f && it.size.width > 0 }?.let { glass ->
                        glass.alpha = glassAlpha
                        translate(frame.left, miniTop) {
                            scale(scaleX = frame.width / glass.size.width, scaleY = 1f, pivot = Offset.Zero) {
                                drawLayer(glass)
                            }
                        }
                    }
                    sheet.miniForeground?.let { foreground ->
                        if (titleAlpha <= 0f && controlsAlpha <= 0f) return@let
                        val offset = sheet.foregroundOffset
                        if (recordedForeground !== foreground) {
                            val split = sheet.controlsStart
                            val rtl = layoutDirection == LayoutDirection.Rtl
                            titleLayer.record(size = foreground.size) {
                                if (rtl) clipRect(left = split) { drawLayer(foreground) }
                                else clipRect(right = split) { drawLayer(foreground) }
                            }
                            controlsLayer.record(size = foreground.size) {
                                if (rtl) clipRect(right = split) { drawLayer(foreground) }
                                else clipRect(left = split) { drawLayer(foreground) }
                            }
                            recordedForeground = foreground
                        }
                        val y = miniTop + offset.y
                        val left = frame.left + offset.x
                        val right = frame.right - pill.width + offset.x
                        val rtl = layoutDirection == LayoutDirection.Rtl
                        if (titleAlpha > 0f) {
                            titleLayer.alpha = titleAlpha
                            translate(if (rtl) right else left, y) { drawLayer(titleLayer) }
                        }
                        if (controlsAlpha > 0f) {
                            controlsLayer.alpha = controlsAlpha
                            translate(if (rtl) left else right, y) { drawLayer(controlsLayer) }
                        }
                    }
                    drawRoundRect(
                        Color.White.copy(alpha = 0.13f * (1f - glassAlpha) * (1f - phase)),
                        frame.topLeft,
                        frame.size,
                        CornerRadius(radius),
                        style = Stroke(0.5.dp.toPx()),
                    )
                }
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { sheet.heightPx = it.height.toFloat().coerceAtLeast(1f) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Vertical,
                    enabled = !reduceMotion && sheet.visible,
                    onDragStopped = { velocity -> sheet.finishDrag(velocity) },
                )
                .graphicsLayer {
                    val phase = sheet.fraction
                    val pill = sheet.pillBounds()
                    alpha = if (reduceMotion) 1f else fullPlayerAlpha(phase)
                    if (phase <= 0f) {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = size.height
                    } else if (phase >= 1f || reduceMotion) {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = 0f
                    } else if (pill == null || size.width <= 0f || size.height <= 0f) {
                        scaleX = 1f
                        scaleY = 1f
                        translationX = 0f
                        translationY = (1f - phase) * size.height
                    } else {
                        val frame = playerShellFrame(pill, Rect(Offset.Zero, size), phase)
                        // Fit the live player over the same aperture as the shell.
                        // Its cover and backdrop share this transform and keep their aspect.
                        val scale = maxOf(frame.width / size.width, frame.height / size.height)
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                        translationX = frame.left
                        translationY = frame.top
                    }
                },
            content = content,
        )
    }
}
