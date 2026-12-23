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
}
