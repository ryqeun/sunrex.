package com.runes.sunrex.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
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

/**
 * He is the sunrise: the glow and rays of the app icon, behind Sunrex. [x] is a part of the width, [y] the height his
 * chest is at. [strength] 1 is the icon itself, for the ring screen. [ray]: yellow light on cream or wine, but on black
 * it would turn green, so there it is orange. With a [horizon] (px) nothing shines below it: the sun comes up behind
 * the card Sunrex stands on, and [y] counts up from there.
 */
internal fun Modifier.sunburst(x: Float, y: Dp, radius: Dp, strength: Float, ray: Color = Spark, horizon: (() -> Float)? = null) = drawBehind {
    val floor = horizon?.invoke()
    val at = Offset(size.width * x, if (floor == null) y.toPx() else floor - y.toPx())
    val r = radius.toPx()
    val rays = Path()
    repeat(RAYS) { i ->
        val a = (i + 0.35) * 2 * PI / RAYS
        val long = r * if (i % 2 == 0) 1.25f else 1f // like the icon: long and short ones take turns
        val near = r * RAY_FROM
        rays.moveTo(at.x + near * cos(a - RAY_HALF).toFloat(), at.y + near * sin(a - RAY_HALF).toFloat())
        rays.lineTo(at.x + long * cos(a).toFloat(), at.y + long * sin(a).toFloat())
        rays.lineTo(at.x + near * cos(a + RAY_HALF).toFloat(), at.y + near * sin(a + RAY_HALF).toFloat())
        rays.close()
    }
    val light = Brush.radialGradient(
        0f to ray.copy(alpha = strength),
        0.45f to Fire.copy(alpha = strength * 0.7f),
        1f to Fire.copy(alpha = 0f),
        center = at,
        radius = r
    )
    val beams = Brush.radialGradient(
        RAY_FROM / LONGEST to ray.copy(alpha = 0f), // they grow out of the glow: no edge where they start
        0.5f to ray.copy(alpha = strength * 0.6f),
        1f to ray.copy(alpha = 0f),
        center = at,
        radius = r * LONGEST
    )
    clipRect(top = -size.height, bottom = floor ?: size.height) {
        drawCircle(light, r, at)
        drawPath(rays, beams)
    }
}

private const val LONGEST = 1.25f
private const val RAY_FROM = 0.35f
private const val RAY_HALF = 0.12
private const val RAYS = 16

/** The main button, everywhere: fire orange with dark letters, in light and dark. (Material's own takes the text colour.) */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(containerColor = Action, contentColor = OnAction),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) = androidx.compose.material3.Button(onClick, modifier, shape = shape, colors = colors, contentPadding = contentPadding, content = content)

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
    Surface(Modifier.fillMaxWidth().animateContentSize(), shape = MaterialTheme.shapes.medium, color = Card) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).semantics { stateDescription = said }
                    .heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (value.isNotEmpty()) {
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = if (warn) MaterialTheme.colorScheme.error else Soft)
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

/** For the second-best thing to press. */
@Composable
internal fun quietButton() = ButtonDefaults.buttonColors(containerColor = Key, contentColor = Ink)

/** Orange is "on" for every switch, as for buttons, days and chips. */
@Composable
internal fun switchColors() = SwitchDefaults.colors(
    checkedTrackColor = Action,
    checkedThumbColor = OnAction,
    uncheckedTrackColor = Well,
    uncheckedBorderColor = Soft,
    uncheckedThumbColor = Soft
)
