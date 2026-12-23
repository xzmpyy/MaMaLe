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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mamale.domain.*

@Composable
fun Record(g: Game, page: Destination, save: Save, back: Action, index: Int = -1, item: Int = -1) {
    val book = LocalBook.current
    val names = book.names(g)
    val old = g.rounds.getOrNull(index)?.entries?.getOrNull(item)?.event
    val insert = old == null && index >= 0
    val kong = old?.let { !it.kind.ends } ?: (page == Destination.KONG || insert)
    val dealer = g.rounds.getOrNull(index)?.dealer ?: g.dealer
    var kind by rememberSaveable { mutableStateOf(old?.kind) }
    var source by rememberSaveable { mutableStateOf(old?.source) }
    var encoded by rememberSaveable {
        mutableStateOf(kotlinx.serialization.json.Json.encodeToString(old?.winners.orEmpty()))
    }
    val winners =
        remember(encoded) {
            kotlinx.serialization.json.Json.decodeFromString<List<Winner>>(encoded)
        }
    fun select(list: List<Winner>) {
        encoded = kotlinx.serialization.json.Json.encodeToString(list)
    }
    var deletion by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val base = g.baseFor(index, item)
    var single by remember { mutableStateOf(false) }
    val k = kind
    val needsSource = k == Kind.OPEN || k == Kind.DISCARD
    val askSource = needsSource || k == Kind.DARK
    val removeWhole = deletion && old?.kind?.ends == true && index != g.rounds.lastIndex
    val check =
        remember(winners, source, k, deletion, g, base, index, item, names) {
            runCatching {
                RecordDraft(k, source, winners).preview(g, index, item, deletion, names, kong)
            }
        }
    val preview = check.getOrNull()
    val action =
        when {
            removeWhole -> "移除整局并重算"
            deletion -> "确认删除记录"
            old != null -> "保存更正"
            insert -> "确认补记"
            kong -> "确认记杠"
            else -> "确认胡牌，结束本局"
        }
    Page(
        when {
            old != null -> "更正第 ${index+1} 局"
            insert -> "补记第 ${index+1} 局"
            else -> page.title
        },
        back,
        right = {
            if (old != null) Link(if (deletion) "返回修改" else "删除记录", true) { deletion = !deletion }
        },
        foot = {
            if (preview == null)
                Note(
                    check
                        .exceptionOrNull()
                        ?.let { if (it is ArithmeticException) "积分超出范围，请检查倍率" else it.message }
                        .orEmpty()
                )
            else
                MainButton(action) {
                    if (old != null) confirm = true else save(book.update(g, preview.next), back)
                }
        },
    ) {
        Note("庄家 ${names[dealer]}   ·   底分 $base" + if (old != null) "（原记录）" else "")
        if (old != null) {
            if (removeWhole) Text("后面已有对局。删除此结果将移除第 ${index+1} 局及该局所有杠分。", color = colors.error)
            else if (deletion && old.kind.ends) Note("本局将重新开始记分，原杠分保留。")
        }
        if (!deletion) {
            if (k != Kind.DRAW) {
                Title(if (kong) "谁杠了？" else "谁胡了？")
                Choices {
                    names.forEachIndexed { i, n ->
                        if (
                            i != source &&
                                (!needsSource ||
                                    source != null ||
                                    winners.isEmpty() ||
                                    winners.any { it.seat == i })
                        ) {
                            val chosen = winners.any { it.seat == i }
                            Choose(n, chosen) {
                                select(
                                    when {
                                        chosen -> winners.filterNot { it.seat == i }
                                        k == Kind.DISCARD && source != null -> winners + Winner(i)
                                        else -> listOf(Winner(i))
                                    }
                                )
                            }
                        }
                    }
                }
            }
            val kinds =
                when {
                    kong -> listOf(Kind.OPEN, Kind.DARK, Kind.EXTRA)
                    old != null -> listOf(Kind.SELF, Kind.DISCARD, Kind.DRAW)
                    else -> listOf(Kind.SELF, Kind.DISCARD)
                }
            if (kinds.isNotEmpty())
                Choices {
                    for (type in kinds) Choose(
                        type.label + (g.rule.factors[type]?.let { " ×$it" } ?: ""),
                        k == type,
                    ) {
                        if (type == Kind.SELF && winners.size > 1) single = true
                        else if (type != k) {
                            kind = type
                            source = null
                            when {
                                type == Kind.DRAW -> select(emptyList())
                                type == Kind.SELF -> select(winners.take(1))
                            }
                        }
                    }
                }
            if (askSource && winners.isNotEmpty()) {
                Title(if (kong) "谁打的？" else "谁点炮？")
                Choices {
                    if (k == Kind.DARK) Choose("自摸四张", source == null) { source = null }
                    names.forEachIndexed { i, n ->
                        if ((source == null || i == source) && winners.none { it.seat == i })
                            Choose(n, source == i) { source = if (source == i) null else i }
                    }
                }
                Note(
                    when {
                        !kong -> "一炮多响时，在上方继续点选其他胡牌者。再次点选点炮者可更换。"
                        k == Kind.DARK && source == null -> "自摸四张，其余三人支付。改点出牌人则由其一人包付。"
                        k == Kind.DARK -> "由${names[source!!]}一人包付。点「自摸四张」改回三家支付。"
                        else -> "再次点选可更换出牌人。"
                    }
                )
            } else if (k == Kind.SELF || k == Kind.EXTRA) Note("其余三人分别支付")
            if (!kong && k != null && k != Kind.DRAW)
                winners.forEach { w ->
                    Panel {
                        Title(names[w.seat] + " 的胡法")
                        g.rule.groups.forEachIndexed { groupIndex, group ->
                            Note(
                                group.name +
                                    (if (group.multi) " · 多选" else " · 单选") +
                                    if (group.required) " · 必选" else ""
                            )
                            Choices {
                                val selected = w.choices[groupIndex].orEmpty()
                                group.options.forEachIndexed { j, opt ->
                                    Choose("${opt.name} ×${opt.times}", j in selected) {
                                        select(
                                            winners.map {
                                                if (it == w) w.choose(g.rule, groupIndex, j) else it
                                            }
                                        )
                                    }
                                }
                                TemporaryChoice(group, w.custom[groupIndex]) { value ->
                                    select(
                                        winners.map {
                                            if (it == w) w.temporary(g.rule, groupIndex, value)
                                            else it
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
        }
        if (preview != null) {
            Title(
                when {
                    old != null -> "更正后累计"
                    insert -> "补记后累计"
                    else -> "核对积分"
                }
            )
            // 「本次」列统一显示这次操作带来的逐人变化（更正前后之差），而非整局总分。
            Scores(g, preview.next.scores, preview.delta, "本次", total = null)

            if (old != null || insert) {
                preview.next.rounds.forEachIndexed { i, r ->
                    val previous = g.rounds.getOrNull(if (removeWhole && i >= index) i + 1 else i)
                    if (previous != null && r.dealer != previous.dealer)
                        Text("第 ${i+1} 局庄家   ${names[previous.dealer]} → ${names[r.dealer]}")
                }
                if (preview.next.dealer != g.dealer) Note("重算后庄家 · " + names[preview.next.dealer])
            }
            // 逐笔转账卡片只在结算页展示；录入与更正以「本次/本局」列核对。
        }
    }
    if (single)
        Confirm(
            "改成自摸？",
            "只保留${names[winners.first().seat]}的胡法，移除其他赢家和点炮者。",
            "改成自摸",
            { single = false },
        ) {
            kind = Kind.SELF
            select(winners.take(1))
            source = null
            single = false
        }
    if (confirm && preview != null && old != null) {
        fun describe(type: Kind?, list: List<Winner>) =
            list.joinToString("、") { names[it.seat] } + type?.label.orEmpty()
        val change =
            if (deletion) (if (removeWhole) "整局及其杠分将被删除。" else "将删除该记录。")
            else describe(old.kind, old.winners) + " → " + describe(k, winners) + "。"
        Confirm(action + "？", change + "本局及后续积分将一并重算。", action, { confirm = false }) {
            save(book.update(g, preview.next), back)
        }
    }
}

@Composable
private fun TemporaryChoice(group: Group, current: Int?, apply: (Int?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Choose(current?.let { "自定义 ×$it" } ?: "自定义", current != null) { open = true }
    if (!open) return
    var input by rememberSaveable { mutableStateOf((current ?: 2).toString()) }
    val value = input.toIntOrNull()?.takeIf { it > 0 && it % 2 == 0 }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(group.name + " · 自定义") },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Field("本次倍率（正偶数）", input, digits = true) { input = it }
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (row in listOf(2, 4, 6, 8, 16, 32, 64, 128).chunked(4)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (n in row) {
                                val selected = value == n
                                Surface(
                                    onClick = { input = n.toString() },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) colors.primary else colors.surface,
                                    border =
                                        BorderStroke(
                                            1.dp,
                                            if (selected) colors.primary else colors.outlineVariant,
                                        ),
                                    selected = selected,
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            "×$n",
                                            fontSize = 15.sp,
                                            color = if (selected) colors.onPrimary else colors.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (current != null)
                    Link("移除自定义") {
                        apply(null)
                        open = false
                    }
            }
        },
        confirmButton = {
            TextButton(
                enabled = value != null,
                onClick = {
                    apply(value)
                    open = false
                },
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton({ open = false }) { Text("取消", color = colors.onSurfaceVariant) }
        },
    )
}
