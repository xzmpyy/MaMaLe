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
