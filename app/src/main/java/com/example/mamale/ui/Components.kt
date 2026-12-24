package com.example.mamale.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.mamale.R
import com.example.mamale.domain.*
import java.text.SimpleDateFormat
import java.util.*

val light =
    lightColorScheme(
        primary = Color(0xFF506F63),
        onPrimary = Color(0xFFFAF8F2),
        background = Color(0xFFF6F4EE),
        surface = Color(0xFFFCFBF7),
        surfaceContainerHigh = Color(0xFFFCFBF7),
        onBackground = Color(0xFF303934),
        onSurface = Color(0xFF303934),
        onSurfaceVariant = Color(0xFF606B64),
        outlineVariant = Color(0xFFD5D9D1),
        secondaryContainer = Color(0xFFE1E9E2),
        onSecondaryContainer = Color(0xFF303934),
        secondary = Color(0xFF7B6480),
        tertiary = Color(0xFF556E80),
        error = Color(0xFF985F59),
    )
val dark =
    darkColorScheme(
        primary = Color(0xFFA4BEB0),
        onPrimary = Color(0xFF1C2C25),
        background = Color(0xFF202522),
        surface = Color(0xFF282F2B),
        surfaceContainerHigh = Color(0xFF282F2B),
        onBackground = Color(0xFFEBEAE2),
        onSurface = Color(0xFFEBEAE2),
        onSurfaceVariant = Color(0xFFB3BCB4),
        outlineVariant = Color(0xFF454E48),
        secondaryContainer = Color(0xFF303D36),
        onSecondaryContainer = Color(0xFFEBEAE2),
        secondary = Color(0xFFC3B1C7),
        tertiary = Color(0xFFA9C0CF),
        error = Color(0xFFDCA8A0),
    )
val colors
    @Composable get() = MaterialTheme.colorScheme
val corners = RoundedCornerShape(14.dp)

// 四人同场的四条折线：松烟绿、陶土红、烟雨蓝、暮紫。
val seriesColors
    @Composable get() = listOf(colors.primary, colors.error, colors.tertiary, colors.secondary)
val avatars =
    listOf(
        R.drawable.avatar_01,
        R.drawable.avatar_02,
        R.drawable.avatar_03,
        R.drawable.avatar_04,
        R.drawable.avatar_05,
        R.drawable.avatar_06,
        R.drawable.avatar_07,
        R.drawable.avatar_08,
        R.drawable.avatar_09,
        R.drawable.avatar_10,
        R.drawable.avatar_11,
        R.drawable.avatar_12,
        R.drawable.avatar_13,
        R.drawable.avatar_14,
        R.drawable.avatar_15,
        R.drawable.avatar_16,
        R.drawable.avatar_17,
        R.drawable.avatar_18,
        R.drawable.avatar_19,
        R.drawable.avatar_20,
        R.drawable.avatar_21,
        R.drawable.avatar_22,
        R.drawable.avatar_23,
        R.drawable.avatar_24,
        R.drawable.avatar_25,
        R.drawable.avatar_26,
        R.drawable.avatar_27,
        R.drawable.avatar_28,
        R.drawable.avatar_29,
        R.drawable.avatar_30,
    )

fun Long.signed() = if (this > 0) "+$this" else toString()

fun java.math.BigInteger.signed() = if (signum() > 0) "+$this" else toString()

// 正分松烟绿、负分陶土红、零用正常前景色；符号仍是主要含义来源。
@Composable
fun Long.scoreColor() =
    when {
        this > 0 -> colors.primary
        this < 0 -> colors.error
        else -> colors.onSurface
    }

@Composable
fun java.math.BigInteger.scoreColor() =
    when {
        signum() > 0 -> colors.primary
        signum() < 0 -> colors.error
        else -> colors.onSurface
    }

fun Long.stamp() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(this))

fun Ledger.names(g: Game) = g.seats.map { player(it).name }

val LocalBook = staticCompositionLocalOf<Ledger> { error("Missing ledger") }

typealias Action = () -> Unit

typealias Save = (Ledger, Action) -> Unit

@Composable
fun Glyph(id: Int, size: Int = 22) =
    Icon(painterResource(id), null, Modifier.size(size.dp), tint = colors.primary)

@Composable
fun Face(p: Player, size: Int = 38) =
    Image(painterResource(avatars[p.avatar - 1]), p.name, Modifier.size(size.dp))

@Composable fun Note(text: String) = Text(text, color = colors.onSurfaceVariant, fontSize = 14.sp)

@Composable fun Title(text: String) = Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun Panel(body: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = corners,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = body,
        )
    }
}

@Composable
fun Line(body: @Composable RowScope.() -> Unit) =
    Row(
        Modifier.fillMaxWidth(),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
        content = body,
    )

