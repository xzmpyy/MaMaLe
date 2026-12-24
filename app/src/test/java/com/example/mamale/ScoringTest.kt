package com.example.mamale

import com.example.mamale.domain.*
import org.junit.Assert.*
import org.junit.Test

class ScoringTest {
    private val rule = Rule.beijing()
    private val game = Game(seats = listOf("A", "B", "C", "D"), first = 0, rule = rule)

    // 基础牌型索引：屁胡0、一条龙1、七小对2、豪华七小对3；附加番型索引：门清0、无混儿1、清一色2、杠开3、天胡4
    private fun win(i: Int, shape: Int = 0, vararg extras: Int) =
        Winner(i, mapOf(0 to setOf(shape), 1 to extras.toSet()))

    private fun self(w: Winner, base: Int = 1) = Event(Kind.SELF, base, listOf(w))

    private fun shot(source: Int, vararg winners: Winner) =
        Event(Kind.DISCARD, 1, winners.toList(), source)

    private val concealed = Event(Kind.DARK, 1, listOf(Winner(1)))
    private val open = Event(Kind.OPEN, 1, listOf(Winner(1)), 0)
    private val draw = Event(Kind.DRAW, 1)

    private fun expect(event: Event, vararg expected: Long, cap: Int? = null) {
        assertEquals(expected.toList(), score(rule.copy(cap = cap), 0, event).delta)
    }

    @Test
    fun t01to07() {
        val closed = win(1, 0, 0)
        expect(self(closed), -8, 16, -4, -4)
        expect(shot(2, closed), 0, 2, -2, 0)
        expect(shot(0, closed), -4, 4, 0, 0)
        expect(self(win(0, 2, 1)), 48, -16, -16, -16)
        expect(shot(3, win(1, 3, 0, 1)), 0, 16, 0, -16)
        expect(shot(2, win(1, 1, 2)), 0, 4, -4, 0) // T06 一条龙（基础）+ 清一色
        expect(self(win(0, 0, 4)), 24, -8, -8, -8)
    }

    @Test
    fun t08to14() {
        expect(open, -2, 2, 0, 0)
        expect(concealed, -4, 8, -2, -2, cap = 3)
        expect(Event(Kind.EXTRA, 1, listOf(Winner(1))), -2, 4, -1, -1)
        val next =
            game
                .changeBase(2)
                .start()
                .record(concealed.copy(base = 2))
                .record(self(win(1, 0, 3), 2))
        assertEquals(listOf(-24L, 48L, -12L, -12L), next.scores)
        assertEquals(1, next.dealer)
        val double =
            game.copy(rule = rule.copy(cap = 3)).start().record(shot(3, win(0, 2), win(1, 0, 0)))
        assertEquals(listOf(3L, 2L, 0L, -5L), double.scores)
        assertEquals(0, double.dealer)
        val end = game.start().record(open).record(Event(Kind.EXTRA, 1, listOf(Winner(2)))).finish()
        assertEquals(draw, end.rounds.last().result)
        assertEquals(listOf(-4L, 1L, 4L, -1L), end.scores)
        expect(Event(Kind.DARK, 1, listOf(Winner(1)), 2), 0, 2, -2, 0) // T15 接丙打出的牌暗杠，丙包付
        expect(Event(Kind.DARK, 1, listOf(Winner(1)), 0), -4, 4, 0, 0) // T16 接甲（庄）打出的牌，庄家倍率生效
        expect(shot(0, win(1), win(2), win(3)), -6, 2, 2, 2)
    }

    @Test
    fun correctAndCancel() {
        // 首局乙胡丙点炮屁胡（丙→乙 1）；次局乙暗杠，暗杠仍按记录时的底分 1 结算。
        val g = game.start().record(shot(2, win(1))).start().record(concealed)
        assertEquals(listOf(-4L, 13L, -5L, -4L), g.scores)
        // 更正首局：点炮者改甲、乙补选门清，次局庄家与暗杠不变。
        val fixed = g.correct(0, 0, shot(0, win(1, 0, 0)))
        assertEquals(1, fixed.dealer)
        assertEquals(listOf(-8L, 16L, -4L, -4L), fixed.scores)
        assertEquals(listOf(-4L, 12L, -5L, -3L), g.correct(0, 0, shot(2, win(3))).scores)
        assertEquals(listOf(-4L, 4L, 0L, 0L), fixed.cancel().scores)
        assertEquals(fixed.cancel().scores, fixed.correct(1, 0, null).scores)
        assertEquals(1, fixed.cancel().base)
        assertThrows(IllegalStateException::class.java) { fixed.finish().start() }
        assertThrows(IllegalArgumentException::class.java) { fixed.correct(0, 0, null) }
        assertEquals(0, fixed.correct(0, 0, null, true).dealer)
    }

