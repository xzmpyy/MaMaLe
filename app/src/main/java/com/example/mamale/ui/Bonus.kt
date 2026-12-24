package com.example.mamale.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import com.example.mamale.domain.*

internal fun Bonus.describe(names: List<String>) =
    from.joinToString("、") { names[it] } +
        "  →  " +
        to.joinToString("、") { names[it] } +
        "   " +
        amount +
        " 分/笔"

private fun Int.seatMask(): List<Int> = (0..3).filter { this and (1 shl it) != 0 }

@Composable
fun BonusPage(g: Game, save: Save, back: Action) {
    val book = LocalBook.current
    val names = book.names(g)
    val round = g.current ?: return
    var payers by rememberSaveable { mutableIntStateOf(0) }
    var receivers by rememberSaveable { mutableIntStateOf(0) }
    var amount by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableIntStateOf(-1) }
    var deleting by remember { mutableStateOf(-1) }

    fun clearForm() {
        payers = 0
        receivers = 0
        amount = ""
        editing = -1
    }

    val parsed = amount.toLongOrNull()
    val check =
        remember(payers, receivers, parsed, editing, g) {
            runCatching {
                require(payers != 0) { "请选择付分的人" }
                require(receivers != 0) { "请选择收分的人" }
                require(parsed != null && parsed > 0) { "请输入正整数分数" }
                val bonus = Bonus(payers.seatMask(), receivers.seatMask(), parsed)
                val next = if (editing >= 0) g.updateBonus(editing, bonus) else g.addBonus(bonus)
                next to next.scores.mapIndexed { i, v -> Math.subtractExact(v, g.scores[i]) }
            }
        }
    val preview = check.getOrNull()

    Page(
        "彩头",
        back,
        foot = {
            if (preview == null)
                Note(
                    check.exceptionOrNull()?.let {
                        if (it is ArithmeticException) "积分超出范围，请检查分数" else it.message
                    }.orEmpty()
                )
            else
                MainButton(if (editing >= 0) "保存更正" else "确认记录") {
                    val next = preview.first
                    save(book.update(g, next)) { clearForm() }
                }
        },
    ) {
        Note("第 ${g.rounds.size} 局 · ${names[round.dealer]}坐庄")
        if (round.bonuses.isNotEmpty()) {
            Title("本局已记录")
            Panel {
                round.bonuses.forEachIndexed { i, bonus ->
                    if (i > 0) HorizontalDivider(color = colors.outlineVariant)
                    Line {
                        Text(bonus.describe(names), Modifier.weight(1f))
                        if (editing != i) Link("更正") {
                            payers = bonus.from.fold(0) { m, s -> m or (1 shl s) }
                            receivers = bonus.to.fold(0) { m, s -> m or (1 shl s) }
                            amount = bonus.amount.toString()
                            editing = i
                        }
                        DimLink("删除") { deleting = i }
                    }
                }
            }
        }
        Title(if (editing >= 0) "更正第 ${editing + 1} 条" else "记录彩头")
        Panel {
            Note("谁付？可多选")
            Choices {
                names.forEachIndexed { i, n ->
                    Choose(n, payers and (1 shl i) != 0) {
                        val bit = 1 shl i
                        if (payers and bit != 0) payers = payers and bit.inv()
                        else {
                            payers = payers or bit
                            receivers = receivers and bit.inv()
                        }
                    }
                }
            }
            Note("谁收？可多选")
            Choices {
                names.forEachIndexed { i, n ->
                    Choose(n, receivers and (1 shl i) != 0) {
                        val bit = 1 shl i
                        if (receivers and bit != 0) receivers = receivers and bit.inv()
                        else {
                            receivers = receivers or bit
                            payers = payers and bit.inv()
                        }
                    }
                }
            }
            Field("每位付给每位收款人的分数", amount, digits = true) { amount = it }
            if (editing >= 0) Link("取消更正") { clearForm() }
        }
        if (preview != null) {
            Title("本次得失")
            Scores(g, preview.first.scores, preview.second, "本次", total = null)
        }
    }
    if (deleting in round.bonuses.indices) {
        val index = deleting
        Confirm(
            "删除这条彩头？",
            round.bonuses[index].describe(names) + "。删除后不计分。",
            "删除",
            { deleting = -1 },
        ) {
            deleting = -1
            save(book.update(g, g.removeBonus(index))) {
                when {
                    editing == index -> clearForm()
                    editing > index -> editing -= 1
                }
            }
        }
    }
}
