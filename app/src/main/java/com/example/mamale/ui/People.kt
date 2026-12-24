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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.mamale.R
import com.example.mamale.domain.*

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
    val reset = LocalReset.current
    val trigger = old == null && (player.name == "重置" || player.name == "reset")
    var confirming by remember { mutableStateOf(false) }
    if (confirming && trigger) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("清空全部数据并重置？") },
            text = {
                Text(
                    "将永久删除本机的 ${book.players.size} 位玩家（含归档）、${book.games.size} 场牌局（含进行中和已结算）、全部积分记录和自定义玩法。\n\n仅保留默认北京麻将，主题恢复为跟随系统。此操作无法撤销。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        close()
                        reset()
                    }
                ) {
                    Text("清空并重置", color = colors.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("取消") } },
        )
        return
    }
    val check = runCatching { book.savePlayer(player) }
    AlertDialog(
        close,
        title = { Text(if (old == null) "新增玩家" else "编辑玩家") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("昵称", name) { name = it }
                if (!trigger && name.isNotEmpty() && check.isFailure)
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
            Button(
                { if (trigger) confirming = true else save(check.getOrThrow()) { done(player) } },
                enabled = trigger || check.isSuccess,
            ) {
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
                            if (who.archived)
                                save(book.savePlayer(who.copy(archived = false)), close)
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
            val trend = remember(book, who.id) { book.progression(who.id) }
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
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
    val canCreate = count == 4 && first in seats && chosen != null && (base.toIntOrNull() ?: 0) > 0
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
