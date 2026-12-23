package com.runes.sunrex.ui

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.runes.sunrex.R

/** D6: Sunrex's moods, one cut from the brand sheets each (docs/brand). One character, never a new one. */
enum class Mood(@DrawableRes val res: Int) {
    DEADPAN(R.drawable.sunrex_deadpan),
    GRIN(R.drawable.sunrex_grin),
    PROUD(R.drawable.sunrex_proud),
    GLEE(R.drawable.sunrex_glee),
    GIGGLE(R.drawable.sunrex_giggle),
    YAWN(R.drawable.sunrex_yawn),
    SLEEPING(R.drawable.sunrex_sleeping),
    SWEAT(R.drawable.sunrex_sweat),
    PANIC(R.drawable.sunrex_panic),
    REALLY(R.drawable.sunrex_really),
    ROAR(R.drawable.sunrex_roar),
    MUG(R.drawable.sunrex_mug),
    PHONE(R.drawable.sunrex_phone_sit),
    DETECTIVE(R.drawable.sunrex_detective)
}

/** True when the phone's "Remove animations" (animator scale 0) is on: Sunrex then holds still. */
@Composable
fun motionOff(): Boolean {
    val c = LocalContext.current
    return remember { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * Sunrex in [mood], breathing (his feet stay put, so he can stand on the edge of a card) unless animations are off, with
 * a small jump when his mood changes. Decorative by default: the text next to him says the same. With [onPoke] he is a
 * button (48 dp at least) that screen readers call "Sunrex".
 */
@Composable
fun Dino(mood: Mood, height: Dp, modifier: Modifier = Modifier, onPoke: (() -> Unit)? = null) {
    val breath = if (motionOff()) {
        0f
    } else {
        val t = rememberInfiniteTransition(label = "breath")
        val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(BREATH_MS), RepeatMode.Reverse), label = "y")
        y
    }
    val tap = if (onPoke == null) {
        Modifier
    } else {
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.dino_poke), role = Role.Button, onClick = onPoke)
    }
    Box(modifier.then(tap), contentAlignment = Alignment.BottomCenter) {
        val art = painterResource(mood.res)
        Image(
            art,
            contentDescription = if (onPoke == null) null else stringResource(R.string.dino_name),
            modifier = Modifier.height(height)
                // Without this a picture shown bigger than its file keeps its own width and floats in the middle.
                .aspectRatio(art.intrinsicSize.width / art.intrinsicSize.height, matchHeightConstraintsFirst = true)
                .offset(y = SEAT).pop(mood).graphicsLayer {
                    scaleY = 1f + BREATH * breath
                    transformOrigin = TransformOrigin(0.5f, 1f)
                },
            contentScale = ContentScale.Fit
        )
    }
}

private val SEAT = 2.dp // a hair behind the edge he stands on, so no gap ever shows
private const val BREATH = 0.022f
private const val BREATH_MS = 1600
