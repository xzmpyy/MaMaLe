package com.example.mamale.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.mamale.R
import com.example.mamale.domain.*

@Composable
fun Board(game: Game?, save: Save, nav: (Destination) -> Unit) {
    val book = LocalBook.current
    var dialog by rememberSaveable { mutableStateOf("") }
    val close: Action = { dialog = "" }
    val active = game?.current != null
    Page(
        if (game == null) "麻麻乐" else if (active) "第 ${game.rounds.size} 局" else "等待开局",
        right = {
            Link("主题") { dialog = "主题" }
            if (game != null) {
                if (active) Link("取消本局") { dialog = "取消" } else Link("删除本场") { dialog = "删除" }
            }
        },
        foot = {
            if (game != null) {
                if (active)
                    Line {
                        OutlinedButton(
                            { nav(Destination.KONG) },
                            Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = corners,
                        ) {
                            Text("记杠")
                        }
                        MainButton("胡牌", Modifier.weight(1.3f)) { nav(Destination.WIN) }
                        Link("流局") { dialog = "流局" }
                    }
                else
                    Line {
                        OutlinedButton(
                            { nav(Destination.SETTLE) },
                            Modifier.weight(1f).heightIn(min = 50.dp),
                            shape = corners,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text("结算本场", fontSize = 13.sp)
                        }
                        MainButton("开始第 ${game.rounds.size + 1} 局", Modifier.weight(4f)) {
                            save(book.update(game, game.start())) {}
                        }
                    }
            }
        },
    ) {
        if (game == null) {
            Spacer(Modifier.height(20.dp))
            Panel {
                Box(
                    Modifier.fillMaxWidth()
                        .background(colors.secondaryContainer, corners)
                        .padding(vertical = 32.dp),
                    Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in listOf(1, 3, 4, 5)) Image(
                            painterResource(avatars[i - 1]),
                            null,
                            Modifier.size(54.dp),
                        )
                    }
                }
                Title("今天和谁一起打？")
                Note(if (book.rules.isEmpty()) "先建一种玩法，就能开始记分。" else "选好四位玩家，排好座次，就能开场。")
                if (book.rules.isEmpty()) MainButton("新建玩法") { nav(Destination.FIRST_RULE) }
                else MainButton("开始一场") { nav(Destination.SETUP) }
            }
            book.games.firstOrNull()?.let {
                Note("上场 · ${it.created.stamp()}    ${it.handCount} 局")
            }
        } else {
            val names = book.names(game)
            val last = game.rounds.lastOrNull()
            val reason =
                when {
                    active -> "坐庄"
                    last == null -> "首庄"
                    last.result?.kind == Kind.DRAW -> "流局连庄"
                    last.dealer == game.dealer -> "连庄"
                    else -> "接庄"
                }
            Line {
                Glyph(R.drawable.ic_mml_dealer)
                Text(
                    names[game.dealer] + " " + reason,
                    Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                )
                if (active) Note("底分 ${game.baseFor()}")
                else Link("底分 ${game.base} · 修改") { dialog = "底分" }
            }
            Scores(game, game.scores, last?.scores, if (active) "本局" else "上局", game.dealer)
            if (!active)
                Line {
                    Note(game.rule.name)
                    Spacer(Modifier.weight(1f))
                    Link("全部明细") { nav(Destination.DETAILS) }
                }
            val entry = last?.entries?.lastOrNull()
            if (entry != null) {
                Surface(color = colors.secondaryContainer, shape = corners) {
                    Text(
                        "最近  ·  " + entry.event.describe(names),
                        Modifier.fillMaxWidth().padding(14.dp),
                    )
                }
            }
        }
    }
    if (dialog == "主题")
        AlertDialog(
            close,
            title = { Text("外观主题") },
            text = {
                Column {
                    listOf("跟随系统", "浅色", "深色").forEachIndexed { i, t ->
                        Line {
                            RadioButton(book.theme == i, { save(book.copy(theme = i), close) })
                            Link(t) { save(book.copy(theme = i), close) }
                        }
                    }
                }
            },
            confirmButton = { Link("返回", click = close) },
        )
    if (game == null) return
    val count = game.current?.entries?.size ?: 0
    when (dialog) {
        "流局" ->
            Confirm("本局流局？", "保留 $count 次杠，庄家继续坐庄。", "确认流局", close) {
                save(book.update(game, game.record(Event(Kind.DRAW, game.baseFor()))), close)
            }
        "取消" ->
            Confirm("取消本局？", "撤回本局 $count 次杠，不计局数，庄家不变。", "撤回本局", close) {
                save(book.update(game, game.cancel()), close)
            }
        "删除" ->
            Confirm(
                "永久删除本场？",
                "${game.created.stamp()}\n${book.names(game).joinToString("、")}\n共 ${game.rounds.size} 局，${game.rounds.sumOf { it.entries.size }} 条记录。删除后无法恢复。",
                "删除本场",
                close,
            ) {
                save(book.update(game, null), close)
            }
        "底分" -> {
            var base by rememberSaveable { mutableStateOf(game.base.toString()) }
            AlertDialog(
                close,
                title = { Text("修改底分") },
                text = {
                    Column {
                        Field("底分", base, digits = true) { base = it }
                        Note("从下一局开始生效，开局后底分锁定。")
                    }
                },
                confirmButton = {
                    Button(
                        { save(book.update(game, game.changeBase(base.toInt())), close) },
                        enabled = (base.toIntOrNull() ?: 0) > 0,
                    ) {
                        Text("保存")
                    }
                },
                dismissButton = { Link("取消", click = close) },
            )
        }
    }
}

