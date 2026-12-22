package com.runes.sunrex.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The look of the app comes from Sunrex himself: he is drawn with a rough marker, so his cards and keys are too.

/**
 * A box cut out by hand: no two corners alike and every edge bows in a little. It never reaches outside its bounds, so
 * nothing is clipped and touch targets keep their size. [cut] picks one of the variants: neighbours should differ.
 */
class InkShape(private val corner: Dp, private val cut: Int = 0) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val bow = minOf(with(density) { BOW.toPx() }, w / 8, h / 8)
        val r = minOf(with(density) { corner.toPx() }, w / 2.6f, h / 2.6f)
        fun n(i: Int) = r * CORNERS[(cut * 3 + i) % CORNERS.size]
        fun b(i: Int, side: Float) = minOf(bow, side / SHORT) * BOWS[(cut * 3 + i) % BOWS.size] // a short side bows less, or it looks dented
        return Outline.Generic(
            Path().apply {
                moveTo(n(0), 0f)
                quadraticTo(w * 0.45f, b(0, w), w - n(1), 0f)
                quadraticTo(w, 0f, w, n(2))
                quadraticTo(w - b(1, h), h * 0.55f, w, h - n(3))
                quadraticTo(w, h, w - n(4), h)
                quadraticTo(w * 0.6f, h - b(2, w), n(5), h)
                quadraticTo(0f, h, 0f, h - n(6))
                quadraticTo(b(3, h), h * 0.4f, 0f, n(7))
                quadraticTo(0f, 0f, n(0), 0f)
                close()
            }
        )
    }

    private companion object {
        val BOW = 3.dp
        const val SHORT = 30f
        val CORNERS = floatArrayOf(1f, 0.72f, 0.9f, 1.2f, 0.8f, 1.1f, 0.68f)
        val BOWS = floatArrayOf(1f, 0.5f, 0.8f, 0.3f, 0.9f)
    }
}

/** The marker line around cards and keys, the same brown as the line around Sunrex. Decoration: no meaning hangs on it. */
val Marker = BorderStroke(2.5.dp, Brown)

/** The one big gold button of a screen. */
val BigButtonShape = InkShape(22.dp, 3)

/** Flat sun rays behind Sunrex: he is the sunrise. [x] and [y] say where he stands, as parts of the width and height. */
fun Modifier.sunrays(color: Color, x: Float, y: Float) = drawBehind {
    val from = Offset(size.width * x, size.height * y)
    val far = size.width + size.height
    val step = 2 * PI / RAYS
    val ray = Path()
    repeat(RAYS) { i ->
        val a = i * step + 0.1
        val b = a + step * if (i % 2 == 0) 0.55 else 0.42 // uneven, like everything drawn by hand
        ray.moveTo(from.x, from.y)
        ray.lineTo(from.x + far * cos(a).toFloat(), from.y + far * sin(a).toFloat())
        ray.lineTo(from.x + far * cos(b).toFloat(), from.y + far * sin(b).toFloat())
        ray.close()
    }
    drawPath(ray, color)
}

private const val RAYS = 14

/** Shakes its content like a head saying no, once for each new [count]. The system's "Remove animations" stops it. */
@Composable
fun Modifier.shakeNo(count: Int): Modifier {
    val x = remember { Animatable(0f) }
    LaunchedEffect(count) {
        if (count > 0) {
            x.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 1_200f), initialVelocity = 45f)
        }
    }
    return graphicsLayer { translationX = x.value * SHAKE.toPx() }
}

private val SHAKE = 10.dp