    @Test
    fun insertKongAndAddWinners() {
        // 复用同局面：首局乙胡丙点炮（丙→乙 1），次局乙暗杠进行中。
        val g = game.start().record(shot(2, win(1))).start().record(concealed)
        assertEquals(listOf(-4L, 13L, -5L, -4L), g.scores)
        // 补记乙暗杠到首局终局之前，按该局已录底分 1 计分；杠不改变庄家，次局原样。
        val added = g.add(0, concealed)
        assertEquals(1, added.dealer)
        assertEquals(listOf(-8L, 21L, -7L, -6L), added.scores)
        assertThrows(IllegalArgumentException::class.java) { g.add(0, self(win(1))) }
        // 补记一炮双响：原赢家乙保持首位，补录甲（庄家）为第二赢家，连庄随之改变。
        val more = g.correct(0, 0, shot(2, win(1), win(0)))
        assertEquals(0, more.dealer)
        assertEquals(listOf(-2L, 9L, -5L, -2L), more.scores)
        // 更换赢家仍被拒绝。
        assertThrows(IllegalArgumentException::class.java) { g.correct(0, 0, shot(2, win(2))) }
    }

    @Test
    fun bonusBelongsToCurrentRound() {
        // 多人付出、多人收到，每人付给每位收款人同样分数。
        val bonus = Bonus(listOf(0, 1), listOf(2, 3), 5)
        assertEquals(4, bonus.payments().size)
        assertEquals(listOf(-10L, -10L, 10L, 10L), bonus.delta())

        val g = game.start().record(open).addBonus(bonus)
        assertEquals(listOf(-12L, -8L, 10L, 10L), g.scores)
        assertEquals(listOf(-12L, -8L, 10L, 10L), g.rounds.last().scores)
        assertEquals(0, g.dealer)

        // 更正与删除只影响当前局得分。
        val edited = g.updateBonus(0, Bonus(listOf(2), listOf(3), 3))
        assertEquals(listOf(-2L, 2L, -3L, 3L), edited.scores)
        assertEquals(listOf(-2L, 2L, 0L, 0L), g.removeBonus(0).scores)

        // 取消本局一并撤回，流局保留；更正本局事件时彩头保留。
        assertEquals(listOf(0L, 0L, 0L, 0L), g.cancel().scores)
        val drawn = g.record(draw)
        assertEquals(listOf(-12L, -8L, 10L, 10L), drawn.scores)
        assertEquals(listOf(bonus), drawn.rounds.single().bonuses)
        val corrected = g.correct(0, 0, concealed)
        assertEquals(listOf(bonus), corrected.rounds.single().bonuses)
        assertEquals(listOf(-14L, -2L, 8L, 8L), corrected.scores)

        // 非法输入与无当前局、已结算场次均拒绝。
        for (bad in
            listOf(
                Bonus(emptyList(), listOf(1), 5),
                Bonus(listOf(0), emptyList(), 5),
                Bonus(listOf(0), listOf(0), 5),
                Bonus(listOf(0, 0), listOf(1), 5),
                Bonus(listOf(0), listOf(4), 5),
                Bonus(listOf(0), listOf(1), 0),
                Bonus(listOf(0), listOf(1), -3),
            )) {
            assertThrows(IllegalArgumentException::class.java) { game.start().addBonus(bad) }
        }
        assertThrows(IllegalStateException::class.java) { game.addBonus(bonus) }
        assertThrows(IllegalStateException::class.java) { g.finish().addBonus(bonus) }
        assertThrows(IllegalArgumentException::class.java) { g.updateBonus(1, bonus) }
        assertThrows(IllegalArgumentException::class.java) { g.removeBonus(1) }
        assertThrows(ArithmeticException::class.java) {
            game.start().addBonus(Bonus(listOf(0, 1), listOf(2, 3), Long.MAX_VALUE))
        }
    }

    @Test
    fun invalidInputs() {
        for (event in
            listOf(
                self(Winner(1)),
                shot(1, win(1)),
                shot(1, win(2), win(2)),
                self(win(5)),
                self(win(1, 9)),
                Event(Kind.OPEN, 1, listOf(Winner(0))),
                Event(Kind.DARK, 1, listOf(Winner(1)), 4),
                Event(Kind.DARK, 1, listOf(Winner(1)), 1),
                Event(Kind.EXTRA, 1, listOf(Winner(1)), 2),
            )) {
            assertThrows(IllegalArgumentException::class.java) { game.start().record(event) }
        }
        val over =
            rule.copy(dealer = Int.MAX_VALUE, factors = rule.factors + (Kind.SELF to Int.MAX_VALUE))
        assertThrows(ArithmeticException::class.java) { score(over, 0, self(win(1, 2), 10)) }
        assertEquals(-30L, score(over.copy(cap = 3), 0, self(win(1, 2), 10)).delta[0])
    }

