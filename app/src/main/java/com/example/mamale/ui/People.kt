package com.example.mamale.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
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
    val who = book.players.find { it.id == selected }
    val close: Action = { selected = "" }
    if (editing) PlayerForm(who, save, { editing = false }) { editing = false }
    if (who != null) {
        val (sessions, hands, wins, points) = book.stats(who.id)
        Page("玩家资料", close, { Link("编辑") { editing = true } }) {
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
            if (book.active?.seats?.contains(who.id) == true) Note("正在参场，结束后才能归档")
            else {
                Link(if (who.archived) "恢复玩家" else "归档玩家") {
                    save(book.savePlayer(who.copy(archived = !who.archived)), close)
                }
                if (sessions == 0) Link("删除玩家", true) { delete = true }
            }
        }
        if (delete)
            Confirm("删除${who.name}？", "删除后无法恢复。", "删除", { delete = false }) {
                save(book.deletePlayer(who.id)) {
                    delete = false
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
        if (people.isNotEmpty())
            Panel {
                people.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { selected = p.id }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Face(p)
                        Text(p.name, Modifier.weight(1f))
                        Note("${(book.participation[p.id] ?: 0)} 场   ›")
                    }
                }
            }
    }
}

@Composable
fun CreateGame(save: Save, back: Action) {
    val book = LocalBook.current
    var seats by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var first by rememberSaveable { mutableStateOf("") }
    var rule by rememberSaveable { mutableStateOf(book.rules.singleOrNull()?.id.orEmpty()) }
    var base by rememberSaveable { mutableStateOf("1") }
    var add by rememberSaveable { mutableStateOf(false) }
    var swap by rememberSaveable { mutableStateOf("") }
    val chosen = book.rules.find { it.id == rule }
    val error =
        when {
            seats.size < 4 -> "还差 ${4-seats.size} 位玩家"
            first !in seats -> "请选择首庄"
            chosen == null -> "请选择规则"
            (base.toIntOrNull() ?: 0) < 1 -> "底分须为正整数"
            else -> ""
        }
    Page(
        "开始一场",
        back,
        foot = {
            if (error.isNotEmpty()) Note(error)
            MainButton("创建场次", enabled = error.isEmpty()) {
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
                Title("逆时针选人")
                Spacer(Modifier.weight(1f))
                Note("${seats.size} / 4")
            }
            Note("从任意一人开始，依次选择。点头像可换座或移除。")
            Line {
                for (i in 0..3) {
                    val id = seats.getOrNull(i)
                    Column(
                        Modifier.weight(1f)
                            .clickable(enabled = id != null) { swap = id.orEmpty() }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (id != null) {
                            Face(book.player(id), 44)
                            Text(book.player(id).name)
                        } else
                            Box(
                                Modifier.size(44.dp).background(colors.secondaryContainer, corners),
                                Alignment.Center,
                            ) {
                                Text("${i+1}")
                            }
                    }
                }
            }
            if (seats.size < 4) {
                Choices {
                    book.players
                        .filter { !it.archived && it.id !in seats }
                        .sortedByDescending { (book.participation[it.id] ?: 0) }
                        .forEach { p -> Choose(p.name, false) { seats = ArrayList(seats + p.id) } }
                }
                Link("＋ 新增玩家") { add = true }
            } else {
                Title("谁先坐庄？")
                Choices {
                    seats.forEach { id -> Choose(book.player(id).name, id == first) { first = id } }
                }
            }
        }
        Panel {
            Title("本场规则")
            Choices { book.rules.forEach { r -> Choose(r.name, rule == r.id) { rule = r.id } } }
            chosen?.let { RuleInfo(it) }
            Field("底分", base, digits = true) { base = it }
        }
        Note("本场固定四人。记录只存在本机，卸载或清除数据会丢失。")
    }
    if (add)
        PlayerForm(null, save, { add = false }) {
            seats = ArrayList(seats + it.id)
            add = false
        }
    if (swap.isNotEmpty() && swap in seats)
        AlertDialog(
            { swap = "" },
            title = { Text("与${book.player(swap).name}交换座次") },
            text = {
                Choices {
                    seats
                        .filter { it != swap }
                        .forEach { id ->
                            Choose(book.player(id).name, false) {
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
                    seats = ArrayList(seats - swap)
                    swap = ""
                }
            },
            dismissButton = { Link("返回") { swap = "" } },
        )
}
