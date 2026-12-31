package io.github.hwanyu365.argos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val HOURS = listOf(0, 6, 12, 18, 24)

/** FR#24: 하루 중 언제 썼는지. 정확한 시각은 목록이 글자로 보여주므로 화면 낭독에서는 뺀다. */
@Composable
internal fun DayStrip(spans: List<DaySpan>, height: Dp, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val tick = MaterialTheme.colorScheme.surface
    Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics {}) {
        val radius = CornerRadius(3.dp.toPx())
        drawRoundRect(track, cornerRadius = radius)
        HOURS.drop(1).dropLast(1).forEach {
            val x = size.width * it / 24
            drawLine(tick, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        }
        // 몇 초짜리 기록도 눈에 보이도록 최소 폭을 둔다.
        val least = 2.dp.toPx()
        // 이어진 구간이 조각나 보이지 않도록 구간마다가 아니라 띠 전체를 둥글게 자른다.
        clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }) {
            spans.forEach {
                val w = ((it.to - it.from) * size.width).coerceAtLeast(least)
                val x = (it.from * size.width).coerceAtMost(size.width - w)
                drawRect(color, Offset(x, 0f), Size(w, size.height))
            }
        }
    }
}

/** [DayStrip] 의 시각 눈금. 첫·끝 눈금은 띠 밖으로 나가지 않게 안쪽으로 붙인다. */
@Composable
internal fun HourAxis(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Layout(content = {
            HOURS.forEach { Text("$it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        }) { items, c ->
            val placed = items.map { it.measure(c.copy(minWidth = 0)) }
            layout(c.maxWidth, placed.maxOf { it.height }) {
                placed.forEachIndexed { i, p -> p.place((c.maxWidth * HOURS[i] / 24 - p.width / 2).coerceIn(0, c.maxWidth - p.width), 0) }
            }
        }
    }
}