@Composable
fun MainButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    click: Action,
) {
    Button(
        click,
        modifier.fillMaxWidth().heightIn(min = 50.dp),
        enabled,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Link(text: String, danger: Boolean = false, click: Action) {
    TextButton(click) { Text(text, color = if (danger) colors.error else colors.primary) }
}

// 次要文字操作，用次要文字色弱化，降低误触。
@Composable
fun DimLink(text: String, click: Action) {
    TextButton(click) { Text(text, color = colors.onSurfaceVariant) }
}

@Composable
fun Choose(text: String, selected: Boolean, click: Action) {
    Surface(
        onClick = click,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.primary else colors.surface,
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
        selected = selected,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            fontSize = 15.sp,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(body: @Composable FlowRowScope.() -> Unit) =
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = body,
    )

@Composable
fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    digits: Boolean = false,
    edit: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        { if (!digits || it.all(Char::isDigit)) edit(it) },
        modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        shape = RoundedCornerShape(10.dp),
        keyboardOptions =
            KeyboardOptions(keyboardType = if (digits) KeyboardType.Number else KeyboardType.Text),
    )
}

@Composable
fun Confirm(title: String, detail: String, ok: String, close: Action, apply: Action) {
    AlertDialog(
        close,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { Link(ok, true, apply) },
        dismissButton = { Link("返回", click = close) },
    )
}

@Composable
fun Page(
    title: String,
    back: Action? = null,
    right: @Composable () -> Unit = {},
    foot: @Composable () -> Unit = {},
    body: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(back != null) { back?.invoke() }
    Column(Modifier.fillMaxSize().imePadding()) {
        if (back != null) Box(Modifier.padding(start = 10.dp)) { Link("‹ 返回", click = back) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            right()
        }
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp, 6.dp, 18.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = body,
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            foot()
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun Scores(
    g: Game,
    sums: List<Long>,
    delta: List<Long>? = null,
    label: String = "本局",
    dealer: Int? = null,
    total: String? = "本场累计",
) {
    val book = LocalBook.current
    val stacked =
        androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f ||
            (sums + delta.orEmpty()).any { it.signed().length > 6 } ||
            g.seats.any { book.player(it).name.length > 5 }
    Panel {
        if (!stacked)
            Line {
                Box(Modifier.weight(1f)) { Note("玩家") }
                if (delta != null) Note(label)
                if (total != null)
                    Box(Modifier.widthIn(min = 86.dp), contentAlignment = Alignment.CenterEnd) {
                        Note(total)
                    }
            }
        for (i in 0..3) {
            val player = book.player(g.seats[i])
            HorizontalDivider(color = colors.outlineVariant)
            if (stacked) {
                Line {
                    Face(player)
                    Text(player.name + if (dealer == i) " · 庄家" else "")
                }
                if (delta != null)
                    Text(label + "  " + delta[i].signed(), color = delta[i].scoreColor())
                if (total != null)
                    Text(total + "  " + sums[i].signed(), color = sums[i].scoreColor())
            } else
                Line {
                    Face(player)
                    Column(Modifier.weight(1f)) {
                        Text(player.name, fontWeight = FontWeight.Medium)
                        if (dealer == i) Text("庄家", color = colors.primary, fontSize = 12.sp)
                    }
                    if (delta != null)
                        Text(
                            delta[i].signed(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = delta[i].scoreColor(),
                        )
                    if (total != null)
                        Box(Modifier.widthIn(min = 86.dp), contentAlignment = Alignment.CenterEnd) {
                            Text(
                                sums[i].signed(),
                                fontWeight = FontWeight.Bold,
                                color = sums[i].scoreColor(),
                            )
                        }
                }
        }
    }
}

@Composable
fun Transfers(g: Game, payments: List<Payment>) {
    val book = LocalBook.current
    if (payments.isEmpty()) {
        Note("所有人都是 0 分，无需转账")
        return
    }
    for (p in payments) {
        TransferRow(book.player(g.seats[p.from]), book.player(g.seats[p.to]), p.amount)
        if (p.formula.isNotBlank()) Note(p.formula)
    }
}

// 每笔转账一张卡片：底色从付款人一侧的陶土红渐变到收款人一侧的松烟绿。
@Composable
private fun TransferRow(from: Player, to: Player, amount: Long) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        colors.error.copy(alpha = 0.26f),
                        colors.primary.copy(alpha = 0.26f),
                    )
                )
            )
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), shape)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Face(from, 30)
                    Text(
                        from.name,
                        Modifier.widthIn(max = 84.dp),
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val arrowColor = colors.onSurfaceVariant
                    Canvas(Modifier.size(13.dp)) {
                        val stroke = 1.6.dp.toPx()
                        val cy = size.height / 2f
                        val tip = size.width - 1.5.dp.toPx()
                        drawLine(
                            arrowColor,
                            Offset(0.5.dp.toPx(), cy),
                            Offset(tip, cy),
                            stroke,
                            StrokeCap.Round,
                        )
                        drawLine(
                            arrowColor,
                            Offset(tip - 4.5.dp.toPx(), cy - 3.5.dp.toPx()),
                            Offset(tip, cy),
                            stroke,
                            StrokeCap.Round,
                        )
                        drawLine(
                            arrowColor,
                            Offset(tip - 4.5.dp.toPx(), cy + 3.5.dp.toPx()),
                            Offset(tip, cy),
                            stroke,
                            StrokeCap.Round,
                        )
                    }
                    Text(
                        "$amount",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Face(to, 30)
                    Text(
                        to.name,
                        Modifier.widthIn(max = 84.dp),
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
