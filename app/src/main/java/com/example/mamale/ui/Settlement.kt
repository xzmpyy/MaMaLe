package com.example.mamale.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.mamale.domain.*

// 四人最少转账最多三笔。两付两收时，分叉者到合流者的那一笔排在中间。
internal fun flowOrder(payments: List<Payment>): List<Payment> {
    if (payments.size != 3) return payments
    val middle =
        payments.singleOrNull { p ->
            payments.count { it.from == p.from } == 2 && payments.count { it.to == p.to } == 2
        } ?: return payments
    return listOf(
        payments.single { it.from != middle.from },
        middle,
        payments.single { it.to != middle.to },
    )
}

internal data class Band(val payment: Payment, val start: Float, val end: Float, val width: Float)

internal fun flowBands(payments: List<Payment>, pitch: Float): List<Band> {
    val ordered = flowOrder(payments)
    val total = ordered.sumOf { it.amount.toDouble() }
    val widths =
        ordered.map {
            (it.amount / total *
                    when (ordered.size) {
                        1 -> 32
                        2 -> 52
                        else -> 66
                    })
                .toFloat()
                .coerceAtLeast(4f)
        }
    fun centers(keys: List<Int>): List<Float> {
        val groups = keys.distinct()
        return keys.mapIndexed { i, key ->
            val center = (groups.indexOf(key) - (groups.size - 1) * .5f) * pitch
            val indices = keys.indices.filter { keys[it] == key }
            val height = indices.sumOf { widths[it].toDouble() }.toFloat()
            val before = indices.filter { it < i }.sumOf { widths[it].toDouble() }.toFloat()
            center - height / 2 + before + widths[i] / 2
        }
    }
    val starts = centers(ordered.map { it.from })
    val ends = centers(ordered.map { it.to })
    return ordered.mapIndexed { i, p -> Band(p, starts[i], ends[i], widths[i]) }
}

@Composable
fun Transfers(g: Game, payments: List<Payment>) {
    val book = LocalBook.current
    if (payments.isEmpty()) {
        Note("所有人都是 0 分，无需转账")
        return
    }
    val names = book.names(g)
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val pitch = 96f * scale
    val bands = remember(payments, pitch) { flowBands(payments, pitch) }
    val left = bands.map { it.payment.from }.distinct()
    val right = bands.map { it.payment.to }.distinct()
    val rows = maxOf(left.size, right.size)
    val height = (rows * pitch).dp
    val out = colors.error
    val into = colors.primary
    val descriptions =
        bands.map {
            val p = it.payment
            "${names[p.from]} 付给 ${names[p.to]} ${p.amount} 分"
        }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            "付出",
            Modifier.width(64.dp),
            color = out,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Text(
            "收到",
            Modifier.width(64.dp),
            color = into,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact =
            maxWidth < 290.dp ||
                scale > 1.25f ||
                payments.any { it.amount >= 1000000 } ||
                (left + right).any { names[it].length > 4 }
        Column {
            Row(
                Modifier.fillMaxWidth().height(height).clearAndSetSemantics {
                    contentDescription = descriptions.joinToString("，")
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                @Composable
                fun side(seats: List<Int>) {
                    Column(
                        Modifier.width(64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        seats.forEach { seat ->
                            Column(
                                Modifier.height(pitch.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Face(book.player(g.seats[seat]), 32)
                                Text(
                                    names[seat],
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
                side(left)
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    SmoothCanvas(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
                        val w = size.width
                        val mid = size.height / 2
                        val fill =
                            Brush.horizontalGradient(
                                listOf(out.copy(alpha = .48f), into.copy(alpha = .48f))
                            )
                        bands.forEach { b ->
                            val a = mid + b.start.dp.toPx()
                            val z = mid + b.end.dp.toPx()
                            val half = b.width.dp.toPx() / 2
                            val path =
                                Path().apply {
                                    moveTo(0f, a - half)
                                    cubicTo(w * .43f, a - half, w * .57f, z - half, w, z - half)
                                    lineTo(w, z + half)
                                    cubicTo(w * .57f, z + half, w * .43f, a + half, 0f, a + half)
                                    close()
                                }
                            drawPath(path, fill)
                        }
                        fun bars(seats: List<Int>, from: Boolean) {
                            seats.forEachIndexed { i, seat ->
                                val y = mid + ((i - (seats.size - 1) * .5f) * pitch).dp.toPx()
                                val h =
                                    bands
                                        .filter {
                                            (if (from) it.payment.from else it.payment.to) == seat
                                        }
                                        .sumOf { it.width.toDouble() }
                                        .toFloat()
                                        .coerceAtLeast(14f)
                                        .dp
                                        .toPx()
                                val thickness = 5.dp.toPx()
                                drawRoundRect(
                                    if (from) out else into,
                                    Offset((if (from) 0f else w) - thickness / 2, y - h / 2),
                                    Size(thickness, h),
                                    CornerRadius(thickness / 2),
                                )
                            }
                        }
                        bars(left, true)
                        bars(right, false)
                    }
                    bands.forEachIndexed { i, b ->
                        Surface(
                            Modifier.offset(y = ((b.start + b.end) / 2).dp),
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            Text(
                                if (compact) "第 ${i+1} 笔" else "${b.payment.amount} 分",
                                Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
                side(right)
            }
            if (compact) {
                descriptions.forEachIndexed { i, d -> Note("${i+1}. $d") }
            }
        }
    }
}
