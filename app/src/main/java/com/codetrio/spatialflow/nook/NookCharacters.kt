package com.codetrio.spatialflow.nook

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlin.random.Random

val NookCharacterKinds = listOf("bunny", "bear", "cat")

private val Ink = Color(0xFF5A3B45)
private val InnerEar = Color(0xFFFFC2D4)
private val Blush = Color(0xFFFF8FB1)

/**
 * The bunny / bear / cat, drawn in code (ported from the web version's SVG) so they
 * can bob and blink without any image files. Pass [phase] = true on the second one so
 * the two bob out of step.
 */
@Composable
fun CharacterAvatar(
    kind: String,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    phase: Boolean = false
) {
    val transition = rememberInfiniteTransition(label = "avatar")

    val bob = if (animate) {
        transition.animateFloat(
            initialValue = if (phase) 1f else 0f,
            targetValue = if (phase) 0f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bob"
        ).value
    } else 0f

    val blink = if (animate) {
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 4000
                    1f at 0
                    1f at 3680
                    0.1f at 3800
                    1f at 3920
                }
            ),
            label = "blink"
        ).value
    } else 1f

    val skin = when (kind) {
        "bear" -> Color(0xFFE6B283)
        "cat" -> Color(0xFFFFD28A)
        else -> Color(0xFFFFFFFF)
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            translationY = -bob * 7.dp.toPx()
            rotationZ = bob * 2f
        }
    ) {
        val s = size.minDimension / 104f
        withTransform({
            scale(s, s, pivot = Offset.Zero)
            translate(2f, 2f)
        }) {
            when (kind) {
                "bear" -> {
                    circle(24f, 30f, 13f, skin, Ink)
                    circle(24f, 30f, 6f, InnerEar, null)
                    circle(76f, 30f, 13f, skin, Ink)
                    circle(76f, 30f, 6f, InnerEar, null)
                }
                "cat" -> {
                    triangle(20f, 42f, 24f, 10f, 48f, 28f, skin)
                    triangle(80f, 42f, 76f, 10f, 52f, 28f, skin)
                }
                else -> {
                    oval(34f, 22f, 9f, 22f, skin, Ink)
                    oval(34f, 24f, 4f, 14f, InnerEar, null)
                    oval(66f, 22f, 9f, 22f, skin, Ink)
                    oval(66f, 24f, 4f, 14f, InnerEar, null)
                }
            }

            // head
            circle(50f, 60f, 32f, skin, Ink)

            // eyes (squash vertically to blink)
            withTransform({ scale(1f, blink, pivot = Offset(50f, 58f)) }) {
                drawCircle(Ink, radius = 4f, center = Offset(39f, 58f))
                drawCircle(Ink, radius = 4f, center = Offset(61f, 58f))
            }

            // cheeks
            oval(29f, 70f, 6f, 4f, Blush.copy(alpha = 0.6f), null)
            oval(71f, 70f, 6f, 4f, Blush.copy(alpha = 0.6f), null)

            // smile
            drawArc(
                color = Ink,
                startAngle = 40f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(42f, 56f),
                size = Size(16f, 16f),
                style = Stroke(width = 3f, cap = StrokeCap.Round)
            )
        }
    }
}

private fun DrawScope.oval(cx: Float, cy: Float, rx: Float, ry: Float, fill: Color, stroke: Color?) {
    val topLeft = Offset(cx - rx, cy - ry)
    val size = Size(rx * 2, ry * 2)
    drawOval(fill, topLeft, size)
    if (stroke != null) drawOval(stroke, topLeft, size, style = Stroke(width = 3f))
}

private fun DrawScope.circle(cx: Float, cy: Float, r: Float, fill: Color, stroke: Color?) {
    drawCircle(fill, radius = r, center = Offset(cx, cy))
    if (stroke != null) drawCircle(stroke, radius = r, center = Offset(cx, cy), style = Stroke(width = 3f))
}