    @Test
    fun optimalSettlementForSmallTables() {
        for (a in -6L..6L) for (b in -6L..6L) for (c in -6L..6L) {
            val net = listOf(a, b, c, -a - b - c)
            val moves = settle(net)
            assertEquals(net, totals(moves))
            val active = net.filter { it != 0L }
            val matched = active.size == 4 && active.any { -it in active }
            assertEquals(if (matched) 2 else maxOf(0, active.size - 1), moves.size)
        }
    }

    @Test
    fun temporaryFactorsAndCaps() {
        val custom = win(1, 0, 0).temporary(rule, 0, 6).temporary(rule, 1, 2)
        expect(shot(3, custom, win(2)), 0, 24, 1, -25)
        expect(self(custom), -96, 192, -48, -48)
        expect(self(custom), -5, 15, -5, -5, cap = 5)
        expect(shot(3, custom.choose(rule, 0, 0).temporary(rule, 1, null)), 0, 2, 0, -2)
        for (w in
            listOf(
                win(1).copy(custom = mapOf(0 to 2)),
                Winner(1, custom = mapOf(0 to 3)),
                Winner(1, custom = mapOf(0 to 0)),
                win(1).copy(custom = mapOf(2 to 2)),
            )) {
            assertThrows(IllegalArgumentException::class.java) { score(rule, 0, self(w)) }
        }
    }

    @Test
    fun correctionAndInsert() {
        val g = game.start().record(shot(2, win(1), win(0))).start().record(concealed)
        val one = g.correct(0, 0, shot(2, win(1)))
        assertEquals(listOf(-4L, 13L, -5L, -4L), one.scores)
        val changed = one.correct(0, 0, draw)
        assertEquals(0, changed.dealer)
        assertEquals(listOf(-4L, 8L, -2L, -2L), changed.scores)
        assertEquals(one, changed.correct(0, 0, shot(2, win(1))))
        val added =
            RecordDraft(Kind.DARK, null, listOf(Winner(1)))
                .preview(one.cancel().changeBase(5), 0, -1, false, game.seats, true)
        assertEquals(listOf(-4L, 8L, -2L, -2L), added.delta)
        assertEquals(5, added.next.base)
        assertEquals(listOf(1, 1), added.next.rounds.first().entries.map { it.event.base })
    }

    @Test
    fun baseSurvivesReopeningAndLegacyCorrections() {
        val first = game.start().record(draw).changeBase(2)
        assertThrows(IllegalArgumentException::class.java) {
            first.add(0, concealed.copy(base = 2))
        }
        val reopened = first.correct(0, 0, null)
        assertThrows(IllegalStateException::class.java) { reopened.changeBase(3) }
        assertThrows(IllegalArgumentException::class.java) { reopened.record(draw.copy(base = 2)) }
        assertEquals(1, reopened.finish().rounds.single().result!!.base)
        assertEquals(2, reopened.record(draw).start().baseFor())

        val legacy =
            Round(0, listOf(score(rule, 0, concealed), score(rule, 0, draw.copy(base = 3))))
        val old = game.copy(rounds = listOf(legacy), base = 5)
        assertEquals(1, old.baseFor(0, 0))
        assertEquals(3, old.baseFor(0))
        val resumed = old.correct(0, 1, null)
        assertEquals(3, resumed.baseFor())
        assertEquals(1, resumed.rounds.single().entries.single().event.base)
        assertEquals(listOf(-4L, 8L, -2L, -2L), resumed.scores)
    }

    @Test
    fun previewRejectsOverflow() {
        val r = rule.copy(dealer = 1, factors = rule.factors + (Kind.DISCARD to Int.MAX_VALUE))
        val g =
            game
                .copy(rule = r, base = Int.MAX_VALUE)
                .start()
                .record(Event(Kind.DISCARD, Int.MAX_VALUE, listOf(win(1, 1)), 2))
        assertThrows(ArithmeticException::class.java) {
            RecordDraft(Kind.DISCARD, 1, listOf(win(2, 1))).preview(g, 0, 0, false, g.seats, false)
        }
    }

    @Test
    fun presetOrigin() {
        val book = Ledger(emptyList(), listOf(rule), emptyList())
        assertSame(book, book.saveRule(rule))
        val edited = book.saveRule(rule.copy(dealer = 3))
        assertNull(edited.rules.single().presetVersion)
        assertNull(edited.saveRule(rule).rules.single().presetVersion)
        for (v in 1..2) {
            val initial = Presets.legacy(v, rule.id)
            val others =
                listOf(
                    initial.copy(cap = 8),
                    initial.copy(dealer = 3),
                    initial.copy(name = "我的玩法"),
                    initial.copy(groups = initial.groups.reversed()),
                )
            assertEquals(others, Presets.upgrade(others, v))
            val duplicates = listOf(initial, initial.copy(id = newId()))
            assertEquals(duplicates, Presets.upgrade(duplicates, v))
        }
    }
}
