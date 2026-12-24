package com.example.mamale.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.mamale.domain.Game
import java.math.BigInteger

internal const val TREND_LIMIT = 10

// 先求整数差值，再转换为相对坐标，避免大额累计分吞掉小幅波动。
internal class ScoreRange(val low: BigInteger, val high: BigInteger) {
    private val span = (high - low).toDouble()

    fun position(v: BigInteger) =
        if (span == 0.0) 0.5f else ((high - v).toDouble() / span).toFloat()
}

@Composable
internal fun SessionTrend(g: Game) {
    if (g.rounds.isEmpty()) return
    val names = LocalBook.current.names(g)
    val data =
        remember(g) {
            List(4) { seat ->
                g.rounds.runningFold(BigInteger.ZERO) { sum, r ->
                    sum + r.scores[seat].toBigInteger()
                }
            }
        }
    val palette = seriesColors
    var focus by rememberSaveable(g.id) { mutableIntStateOf(-1) }
    Panel {
        Line {
            Box(Modifier.weight(1f)) { Title("积分变化") }
            Note("逐局累计")
        }
        val summary =
            "本场积分变化，共 ${g.handCount} 局，" +
                names.indices.joinToString("，") { names[it] + g.scores[it].signed() }
        Plot(data, palette, focus, summary, "开局", "第 ${g.handCount} 局")
        for (pair in names.indices.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in pair) {
                    val color = palette[i]
                    Surface(
                        selected = focus == i,
                        onClick = { focus = if (focus == i) -1 else i },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = color.copy(alpha = if (focus == i) 0.18f else 0.065f),
                        border = if (focus == i) BorderStroke(1.dp, color) else null,
                    ) {
                        Row(
                            Modifier.heightIn(min = 46.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(9.dp).background(color, CircleShape))
                            val value = g.scores[i].signed()
                            if (
                                value.length + names[i].length > 10 ||
                                    androidx.compose.ui.platform.LocalDensity.current.fontScale >
                                        1.2f
                            ) {
                                Column {
                                    Text(names[i], fontSize = 13.sp)
                                    Text(value, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            } else {
                                Text(names[i], Modifier.weight(1f), fontSize = 13.sp)
                                Text(value, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrendChart(points: List<BigInteger>) {
    if (points.isEmpty()) return
    val total = points.size
    val start = (total - TREND_LIMIT).coerceAtLeast(0)
    val values =
        remember(points) {
            listOf(points.getOrNull(start - 1) ?: BigInteger.ZERO) + points.drop(start)
        }
    val summary = "积分走势，共 $total 场，显示最近 ${total-start} 场，当前累计 ${points.last().signed()}"
    Plot(
        listOf(values),
        listOf(colors.primary),
        -1,
        summary,
        if (start == 0) "起点" else "第 $start 场",
        "第 $total 场",
    )
}

@Composable
private fun Plot(
    data: List<List<BigInteger>>,
    palette: List<Color>,
    focus: Int,
    summary: String,
    left: String,
    right: String,
) {
    val range = remember(data) { ScoreRange(data.minOf { it.min() }, data.maxOf { it.max() }) }
    val neutral = colors.onSurfaceVariant
    val guide = colors.outlineVariant
    val surface = colors.surface
    val loss = colors.error
    val gain = colors.primary
    val single = data.size == 1
    val zero =
        when {
            range.low.signum() > 0 -> 1f
            range.high.signum() < 0 -> 0f
            else -> range.position(BigInteger.ZERO)
        }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val plotHeight = 150.dp
        Box(Modifier.fillMaxWidth().height(plotHeight + 20.dp)) {
            if (zero in 0.08f..0.92f) {
                for (side in listOf(-1f, 1f)) Text(
                    "0",
                    Modifier.align(BiasAlignment(side, zero * 2 - 1)),
                    color = neutral,
                    fontSize = 10.sp,
                    lineHeight = 16.sp,
                )
            }
            SmoothCanvas(
                Modifier.fillMaxSize().padding(horizontal = 13.dp, vertical = 10.dp).semantics {
                    contentDescription = summary
                }
            ) {
                val w = size.width
                val h = size.height
                val baseline = h * zero
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
                for (i in 0..4) {
                    val y = i * h / 4
                    if (
                        kotlin.math.abs(y - baseline) > 6.dp.toPx() ||
                            range.low.signum() > 0 ||
                            range.high.signum() < 0
                    )
                        drawLine(
                            guide.copy(alpha = 0.65f),
                            Offset(0f, y),
                            Offset(w, y),
                            1.dp.toPx(),
                            pathEffect = dash,
                        )
                }
                if (range.low.signum() <= 0 && range.high.signum() >= 0)
                    drawLine(
                        neutral.copy(alpha = 0.55f),
                        Offset(0f, baseline),
                        Offset(w, baseline),
                        1.dp.toPx(),
                    )
                for (i in data.indices.sortedBy { it == focus }) {
                    val values = data[i]
                    val coords =
                        values.mapIndexed { j, v ->
                            Offset(w * j / values.lastIndex, h * range.position(v))
                        }
                    val path =
                        Path().apply {
                            coords.forEachIndexed { j, p ->
                                if (j == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                            }
                        }
                    fun stroke(c: Color, width: Float) {
                        drawPath(
                            path,
                            c,
                            style =
                                Stroke(
                                    width.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                        )
                    }
                    if (!single) {
                        val dim = focus >= 0 && focus != i
                        stroke(
                            palette[i].copy(alpha = if (dim) 0.15f else 1f),
                            if (dim) 1.4f else if (focus == i) 3f else 2.2f,
                        )
                        continue
                    }
                    val area =
                        Path().apply {
                            addPath(path)
                            lineTo(w, baseline)
                            lineTo(0f, baseline)
                            close()
                        }
                    fun zone(c: Color, edge: Float) {
                        if (edge == baseline) return
                        clipRect(
                            top = minOf(edge, baseline) - if (edge == 0f) 6.dp.toPx() else 0f,
                            bottom = maxOf(edge, baseline) + if (edge == h) 6.dp.toPx() else 0f,
                        ) {
                            drawPath(
                                area,
                                Brush.verticalGradient(
                                    listOf(c.copy(alpha = 0.23f), c.copy(alpha = 0.01f)),
                                    startY = edge,
                                    endY = baseline,
                                ),
                            )
                            stroke(c, 2.4f)
                        }
                    }
                    zone(gain, 0f)
                    zone(loss, h)
                    coords.zipWithNext().forEachIndexed { j, (a, b) ->
                        if (values[j].signum() == 0 && values[j + 1].signum() == 0)
                            drawLine(neutral, a, b, 2.dp.toPx())
                    }
                    coords.forEachIndexed { j, p ->
                        if (j > 0) {
                            val tone =
                                when (values[j].signum()) {
                                    1 -> gain
                                    -1 -> loss
                                    else -> neutral
                                }
                            val last = j == values.lastIndex
                            if (last) drawCircle(tone.copy(alpha = 0.16f), 9.dp.toPx(), p)
                            drawCircle(surface, if (last) 6.dp.toPx() else 3.7.dp.toPx(), p)
                            drawCircle(tone, if (last) 4.dp.toPx() else 2.2.dp.toPx(), p)
                        }
                    }
                }
            }
            if (single) {
                val latest = data.single().last()
                val fraction = range.position(latest)
                val tone = latest.scoreColor()
                // 跟随末点，在绘图区内侧留出圆点和光晕的空间。
                Text(
                    latest.signed(),
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .offset(y = 10.dp + plotHeight * fraction)
                            .graphicsLayer {
                                translationY =
                                    if (fraction > .5f) -size.height - 13.dp.toPx()
                                    else 13.dp.toPx()
                            }
                            .background(surface, RoundedCornerShape(7.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    color = tone,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(left, fontSize = 11.sp, color = neutral)
            Text(right, fontSize = 11.sp, color = neutral)
        }
    }
}
