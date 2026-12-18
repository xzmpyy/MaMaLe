package com.example.mamale

import com.example.mamale.domain.*
import org.junit.Assert.*
import org.junit.Test

class ScoringTest {
    private val rule = Rule.beijing()
    private val game = Game(seats = listOf("A", "B", "C", "D"), first = 0, rule = rule)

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
        expect(self(closed), -4, 8, -2, -2)
        expect(shot(2, closed), 0, 2, -2, 0)
        expect(shot(0, closed), -4, 4, 0, 0)
        expect(self(win(0, 1, 1)), 24, -8, -8, -8)
        expect(shot(3, win(1, 2, 0, 1)), 0, 16, 0, -16)
        expect(shot(2, win(1, 0, 2, 3)), 0, 4, -4, 0)
        expect(self(win(0, 0, 5)), 12, -4, -4, -4)
    }

    @Test
    fun t08to14() {
        expect(open, -2, 2, 0, 0)
        expect(concealed, -4, 8, -2, -2, cap = 3)
        expect(Event(Kind.EXTRA, 1, listOf(Winner(1))), -2, 4, -1, -1)
        val next = game.start().record(concealed).copy(base = 2).record(self(win(1, 0, 4), 2))
        assertEquals(listOf(-12L, 24L, -6L, -6L), next.scores)
        assertEquals(1, next.dealer)
        val double =
            game.copy(rule = rule.copy(cap = 3)).start().record(shot(3, win(0, 1), win(1, 0, 0)))
        assertEquals(listOf(3L, 2L, 0L, -5L), double.scores)
        assertEquals(0, double.dealer)
        val end = game.start().record(open).record(Event(Kind.EXTRA, 1, listOf(Winner(2)))).finish()
        assertEquals(draw, end.rounds.last().result)
        assertEquals(listOf(-4L, 1L, 4L, -1L), end.scores)
        expect(shot(0, win(1), win(2), win(3)), -6, 2, 2, 2)
    }

    @Test
    fun correctAndCancel() {
        val g = game.start().record(draw).start().record(concealed).copy(base = 3)
        val fixed = g.correct(0, 0, shot(2, win(3)))
        assertEquals(1, fixed.dealer)
        assertEquals(listOf(-4L, 12L, -5L, -3L), fixed.scores)
        assertEquals(listOf(0L, 0L, -1L, 1L), fixed.cancel().scores)
        assertEquals(fixed.cancel().scores, fixed.correct(1, 0, null).scores)
        assertEquals(3, fixed.cancel().base)
        assertThrows(IllegalStateException::class.java) { fixed.finish().start() }
        assertThrows(IllegalArgumentException::class.java) { fixed.correct(0, 0, null) }
        assertEquals(0, fixed.correct(0, 0, null, true).dealer)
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
}
