package com.example.mamale.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.example.mamale.domain.*

@Composable
fun RuleInfo(r: Rule, summary: Boolean = true) {
    var show by rememberSaveable { mutableStateOf(false) }
    val head = "庄家 ×${r.dealer}  ·  " + (r.cap?.let { "胡牌封顶 ×$it" } ?: "不封顶")
    if (summary) Note(head)
    Link(if (show) "收起规则" else "查看规则") { show = !show }
    if (show) {
        if (!summary) Note(head)
        Text(r.factors.entries.joinToString("   ") { it.key.label + " ×" + it.value })
        r.groups.forEach { g ->
            Note(g.name + (if (g.multi) " · 多选" else " · 单选") + if (g.required) " · 必选" else "")
            Text(g.options.joinToString("   ") { it.name + " ×" + it.times })
        }
    }
}

@Composable
fun Rules(edit: (String) -> Unit) {
    val book = LocalBook.current
    Page("玩法", right = { Link("＋ 新建玩法") { edit("") } }) {
        Note(if (book.rules.isEmpty()) "请先新建玩法。" else "修改只影响今后新开的场次。")
        book.rules.forEach { r ->
            Panel {
                Line {
                    Text(r.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Link("编辑规则") { edit(r.id) }
                }
                RuleInfo(r)
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: Int, change: (Int) -> Unit) {
    Field(label, if (value == 0) "" else value.toString(), digits = true) {
        change(it.toIntOrNull() ?: 0)
    }
}

@Composable
fun RuleForm(old: Rule?, save: Save, back: Action, done: Action) {
    val book = LocalBook.current
    var draft by rememberSaveable {
        mutableStateOf(kotlinx.serialization.json.Json.encodeToString(old ?: Rule(name = "")))
    }
    val r = remember(draft) { kotlinx.serialization.json.Json.decodeFromString<Rule>(draft) }
    fun update(rule: Rule) {
        draft = kotlinx.serialization.json.Json.encodeToString(rule)
    }
    var deleting by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    val valid = runCatching { r.validate() }
    Page(
        if (old == null) "新建玩法" else "编辑规则",
        { leave = true },
        foot = {
            if (valid.isFailure) Note(valid.exceptionOrNull()?.message.orEmpty())
            MainButton(if (old == null) "保存玩法" else "保存规则", enabled = valid.isSuccess) {
                save(book.saveRule(r), done)
            }
        },
    ) {
        Field("玩法名称", r.name) { update(r.copy(name = it)) }
        if (old?.presetVersion != null) Note("修改并保存后转为自建玩法，以后不再跟随预置更新。")
        Note("所有倍率均为正整数。改动只用于之后新开的场次。")
        Panel {
            Title("胡牌与庄家")
            for (type in listOf(Kind.SELF, Kind.DISCARD)) {
                NumberField(
                    if (type == Kind.SELF) "自摸 · 三人付" else "点炮 · 一人付",
                    r.factors.getValue(type),
                ) {
                    update(r.copy(factors = r.factors + (type to it)))
                }
            }
            NumberField("庄家参与输赢", r.dealer) { update(r.copy(dealer = it)) }
            Line {
                Text("胡牌封顶", Modifier.weight(1f))
                Switch(r.cap != null, { update(r.copy(cap = if (it) 8 else null)) })
            }
            r.cap?.let { cap -> NumberField("每笔含庄家后最高倍率", cap) { update(r.copy(cap = it)) } }
        }
        Panel {
            Title("杠牌 · 不封顶")
            for (k in listOf(Kind.OPEN, Kind.DARK, Kind.EXTRA)) {
                NumberField(
                    k.label +
                        when (k) {
                            Kind.OPEN -> " · 一人付"
                            Kind.DARK -> " · 自摸三人付，接牌一人付"
                            else -> " · 三人付"
                        },
                    r.factors.getValue(k),
                ) {
                    update(r.copy(factors = r.factors + (k to it)))
                }
            }
        }
        Title("自定义分类")
        r.groups.forEachIndexed { i, group ->
            fun replace(g: Group) =
                update(r.copy(groups = r.groups.toMutableList().apply { set(i, g) }))
            Panel {
                Field("分类名称", group.name) { replace(group.copy(name = it)) }
                Choices {
                    Choose(if (group.multi) "多选" else "单选", group.multi) {
                        replace(group.copy(multi = !group.multi))
                    }
                    Choose(if (group.required) "必选" else "可选", group.required) {
                        replace(group.copy(required = !group.required))
                    }
                }
                group.options.forEachIndexed { j, opt ->
                    fun option(o: Option) =
                        replace(
                            group.copy(options = group.options.toMutableList().apply { set(j, o) })
                        )
                    Line {
                        Field("选项", opt.name, modifier = Modifier.weight(1.5f)) {
                            option(opt.copy(name = it))
                        }
                        Field(
                            "倍率",
                            opt.times.takeIf { it > 0 }?.toString().orEmpty(),
                            Modifier.weight(1f),
                            digits = true,
                        ) {
                            option(opt.copy(times = it.toIntOrNull() ?: 0))
                        }
                        Link("移除", true) {
                            replace(
                                group.copy(options = group.options.filterIndexed { n, _ -> n != j })
                            )
                        }
                    }
                }
                Line {
                    Link("＋ 选项") { replace(group.copy(options = group.options + Option(""))) }
                    Link("移除分类", true) {
                        update(r.copy(groups = r.groups.filterIndexed { n, _ -> n != i }))
                    }
                }
            }
        }
        Link("＋ 新增分类") {
            update(r.copy(groups = r.groups + Group("", false, false, listOf(Option("")))))
        }
        if (old != null) Link("删除玩法", true) { deleting = true }
    }
    if (deleting)
        Confirm("删除玩法？", "已有场次的规则不受影响。", "删除", { deleting = false }) {
            save(book.copy(rules = book.rules.filterNot { it.id == r.id }), back)
        }
    if (leave) Confirm("放弃修改？", "尚未保存规则。", "放弃修改", { leave = false }, back)
}
