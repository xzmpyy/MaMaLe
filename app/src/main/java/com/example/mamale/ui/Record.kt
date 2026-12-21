package com.example.mamale.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.mamale.domain.*

private data class Preview(val next: Game, val entry: Entry?)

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
    // 补记杠按该局已录的底分计算；普通记杠用当前底分。
    val base = old?.base ?: g.rounds.getOrNull(index)?.entries?.lastOrNull()?.event?.base ?: g.base
    var single by remember { mutableStateOf(false) }
    val k = kind
    val needsSource = k == Kind.OPEN || k == Kind.DISCARD
    val askSource = needsSource || k == Kind.DARK
    val removeWhole = deletion && old?.kind?.ends == true && index != g.rounds.lastIndex
    val check =
        remember(winners, source, k, deletion, g) {
            runCatching {
                if (deletion) Preview(g.correct(index, item, null, removeWhole), null)
                else {
                    if (k != Kind.DRAW)
                        require(winners.isNotEmpty()) { if (kong) "请选择杠牌者" else "请选择胡牌者" }
                    require(k != null) { if (kong) "请选择杠牌方式" else "请选择自摸或点炮" }
                    if (needsSource) require(source != null) { "请选择出牌人" }
                    if (k.ends && k != Kind.DRAW)
                        winners.forEach { w ->
                            g.rule.groups.forEachIndexed { i, group ->
                                require(!group.required || !w.choices[i].isNullOrEmpty()) {
                                    "${names[w.seat]}还没选${group.name}"
                                }
                            }
                        }
                    val event = Event(k, base, winners, source)
                    val next =
                        when {
                            old != null -> g.correct(index, item, event)
                            insert -> g.add(index, event)
                            else -> g.record(event)
                        }
                    Preview(
                        next,
                        when {
                            old != null -> next.rounds[index].entries[item]
                            insert -> next.rounds[index].entries.last()
                            else -> next.rounds.last().entries.last()
                        },
                    )
                }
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
                MainButton(action, enabled = preview != null) {
                    if (old != null) confirm = true else save(book.update(g, preview!!.next), back)
                }
        },
    ) {
        Note("庄家 ${names[dealer]}   ·   底分 $base" + if (old != null) "（原记录）" else "")
        if (old != null) {
            if (removeWhole)
                Text("后面已有对局。删除此结果将移除第 ${index+1} 局及该局所有杠分。也可返回修改，在同赢家的更正中调整。", color = colors.error)
            else if (deletion && old.kind.ends) Note("本局将重新开始记分，原杠分保留。")
        }
        if (!deletion) {
            if (k != Kind.DRAW) {
                Title(if (kong) "谁杠了？" else "谁胡了？")
                if (old != null && !kong) {
                    Text(winners.joinToString("、") { names[it.seat] }, fontWeight = FontWeight.Medium)
                    if (k == Kind.DISCARD) {
                        Note("已录赢家不可移除，可补记一炮多响的其他胡牌者，再次点选可撤回。")
                        Choices {
                            names.forEachIndexed { i, n ->
                                val added = winners.firstOrNull { it.seat == i }
                                when {
                                    added != null && old.winners.none { it.seat == i } ->
                                        Choose(n, true) { select(winners.filterNot { it.seat == i }) }
                                    added == null && i != source ->
                                        Choose(n, false) { select(winners + Winner(i)) }
                                }
                            }
                        }
                    } else Note("赢家不可更改，可调整自摸/点炮、点炮者与胡法。")
                } else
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
                    old?.kind == Kind.DRAW -> emptyList()
                    else -> listOf(Kind.SELF, Kind.DISCARD)
                }
            if (kinds.isNotEmpty())
                Choices {
                    for (type in kinds) Choose(
                        type.label + (g.rule.factors[type]?.let { " ×$it" } ?: ""),
                        k == type,
                    ) {
                        if (type == Kind.SELF && winners.size > 1 && old == null) single = true
                        else if (type != k) {
                            kind = type
                            source = null
                            when {
                                type == Kind.DRAW -> select(emptyList())
                                // 更正锁定赢家，已选赢家保持不动
                                old == null -> select(winners.take(1))
                            }
                        }
                    }
                }
            if (old?.kind == Kind.DRAW && !deletion)
                Note("流局没有可改项，可在右上角删除本条。")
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
            } else if (k != null && k != Kind.DARK && k != Kind.DRAW) Note("其余三人分别支付")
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
                                        val set =
                                            if (j in selected) selected - j
                                            else if (group.multi) selected + j else setOf(j)
                                        val updated =
                                            w.copy(choices = w.choices + (groupIndex to set))
                                        select(
                                            winners.map { if (it.seat == w.seat) updated else it }
                                        )
                                    }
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
            Scores(
                g,
                preview.next.scores,
                preview.next.scores.mapIndexed { i, v -> v - g.scores[i] },
                "本次",
                total = null,
            )
            // 只有删除整局或补录赢家会改变庄家，出现变化时明确提示后续重算。
            if (old != null || insert) {
                preview.next.rounds.forEachIndexed { i, r ->
                    val previous = g.rounds.getOrNull(if (removeWhole && i >= index) i + 1 else i)
                    if (previous != null && r.dealer != previous.dealer)
                        Text("第 ${i+1} 局庄家   ${names[previous.dealer]} → ${names[r.dealer]}")
                }
                if (preview.next.dealer != g.dealer)
                    Note("重算后庄家 · " + names[preview.next.dealer])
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
    if (confirm && preview != null)
        Confirm(action + "？", "本局及后续积分将一并重算。", action, { confirm = false }) {
            save(book.update(g, preview.next), back)
        }
}