private fun DrawScope.triangle(
    x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, fill: Color
) {
    val path = Path().apply {
        moveTo(x1, y1)
        lineTo(x2, y2)
        lineTo(x3, y3)
        close()
    }
    drawPath(path, fill)
    drawPath(path, Ink, style = Stroke(width = 3f, join = StrokeJoin.Round))
}

// ---------------------------------------------------------------------------
// Floating background hearts
// ---------------------------------------------------------------------------

@Composable
fun FloatingHearts(modifier: Modifier = Modifier, count: Int = 12) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        repeat(count) { i ->
            key(i) { RisingGlyph(i, widthPx, heightPx) }
        }
    }
}

@Composable
private fun RisingGlyph(index: Int, widthPx: Float, heightPx: Float) {
    val palette = LocalNook.current
    val rnd = remember { Random(index * 7919 + 13) }
    val xFraction = remember { rnd.nextFloat() }
    val sizeSp = remember { 14 + rnd.nextInt(22) }
    val durationMs = remember { 12000 + rnd.nextInt(14000) }
    val phaseMs = remember { rnd.nextInt(durationMs) }
    val glyph = if (index % 3 == 0) "✿" else "♡"

    val progress by rememberInfiniteTransition(label = "heart$index").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMs, easing = LinearEasing),
            initialStartOffset = StartOffset(phaseMs, StartOffsetType.FastForward)
        ),
        label = "rise"
    )

    Text(
        text = glyph,
        color = palette.pink.copy(alpha = 0.35f),
        fontSize = sizeSp.sp,
        modifier = Modifier
            .offset {
                IntOffset(
                    (xFraction * widthPx).toInt(),
                    (heightPx - progress * (heightPx + 160f)).toInt()
                )
            }
            .graphicsLayer { rotationZ = progress * 25f }
    )
}

// ---------------------------------------------------------------------------
// Confetti burst when you send or receive love
// ---------------------------------------------------------------------------

private data class Fly(val id: Long, val emoji: String, val x: Float, val dx: Float, val delayMs: Int)

@Composable
fun BurstLayer(bursts: Flow<List<String>>, modifier: Modifier = Modifier) {
    val flies = remember { mutableStateListOf<Fly>() }
    val counter = remember { longArrayOf(0L) }

    LaunchedEffect(bursts) {
        bursts.collect { emojis ->
            if (emojis.isEmpty()) return@collect
            repeat(12) { i ->
                flies.add(
                    Fly(
                        id = counter[0]++,
                        emoji = emojis[i % emojis.size],
                        x = 0.2f + Random.nextFloat() * 0.6f,
                        dx = Random.nextFloat() * 120f - 60f,
                        delayMs = (Random.nextFloat() * 400f).toInt()
                    )
                )
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val startY = heightPx - with(density) { 140.dp.toPx() }
        flies.forEach { fly ->
            key(fly.id) {
                FlyingEmoji(fly, widthPx, startY, heightPx) { flies.remove(fly) }
            }
        }
    }
}

@Composable
private fun FlyingEmoji(fly: Fly, widthPx: Float, startY: Float, heightPx: Float, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val started = remember { androidx.compose.runtime.mutableStateOf(false) }

    LaunchedEffect(fly.id) {
        delay(fly.delayMs.toLong())
        started.value = true
        progress.animateTo(1f, tween(1600, easing = FastOutSlowInEasing))
        onDone()
    }

    Text(
        text = fly.emoji,
        fontSize = 28.sp,
        modifier = Modifier
            .offset {
                IntOffset(
                    (fly.x * widthPx + fly.dx * progress.value).toInt(),
                    (startY - progress.value * heightPx * 0.6f).toInt()
                )
            }
            .graphicsLayer {
                alpha = if (started.value) 1f - progress.value else 0f
                val sc = 1f + 0.4f * progress.value
                scaleX = sc
                scaleY = sc
            }
    )
}
