package com.example.mamale

import com.example.mamale.domain.*
import org.junit.Assert.*
import org.junit.Test

class LedgerTest {
    private val people = listOf("甲", "乙", "丙", "丁").map { Player(name = it, avatar = 1) }
    private val rule = Rule.beijing()
    private val empty = Ledger(people, listOf(rule), emptyList())
    private val table = Game(seats = people.map { it.id }, first = 0, rule = rule)
    private val active = empty.create(table)

    @Test
    fun protectPlayers() {
        val who = people.first()
        assertThrows(IllegalArgumentException::class.java) { active.deletePlayer(who.id) }
        assertThrows(IllegalArgumentException::class.java) {
            active.savePlayer(who.copy(archived = true))
        }
        assertThrows(IllegalStateException::class.java) { active.create(table.copy(id = newId())) }
        val removed = active.update(table, null)
        val archived = removed.savePlayer(who.copy(archived = true))
        assertThrows(IllegalArgumentException::class.java) {
            archived.savePlayer(Player(name = " 甲 ", avatar = 2))
        }
        assertThrows(IllegalArgumentException::class.java) { archived.create(table) }
        assertEquals(3, removed.deletePlayer(who.id).players.size)
    }

    @Test
    fun progressionAccumulatesSettledGamesInCreatedOrder() {
        val who = people.first()
        val one =
            table.start()
                .record(Event(Kind.SELF, 1, listOf(Winner(0, mapOf(0 to setOf(0))))))
                .finish()
                .copy(id = newId(), created = 10)
        val two =
            table.start()
                .record(Event(Kind.DISCARD, 1, listOf(Winner(1, mapOf(0 to setOf(0)))), source = 0))
                .finish()
                .copy(id = newId(), created = 30)
        val three =
            table.start()
                .record(Event(Kind.DRAW, 1))
                .finish()
                .copy(id = newId(), created = 20)
        val open = table.copy(id = newId(), created = 40)
        val book = Ledger(people, listOf(rule), listOf(open, two, one, three))
        var total = 0L
        val expected =
            listOf(one, three, two).map {
                total += it.scores[0]
                total.toBigInteger()
            }
        assertEquals(expected, book.progression(who.id))
        assertTrue(book.progression(who.id).size == 3)
        assertEquals(emptyList<java.math.BigInteger>(), book.copy(games = listOf(open)).progression(who.id))
    }

    @Test
    fun onlySettledGamesCount() {
        val win = Event(Kind.DISCARD, 1, listOf(0, 1).map { Winner(it, mapOf(0 to setOf(0))) }, 3)
        val played = table.start().record(win).start().record(Event(Kind.DRAW, 1))
        val open = active.update(table, played)
        val who = people.first()
        assertEquals(0, open.stats(who.id).sessions)
        val closed =
            open.update(played, played.finish()).savePlayer(who.copy(name = "新昵称", avatar = 30))
        assertEquals(PlayerStats(1, 2, 1, 2.toBigInteger()), closed.stats(who.id))
        assertEquals(1, closed.stats(people[1].id).wins)
        assertEquals(0, closed.stats(people[2].id).wins)
        assertThrows(IllegalArgumentException::class.java) { closed.deletePlayer(who.id) }
    }
}
