package com.example.mamale

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.mamale.domain.*
import com.example.mamale.ui.*
import org.junit.*

class WorkflowTest {
    @get:org.junit.Rule val ui = createComposeRule()

    private fun tap(label: String) {
        ui.onNodeWithText(label).performScrollTo().performClick()
    }

    @Test
    fun play() {
        val players =
            listOf("甲", "乙", "丙", "丁").mapIndexed { i, n -> Player(name = n, avatar = i + 1) }
        var book by
            mutableStateOf(
                Ledger(players, listOf(com.example.mamale.domain.Rule.beijing()), emptyList())
            )
        ui.setContent {
            MaterialTheme(colorScheme = light) {
                CompositionLocalProvider(LocalBook provides book) {
                    Workspace(book) { new, done ->
                        book = new
                        done()
                    }
                }
            }
        }
        tap("开始一场")
        players.forEach { tap(it.name) }
        ui.onAllNodesWithText("甲")[1].performClick()
        ui.onNodeWithText("创建场次").performClick()
        ui.onNodeWithText("开始第 1 局").performClick()
        ui.onNodeWithText("记杠").performClick()
        tap("乙")
        tap("暗杠 ×2")
        ui.onNodeWithText("确认记杠").performClick()
        ui.waitForIdle()
        Assert.assertEquals(8L, book.active!!.scores[1])
        ui.onNodeWithText("胡牌").performClick()
        tap("乙")
        tap("自摸 ×2")
        ui.onAllNodesWithText("自定义")[0].performScrollTo().performClick()
        ui.onNodeWithText("×6").performClick()
        ui.onNodeWithText("确定").performClick()
        ui.onNodeWithText("自定义 ×6").assertExists()
        tap("屁胡 ×1")
        tap("杠开 ×2")
        ui.onNodeWithText("确认胡牌，结束本局").performClick()
        ui.onNodeWithText("结算本场").performClick()
        ui.onNodeWithText("核对结算").assertExists()
        ui.onNodeWithText("逐局明细").assertDoesNotExist()
        ui.onNodeWithText("查看规则").assertDoesNotExist()
        ui.onNodeWithText("结算后无法修改、删除或重开。").assertDoesNotExist()
        ui.onNodeWithText("确认结算并锁定").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("已结算").assertDoesNotExist()
        ui.onNodeWithText("开始一场").assertExists()
        Assert.assertNull(book.active)
        Assert.assertEquals(24L, book.games.single().scores[1])
        ui.onNodeWithText("玩家").performClick()
        ui.waitForIdle()
        ui.onAllNodesWithText("累计净分").assertCountEquals(4)
        ui.onAllNodesWithText("胡牌率 100.0%", substring = true).assertCountEquals(1)
        ui.onNodeWithText("+24").assertExists()
        ui.onNodeWithText("乙").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("积分走势").assertExists()
    }

    @Test
    fun trendWindowAndArchiveConfirm() {
        val players =
            listOf("甲", "乙", "丙", "丁").mapIndexed { i, n -> Player(name = n, avatar = i + 1) }
        val rule = com.example.mamale.domain.Rule.beijing()
        val table = Game(seats = players.map { it.id }, first = 0, rule = rule)
        val games =
            (1..12).map { i ->
                table
                    .start()
                    .record(
                        Event(Kind.DISCARD, 1, listOf(Winner(1, mapOf(0 to setOf(0)))), source = 2)
                    )
                    .finish()
                    .copy(id = newId(), created = i.toLong())
            }
        var book by mutableStateOf(Ledger(players, listOf(rule), games))
        ui.setContent {
            MaterialTheme(colorScheme = light) {
                CompositionLocalProvider(LocalBook provides book) {
                    Workspace(book) { new, done ->
                        book = new
                        done()
                    }
                }
            }
        }
        ui.onNodeWithText("玩家").performClick()
        ui.onNodeWithText("乙").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("积分走势").assertExists()
        ui.onNodeWithText("按已结算场次逐场累计 · 显示最近 10 场").assertExists()
        ui.onNodeWithText("第 2 场").assertExists()
        ui.onNodeWithText("第 12 场").assertExists()
        ui.onNodeWithText("+12").assertExists()
        ui.onNodeWithText("最高", substring = true).assertDoesNotExist()
        ui.onNodeWithText("最低", substring = true).assertDoesNotExist()
        ui.onNodeWithContentDescription("显示最近 10 场", substring = true).assertExists()
        ui.onNodeWithText("归档玩家").performClick()
        ui.waitForIdle()
        ui.onNodeWithText("归档乙？").assertExists()
        Assert.assertFalse(book.players.first { it.name == "乙" }.archived)
        ui.onNodeWithText("归档").performClick()
        ui.waitForIdle()
        Assert.assertTrue(book.players.first { it.name == "乙" }.archived)
    }

    @Test
    fun settledDetailsShowSessionTrend() {
        val players =
            listOf("甲", "乙", "丙", "丁").mapIndexed { i, n -> Player(name = n, avatar = i + 1) }
        val rule = com.example.mamale.domain.Rule.beijing()
        val table = Game(seats = players.map { it.id }, first = 0, rule = rule)
        val closed =
            table
                .start()
                .record(Event(Kind.DISCARD, 1, listOf(Winner(1, mapOf(0 to setOf(0)))), source = 2))
                .start()
                .record(Event(Kind.SELF, 1, listOf(Winner(2, mapOf(0 to setOf(0))))))
                .start()
                .record(Event(Kind.DRAW, 1))
                .finish()
        var book by mutableStateOf(Ledger(players, listOf(rule), listOf(closed)))
        var loads = 0
        ui.setContent {
            MaterialTheme(colorScheme = light) {
                CompositionLocalProvider(LocalBook provides book) {
                    Workspace(
                        book,
                        loadDetails = {
                            loads++
                            it
                        },
                    ) { new, done ->
                        book = new
                        done()
                    }
                }
            }
        }
        ui.onNodeWithText("历史").performClick()
        ui.onNodeWithText("查看结算", substring = true).performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText("积分变化").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription("本场积分变化", substring = true).assertExists()
        ui.onNodeWithText("第 3 局").assertExists()
        ui.onNodeWithText("最高", substring = true).assertDoesNotExist()
        ui.onNodeWithText("最低", substring = true).assertDoesNotExist()
        val focus = ui.onNode(hasText("甲") and hasClickAction())
        focus.performScrollTo().performClick().assertIsSelected()
        focus.performClick().assertIsNotSelected()
        ui.onNodeWithText("逐局明细").performScrollTo().performClick()
        ui.onAllNodesWithText("展开").assertCountEquals(3)
        ui.onNodeWithText("‹ 返回").performClick()
        ui.waitForIdle()
        Assert.assertEquals(1, loads)
    }

    @Test
    fun allDrawsNeedNoTransfers() {
        val players = listOf("甲", "乙", "丙", "丁").map { Player(name = it, avatar = 1) }
        val g =
            Game(
                    seats = players.map { it.id },
                    first = 0,
                    rule = com.example.mamale.domain.Rule.beijing(),
                )
                .start()
                .finish()
        val book = Ledger(players, listOf(g.rule), listOf(g))
        ui.setContent {
            MaterialTheme(colorScheme = dark) {
                CompositionLocalProvider(LocalBook provides book) { Summary(g, {}, {}) }
            }
        }
        ui.onAllNodesWithText("无需转账", substring = true).assertCountEquals(1)
        ui.onNodeWithText("共 0 笔").assertExists()
    }
}
