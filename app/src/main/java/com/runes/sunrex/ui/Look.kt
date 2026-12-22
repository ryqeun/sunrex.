package com.runes.sunrex.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** He is the sunrise: flat rays behind Sunrex. [x] is a part of the width, [y] the height his chest is at. */
fun Modifier.sunrays(x: Float, y: Dp) = drawBehind {
    val from = Offset(size.width * x, y.toPx())
    val far = size.width + size.height
    val step = 2 * PI / RAYS
    val ray = Path()
    repeat(RAYS) { i ->
        val a = i * step + 0.1
        val b = a + step * 0.5
        ray.moveTo(from.x, from.y)
        ray.lineTo(from.x + far * cos(a).toFloat(), from.y + far * sin(a).toFloat())
        ray.lineTo(from.x + far * cos(b).toFloat(), from.y + far * sin(b).toFloat())
        ray.close()
    }
    drawPath(ray, Ray)
}

private const val RAYS = 14

/** Lets the last [zone] of a list go soft and then empty, so a floating button there covers nothing you need. */
fun Modifier.fadeAbove(zone: Dp) = padding(bottom = zone).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0.9f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/** Shakes its content like a head saying no, once for each new [count]. The system's "Remove animations" stops it. */
@Composable
fun Modifier.shakeNo(count: Int): Modifier {
    val x = remember { Animatable(0f) }
    LaunchedEffect(count) { if (count > 0) x.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 1_200f), initialVelocity = 45f) }
    return graphicsLayer { translationX = x.value * SHAKE.toPx() }
}

/** A small jump each time [key] changes: something just happened here. */
@Composable
fun Modifier.pop(key: Any?): Modifier {
    val s = remember { Animatable(1f) }
    val first = remember { arrayOf(key) }
    LaunchedEffect(key) {
        if (first[0] == key) return@LaunchedEffect
        first[0] = null
        s.snapTo(POP_FROM)
        s.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    return graphicsLayer {
        scaleX = s.value
        scaleY = s.value
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
    }
}

private val SHAKE = 10.dp
private const val POP_FROM = 0.86f

/**
 * Depth without clutter: one line that says what is set ([value]), and everything about it one tap away. The whole
 * line is the target; screen readers hear the title, the value and whether it is open.
 */
@Composable
fun Fold(title: String, value: String, open: Boolean, onToggle: () -> Unit, warn: Boolean = false, content: @Composable () -> Unit) {
    val said = stringResource(if (open) R.string.fold_open else R.string.fold_closed)
    Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.medium, color = Maroon) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).semantics { stateDescription = said }
                    .heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (value.isNotEmpty()) {
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = if (warn) MaterialTheme.colorScheme.error else Gold)
                    }
                }
                Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(28.dp).graphicsLayer { rotationZ = if (open) 180f else 0f }, tint = Soft)
            }
            if (open) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
            }
        }
    }
}
