package com.example.mamale.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.mamale.R
import com.example.mamale.domain.*
import java.math.BigInteger

@Composable
private fun PlayerForm(old: Player?, save: Save, close: Action, done: (Player) -> Unit) {
    val book = LocalBook.current
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    var avatar by rememberSaveable {
        mutableIntStateOf(old?.avatar ?: (book.players.size % 30 + 1))
    }
    val player =
        (old ?: remember { Player(name = "", avatar = 1) }).copy(
            name = name.trim(),
            avatar = avatar,
        )
    val check = runCatching { book.savePlayer(player) }
    AlertDialog(
        close,
        title = { Text(if (old == null) "新增玩家" else "编辑玩家") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("昵称", name) { name = it }
                if (name.isNotEmpty() && check.isFailure)
                    Text(check.exceptionOrNull()?.message.orEmpty(), color = colors.error)
                Note(if (old == null) "选一个头像" else "历史记录也会显示新昵称和头像")
                LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.heightIn(max = 330.dp)) {
                    items(avatars.size) { i ->
                        Image(
                            painterResource(avatars[i]),
                            "头像 ${i+1}",
                            Modifier.border(
                                    if (i + 1 == avatar) 3.dp else 0.dp,
                                    if (avatar == i + 1) colors.primary
                                    else androidx.compose.ui.graphics.Color.Transparent,
                                    corners,
                                )
                                .clickable { avatar = i + 1 }
                                .padding(5.dp)
                                .size(42.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button({ save(check.getOrThrow()) { done(player) } }, enabled = check.isSuccess) {
                Text("保存")
            }
        },
        dismissButton = { Link("取消", click = close) },
    )
}

@Composable
fun Players(save: Save, exit: Action) {
    val book = LocalBook.current
    var archived by rememberSaveable { mutableStateOf(false) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var archive by remember { mutableStateOf(false) }
    val who = book.players.find { it.id == selected }
    val close: Action = { selected = "" }
    if (editing) PlayerForm(who, save, { editing = false }) { editing = false }
    if (who != null) {
        val (sessions, hands, wins, points) = book.stats(who.id)
        val active = book.active?.seats?.contains(who.id) == true
        Page(
            "玩家资料",
            close,
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!active)
                        DimLink(if (who.archived) "恢复玩家" else "归档玩家") {
                            if (who.archived) save(book.savePlayer(who.copy(archived = false)), close)
                            else archive = true
                        }
                    Link("编辑") { editing = true }
                }
            },
        ) {
            Panel {
                Line {
                    Face(who, 56)
                    Title(who.name)
                }
                Note("仅统计已结算场次")
                val rate = if (hands == 0) "—" else "%.1f%%".format(wins * 100.0 / hands)
                for ((label, value) in
                    listOf(
                        "累计净分" to points,
                        "参与场次" to sessions,
                        "参与对局" to hands,
                        "胡牌次数" to wins,
                        "胡牌率" to rate,
                    )) {
                    Line {
                        Text(label, Modifier.weight(1f))
                        Title(value.toString())
                    }
                }
            }
            val trend = book.progression(who.id)
            if (trend.isNotEmpty()) {
                Panel {
                    Title("积分走势")
                    Note(
                        if (trend.size > TREND_LIMIT) "按已结算场次逐场累计 · 显示最近 $TREND_LIMIT 场"
                        else "按已结算场次逐场累计"
                    )
                    TrendChart(trend)
                }
            }
            if (active) Note("正在参场，结束后才能归档")
            else if (sessions == 0) Link("删除玩家", true) { delete = true }
        }
        if (delete)
            Confirm("删除${who.name}？", "删除后无法恢复。", "删除", { delete = false }) {
                save(book.deletePlayer(who.id)) {
                    delete = false
                    close()
                }
            }
        if (archive)
            Confirm("归档${who.name}？", "归档后不会出现在开场名单，战绩保留，可随时恢复。", "归档", { archive = false }) {
                save(book.savePlayer(who.copy(archived = true))) {
                    archive = false
                    close()
                }
            }
        return
    }
    BackHandler { exit() }
    Page("玩家", right = { Link("＋ 新增") { editing = true } }) {
        Line {
            Choose("常用", !archived) { archived = false }
            Choose("已归档", archived) { archived = true }
            Spacer(Modifier.weight(1f))
            Link(if (ascending) "场次 ↑" else "场次 ↓") { ascending = !ascending }
        }
        val people =
            book.players
                .filter { it.archived == archived }
                .sortedBy { (book.participation[it.id] ?: 0) * if (ascending) 1 else -1 }
        if (people.isEmpty()) Note(if (archived) "暂无归档玩家" else "点右上角新增玩家，之后每场都可以直接选择。")
        people.forEach { p ->
            val stats = book.stats(p.id)
            Surface(
                onClick = { selected = p.id },
                shape = corners,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Face(p, 44)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            p.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val rate =
                            if (stats.rounds == 0) "—"
                            else "%.1f%%".format(stats.wins * 100.0 / stats.rounds)
                        val summary = "已结算 ${stats.sessions} 场 · 胡牌率 $rate"
                        Text(
                            summary,
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            stats.points.signed(),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = stats.points.scoreColor(),
                        )
                        Text("累计净分", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    Text("›", fontSize = 18.sp, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PlayerChoice(player: Player, selected: Boolean = false, click: Action) {
    Surface(
        selected = selected,
        onClick = click,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) colors.primary else colors.outlineVariant),
        color = if (selected) colors.primary else colors.surface,
    ) {
        Row(
            Modifier.padding(start = 6.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Image(painterResource(avatars[player.avatar - 1]), null, Modifier.size(22.dp))
            Text(
                player.name,
                fontSize = 14.sp,
                color = if (selected) colors.onPrimary else colors.onSurface,
            )
        }
    }
}

@Composable
private fun SeatTable(seats: List<String>, target: Int, first: String, pick: (Int) -> Unit) {
    val book = LocalBook.current
    @Composable
    fun Seat(index: Int) {
        val id = seats[index]
        val player = id.takeIf { it.isNotEmpty() }?.let { book.player(it) }
        val position = listOf("下方", "右侧", "上方", "左侧")[index]
        val next = index == target && player == null
        val label = player?.name ?: if (next) "待入座" else "空位"
        Column(
            Modifier.width(80.dp)
                .semantics { contentDescription = "$position · $label" }
                .clickable { pick(index) }
                .padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (player == null) {
                Box(
                    Modifier.size(40.dp)
                        .background(
                            if (next) colors.primary else colors.secondaryContainer,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_mml_add),
                        null,
                        Modifier.size(20.dp),
                        tint = if (next) colors.onPrimary else colors.onSurfaceVariant,
                    )
                }
            } else {
                Box {
                    Face(player, 40)
                    if (first == id)
                        Text(
                            "庄",
                            Modifier.align(Alignment.BottomEnd)
                                .offset(x = 6.dp)
                                .background(colors.primary, CircleShape)
                                .padding(horizontal = 4.dp),
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            color = colors.onPrimary,
                        )
                }
            }
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color =
                    if (player != null) colors.onSurface
                    else if (next) colors.primary else colors.onSurfaceVariant,
            )
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Seat(2)
        Row(
            Modifier.fillMaxWidth().widthIn(max = 340.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Seat(3)
            Box(
                Modifier.weight(1f, false)
                    .width(114.dp)
                    .height(82.dp)
                    .background(colors.primary, corners)
                    .padding(5.dp)
                    .border(1.dp, colors.onPrimary.copy(alpha = .38f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        painterResource(R.drawable.ic_mml_rotate),
                        null,
                        Modifier.size(24.dp),
                        tint = colors.onPrimary,
                    )
                    Text("逆时针", fontSize = 13.sp, color = colors.onPrimary)
                }
            }
            Seat(1)
        }
        Seat(0)
    }
}

@Composable
fun CreateGame(save: Save, back: Action) {
    val book = LocalBook.current
    var seats by rememberSaveable { mutableStateOf(List(4) { "" }) }
    var target by rememberSaveable { mutableIntStateOf(0) }
    val count = seats.count { it.isNotEmpty() }
    fun place(id: String) {
        if (seats[target].isNotEmpty() || id in seats) return
        val filled = seats.mapIndexed { index, current -> if (index == target) id else current }
        seats = filled
        target = (1..4).map { (target + it) % 4 }.firstOrNull { filled[it].isEmpty() } ?: 0
    }
    var first by rememberSaveable { mutableStateOf("") }
    var rule by rememberSaveable { mutableStateOf(book.rules.singleOrNull()?.id.orEmpty()) }
    var base by rememberSaveable { mutableStateOf("1") }
    var add by rememberSaveable { mutableStateOf(false) }
    var swap by rememberSaveable { mutableStateOf("") }
    val chosen = book.rules.find { it.id == rule }
    val canCreate =
        count == 4 && first in seats && chosen != null && (base.toIntOrNull() ?: 0) > 0
    Page(
        "开始一场",
        back,
        foot = {
            MainButton("创建场次", enabled = canCreate) {
                save(
                    book.create(
                        Game(
                            seats = seats,
                            first = seats.indexOf(first),
                            rule = chosen!!,
                            base = base.toInt(),
                        )
                    ),
                    back,
                )
            }
        },
    ) {
        Panel {
            Line {
                Title("安排座次")
                Spacer(Modifier.weight(1f))
                Note("${count} / 4")
            }
            SeatTable(seats, target, first) { i ->
                if (seats[i].isEmpty()) target = i else swap = seats[i]
            }
            Note(if (count < 4) "点下方玩家入座，也可先点空位指定位置。" else "点桌边头像可换座或移除。")
            HorizontalDivider(color = colors.outlineVariant)
            if (count < 4) {
                Choices {
                    book.players
                        .filter { !it.archived && it.id !in seats }
                        .sortedByDescending { (book.participation[it.id] ?: 0) }
                        .forEach { p -> PlayerChoice(p) { place(p.id) } }
                }
                Link("＋ 新增玩家") { add = true }
            } else {
                Title("谁先坐庄？")
                Choices {
                    seats.forEach { id ->
                        PlayerChoice(book.player(id), id == first) { first = id }
                    }
                }
            }
        }
        Panel {
            Title("本场玩法")
            Choices { book.rules.forEach { r -> Choose(r.name, rule == r.id) { rule = r.id } } }
            chosen?.let { RuleInfo(it) }
            Field("底分", base, digits = true) { base = it }
        }
    }
    if (add)
        PlayerForm(null, save, { add = false }) {
            place(it.id)
            add = false
        }
    if (swap.isNotEmpty() && swap in seats)
        AlertDialog(
            { swap = "" },
            title = {
                Text(if (count == 1) book.player(swap).name else "与${book.player(swap).name}交换座次")
            },
            text = {
                Choices {
                    seats
                        .filter { it.isNotEmpty() && it != swap }
                        .forEach { id ->
                            PlayerChoice(book.player(id)) {
                                seats =
                                    ArrayList(
                                        seats.map {
                                            if (it == id) swap else if (it == swap) id else it
                                        }
                                    )
                                swap = ""
                            }
                        }
                }
            },
            confirmButton = {
                Link("移除座位", true) {
                    if (first == swap) first = ""
                    target = seats.indexOf(swap)
                    seats = seats.map { if (it == swap) "" else it }
                    swap = ""
                }
            },
            dismissButton = { Link("返回") { swap = "" } },
        )
}

private const val TREND_LIMIT = 10

@Composable
private fun TrendChart(points: List<BigInteger>) {
    if (points.isEmpty()) return
    // 场次多时只画最近 TREND_LIMIT 场，起点取窗口之前的累计值，不把起点拉回 0。
    val total = points.size
    val recent = points.takeLast(TREND_LIMIT)
    val startValue = if (total > recent.size) points[total - recent.size - 1] else BigInteger.ZERO
    val values = listOf(startValue) + recent
    val low = values.minOrNull() ?: BigInteger.ZERO
    val high = values.maxOrNull() ?: BigInteger.ZERO
    val flat = low == high
    val minF = if (flat) low.toFloat() - 1f else low.toFloat()
    val maxF = if (flat) high.toFloat() + 1f else high.toFloat()
    val span = maxF - minF
    val summary =
        if (total > recent.size)
            "积分走势，共 $total 场，显示最近 ${recent.size} 场，当前累计 ${points.last().signed()}"
        else "积分走势，共 $total 场，当前累计 ${points.last().signed()}"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().height(150.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.width(40.dp).fillMaxHeight().padding(vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    high.signed(),
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    low.signed(),
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(6.dp))
            val lineColor = colors.primary
            val errorColor = colors.error
            val surfaceColor = colors.surface
            val gridColor = colors.outlineVariant
            val neutralColor = colors.onSurface
            val zeroLineColor = colors.onSurfaceVariant
            Canvas(
                Modifier.weight(1f).fillMaxHeight().semantics {
                    contentDescription = summary
                }
            ) {
                val padY = 8.dp.toPx()
                val padX = 6.dp.toPx()
                val plotTop = padY
                val plotBottom = size.height - padY
                val plotHeight = plotBottom - plotTop
                val startX = padX
                val endX = size.width - padX
                val plotWidth = endX - startX
                fun xAt(i: Int) = startX + plotWidth * i / (values.size - 1)
                fun yAt(v: Float) = plotTop + (maxF - v) / span * plotHeight
                val zeroY = yAt(0f)
                if (low.signum() <= 0 && high.signum() >= 0)
                    drawLine(
                        gridColor,
                        Offset(startX, zeroY),
                        Offset(endX, zeroY),
                        1.dp.toPx(),
                        pathEffect =
                            PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                    )
                // 填充基线：零线在范围内时为零线，否则取靠近零的一侧边缘。
                val baseY = zeroY.coerceIn(plotTop, plotBottom)
                val coords = values.mapIndexed { i, v -> Offset(xAt(i), yAt(v.toFloat())) }
                if (coords.size > 1) {
                    // 以零线为界拆开折线：正分松烟绿，负分陶土红，零段用次要文字色。
                    val pieces = mutableListOf<Triple<Offset, Offset, Int>>()
                    for (i in 0 until coords.size - 1) {
                        val a = coords[i]
                        val b = coords[i + 1]
                        val sa = values[i].signum()
                        val sb = values[i + 1].signum()
                        when {
                            sa == sb -> pieces += Triple(a, b, sa)
                            sa == 0 -> pieces += Triple(a, b, sb)
                            sb == 0 -> pieces += Triple(a, b, sa)
                            else -> {
                                val t = (zeroY - a.y) / (b.y - a.y)
                                val cross = Offset(a.x + (b.x - a.x) * t, zeroY)
                                pieces += Triple(a, cross, sa)
                                pieces += Triple(cross, b, sb)
                            }
                        }
                    }
                    fun tone(sign: Int) =
                        when {
                            sign > 0 -> lineColor
                            sign < 0 -> errorColor
                            else -> zeroLineColor
                        }
                    // 同号连续区段合并为一段：零线到折线之间填色，折线本身用圆角衔接。
                    var start = 0
                    while (start < pieces.size) {
                        val sign = pieces[start].third
                        var end = start
                        while (end + 1 < pieces.size && pieces[end + 1].third == sign) end++
                        if (sign != 0) {
                            val area =
                                Path().apply {
                                    moveTo(pieces[start].first.x, baseY)
                                    for (k in start..end) {
                                        lineTo(pieces[k].first.x, pieces[k].first.y)
                                        lineTo(pieces[k].second.x, pieces[k].second.y)
                                    }
                                    lineTo(pieces[end].second.x, baseY)
                                    close()
                                }
                            val fill = tone(sign)
                            drawPath(
                                area,
                                Brush.verticalGradient(
                                    listOf(
                                        fill.copy(alpha = 0.18f),
                                        fill.copy(alpha = 0.02f),
                                    ),
                                    startY = plotTop,
                                    endY = plotBottom,
                                ),
                            )
                        }
                        val line =
                            Path().apply {
                                moveTo(pieces[start].first.x, pieces[start].first.y)
                                for (k in start..end)
                                    lineTo(pieces[k].second.x, pieces[k].second.y)
                            }
                        drawPath(
                            line,
                            tone(sign),
                            style =
                                Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                        )
                        start = end + 1
                    }
                }
                for (i in 1 until coords.size) {
                    val p = coords[i]
                    val v = values[i]
                    val dot =
                        when {
                            v.signum() > 0 -> lineColor
                            v.signum() < 0 -> errorColor
                            else -> neutralColor
                        }
                    drawCircle(surfaceColor, radius = 5.dp.toPx(), center = p)
                    drawCircle(dot, radius = 3.2.dp.toPx(), center = p)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                if (total > recent.size) "第 ${total - recent.size} 场" else "起点",
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
            Text("第 $total 场", fontSize = 11.sp, color = colors.onSurfaceVariant)
        }
    }
}
