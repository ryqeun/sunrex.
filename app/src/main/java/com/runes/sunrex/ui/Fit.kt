package com.runes.sunrex.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Text with its button beside it when the text still gets room for a few words per line, else the button under the
 * text (end-aligned). Decided from the real width and font size, not a font-scale threshold: a 320dp phone at normal
 * size and a big phone at 200% both stack, a big phone at normal size keeps one row.
 */
@Composable
fun SideOrBelow(modifier: Modifier = Modifier, gap: Dp = 8.dp, text: @Composable () -> Unit, action: @Composable () -> Unit) {
    val em = MaterialTheme.typography.bodyMedium.fontSize
    Layout(contents = listOf(text, action), modifier) { (t, a), c ->
        val gapPx = gap.roundToPx()
        val width = if (c.hasBoundedWidth) c.maxWidth else Constraints.Infinity
        val ap = a.first().measure(c.copy(minWidth = 0, minHeight = 0))
        // The em goes to pixels first: Android 14+ scales big font sizes less (non-linear), so "126sp" would come out
        // far smaller at 200% than nine real 14sp letters.
        val side = width != Constraints.Infinity && width - ap.width - gapPx >= em.toPx() * MIN_TEXT_EMS
        if (side) {
            val tp = t.first().measure(Constraints(maxWidth = width - ap.width - gapPx))
            val h = maxOf(tp.height, ap.height)
            layout(width, h) {
                tp.placeRelative(0, (h - tp.height) / 2)
                ap.placeRelative(width - ap.width, (h - ap.height) / 2)
            }
        } else {
            val tp = t.first().measure(c.copy(minWidth = 0, minHeight = 0))
            val w = if (width == Constraints.Infinity) maxOf(tp.width, ap.width) else width
            layout(w, tp.height + gapPx + ap.height) {
                tp.placeRelative(0, 0)
                ap.placeRelative(w - ap.width, tp.height + gapPx)
            }
        }
    }
}

/** Buttons in one row when they all fit, else one under the other (start-aligned). No FlowRow: it costs APK size. */
@Composable
fun FitRow(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { ms, c ->
        val gapPx = gap.roundToPx()
        val ps = ms.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
        val rowWidth = ps.sumOf { it.width } + gapPx * (ps.size - 1).coerceAtLeast(0)
        if (rowWidth <= c.maxWidth) {
            val h = ps.maxOfOrNull { it.height } ?: 0
            layout(rowWidth.coerceAtLeast(c.minWidth), h) {
                var x = 0
                ps.forEach {
                    it.placeRelative(x, (h - it.height) / 2)
                    x += it.width + gapPx
                }
            }
        } else {
            val h = ps.sumOf { it.height } + gapPx * (ps.size - 1)
            layout(ps.maxOf { it.width }.coerceAtMost(c.maxWidth), h) {
                var y = 0
                ps.forEach {
                    it.placeRelative(0, y)
                    y += it.height + gapPx
                }
            }
        }
    }
}

/** About 18 to 20 characters of body text per line: less than that and a sentence turns into a word ladder. */
private const val MIN_TEXT_EMS = 9f