fun Event.describe(names: List<String>) =
    listOfNotNull(
            source?.let { names[it] + if (kind == Kind.DISCARD) "点炮" else "出牌" },
            winners.takeIf { it.isNotEmpty() }?.joinToString("、") { names[it.seat] },
            if (kind == Kind.DISCARD) "胡牌" else kind.label,
        )
        .joinToString("  ")

// 四人得失标签：底色低透明度、文字全饱和，正分松烟绿、负分陶土红、零用雾青。
@Composable
private fun ScoreTag(name: String, value: Long) {
    val (bg, fg) =
        when {
            value > 0 -> colors.primary.copy(alpha = 0.14f) to colors.primary
            value < 0 -> colors.error.copy(alpha = 0.14f) to colors.error
            else -> colors.secondaryContainer to colors.onSurface
        }
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            name + " " + value.signed(),
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
fun History(show: (Game) -> Unit) {
    val book = LocalBook.current
    Page("历史") {
        val past = book.games.filter { it.closed != null }
        if (past.isEmpty()) Note("结算后的场次会保存在这里。")
        var limit by rememberSaveable { mutableIntStateOf(30) }
        past.take(limit).forEach { g ->
            Surface({ show(g) }, shape = corners, color = colors.surface) {
                Column(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Title(g.created.stamp())
                    Choices { book.names(g).forEachIndexed { i, n -> ScoreTag(n, g.scores[i]) } }
                    Note("${g.rule.name}  ·  ${g.handCount} 局  ·  查看结算 ›")
                }
            }
        }
        if (limit < past.size) Link("加载更多") { limit += 30 }
    }
}

@Composable
fun Summary(g: Game, back: Action, details: Action, finish: ((Game) -> Unit)? = null) {
    val result = remember(g) { if (g.closed == null) g.finish() else g }
    Page(
        if (finish == null) "已结算" else "核对结算",
        back,
        foot = {
            if (finish != null) {
                MainButton("确认结算并锁定") { finish(result.copy(closed = System.currentTimeMillis())) }
            }
        },
    ) {
        g.current?.let {
            Text("第 ${g.handCount} 局将按流局结束，保留 ${it.entries.size} 次杠。", color = colors.error)
        }
        Note("${g.created.stamp()} 开场  ·  共 ${g.handCount} 局")
        Scores(g, g.scores, total = "最终积分")
        Panel {
            Title("结算方案  ·  ${result.settlement.size} 笔")
            if (result.settlement.isEmpty()) Note("无需转账")
            Transfers(g, result.settlement)
        }
        if (finish == null) {
            SessionTrend(g)
            g.closed?.let { Note(it.stamp() + " 结算") }
            Panel {
                Title("本场玩法 · " + g.rule.name)
                RuleInfo(g.rule, summary = false)
            }
            OutlinedButton(
                details,
                Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = corners,
            ) {
                Text("逐局明细")
            }
        }
    }
}

// 本场积分变化：四人各一色，只画折线不打点，横轴为逐局推进（不限局数），含 0 分线。
@Composable
private fun SessionTrend(g: Game) {
    if (g.rounds.isEmpty()) return
    val names = LocalBook.current.names(g)
    val series =
        remember(g) {
            val sums = LongArray(4)
            val lines = List(4) { mutableListOf(0L) }
            for (r in g.rounds) {
                for (i in 0..3) {
                    sums[i] = Math.addExact(sums[i], r.scores[i])
                    lines[i] += sums[i]
                }
            }
            lines.map { it.toList() }
        }
    val all = series.flatten()
    val low = minOf(0L, all.min())
    val high = maxOf(0L, all.max())
    val flat = low == high
    val minF = if (flat) -1f else low.toFloat()
    val maxF = if (flat) 1f else high.toFloat()
    val span = maxF - minF
    val rounds = g.rounds.size
    val summary =
        "本场积分变化，共 $rounds 局：" +
            names.indices.joinToString("，") { names[it] + " " + series[it].last().signed() }
    val lines = seriesColors
    Panel {
        Title("积分变化")
        Note("每局结束后的累计净分")
        Row(
            Modifier.fillMaxWidth().height(150.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.width(40.dp).fillMaxHeight().padding(vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(high.signed(), fontSize = 11.sp, color = colors.onSurfaceVariant)
                Text(low.signed(), fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.width(6.dp))
            val gridColor = colors.outlineVariant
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
                fun xAt(i: Int) = startX + plotWidth * i / rounds
                fun yAt(v: Float) = plotTop + (maxF - v) / span * plotHeight
                drawLine(
                    gridColor,
                    Offset(startX, yAt(0f)),
                    Offset(endX, yAt(0f)),
                    1.dp.toPx(),
                    pathEffect =
                        PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                )
                for (seat in 0..3) {
                    val path = Path()
                    series[seat].forEachIndexed { i, v ->
                        val x = xAt(i)
                        val y = yAt(v.toFloat())
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path,
                        lines[seat],
                        style =
                            Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("开局", fontSize = 11.sp, color = colors.onSurfaceVariant)
            Text("第 $rounds 局", fontSize = 11.sp, color = colors.onSurfaceVariant)
        }
        Choices {
            names.forEachIndexed { i, n ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.width(14.dp).height(3.dp).background(lines[i], RoundedCornerShape(50)))
                    Text(n, fontSize = 13.sp, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun Details(
    g: Game,
    back: Action,
    edit: ((Int, Int) -> Unit)? = null,
    insert: ((Int) -> Unit)? = null,
) {
    val names = LocalBook.current.names(g)
    Page("逐局明细", back) {
        if (g.rounds.isEmpty()) Note("尚未开局")
        for (i in g.rounds.indices.reversed()) key(i) {
            val r = g.rounds[i]
            val base = g.baseFor(i)
            val mixed = r.entries.any { it.event.base != base }
            var expanded by rememberSaveable { mutableStateOf(false) }
            Panel {
                Line {
                    Text(
                        "第 ${i+1} 局 · ${names[r.dealer]}坐庄 · 底分 $base",
                        Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                    )
                    Link(if (expanded) "收起" else "展开") { expanded = !expanded }
                }
                Note(r.result?.describe(names) ?: "进行中")
                Choices { names.forEachIndexed { i, n -> ScoreTag(n, r.scores[i]) } }
                if (expanded) {
                    r.entries.forEachIndexed { j, entry ->
                        HorizontalDivider()
                        Line {
                            Text(entry.event.describe(names), Modifier.weight(1f))
                            if (edit != null) Link("更正") { edit(i, j) }
                        }
                        if (mixed) Note("原底分 ${entry.event.base}")
                        entry.event.winners.forEach { w ->
                            w.custom.forEach { (group, times) ->
                                Note(
                                    names[w.seat] +
                                        " · " +
                                        g.rule.groups[group].name +
                                        " · 自定义 ×" +
                                        times
                                )
                            }
                        }
                    }
                    if (insert != null) {
                        HorizontalDivider()
                        Line { Link("＋ 补记杠") { insert(i) } }
                    }
                }
            }
        }
    }
}
