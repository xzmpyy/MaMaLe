package com.example.mamale

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Test

// Run only on a fresh test emulator. Uses the real activity, ViewModel and SQLite store.
class OfflineFlowTest {
    @get:org.junit.Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun wait(label: String) {
        ui.waitUntil(8000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(label: String, scroll: Boolean = false) {
        wait(label)
        val node = ui.onNodeWithText(label)
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    @Test
    fun firstTableAndMultiWin() {
        tap("开始一场")
        for (name in listOf("小林", "阿文", "老王", "豆豆")) {
            tap("＋ 新增玩家", true)
            ui.onNodeWithText("昵称").performTextInput(name)
            tap("保存")
            ui.waitUntil(8000) { ui.onAllNodesWithText("保存").fetchSemanticsNodes().isEmpty() }
            wait(name)
        }
        ui.onAllNodesWithText("小林")[1].performClick()
        tap("创建场次")
        tap("开始第 1 局")
        tap("记杠")
        tap("阿文")
        tap("暗杠 ×2")
        tap("确认记杠")
        wait("最近  ·  阿文  暗杠")
        ui.activityRule.scenario.recreate()
        wait("底分 1")
        ui.onNodeWithText("底分 1 · 修改").assertDoesNotExist()
        tap("胡牌")
        tap("阿文")
        tap("点炮 ×1")
        tap("豆豆")
        ui.onAllNodesWithText("老王")[0].performClick()
        ui.onAllNodesWithText("屁胡 ×1")[0].performScrollTo().performClick()
        ui.onAllNodesWithText("七小对 ×2")[1].performScrollTo().performClick()
        tap("确认胡牌，结束本局")
        wait("开始第 2 局")
        wait("+9")
        tap("底分 1 · 修改", true)
        ui.onNodeWithText("底分").performTextReplacement("2")
        tap("保存")
        wait("底分 2 · 修改")
        tap("全部明细", true)
        tap("展开", true)
        tap("＋ 补记杠", true)
        wait("庄家 小林   ·   底分 1")
        tap("阿文")
        tap("补杠 ×1")
        tap("确认补记")
        wait("第 1 局 · 小林坐庄 · 底分 1")
        tap("‹ 返回")
        wait("底分 2 · 修改")
        wait("+13")
        tap("结算本场")
        tap("确认结算并锁定")
        wait("开始一场")
        tap("历史")
        ui.onNodeWithText("查看结算", substring = true).performClick()
        wait("已结算")
        tap("逐局明细", true)
        wait("第 1 局 · 小林坐庄 · 底分 1")
        tap("展开", true)
        wait("阿文  暗杠")
        wait("豆豆点炮  阿文、老王  胡牌")
    }
}
