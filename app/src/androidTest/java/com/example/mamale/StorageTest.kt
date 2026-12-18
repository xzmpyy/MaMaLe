package com.example.mamale

import androidx.test.platform.app.InstrumentationRegistry
import com.example.mamale.data.LocalStore
import com.example.mamale.domain.*
import org.junit.Assert.*
import org.junit.Test

class StorageTest {
    @Test
    fun restoreAndLock() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = "test-${newId()}.db"
        try {
            val live =
                LocalStore(context, db).use { store ->
                    val initial = store.load()
                    val players = (1..4).map { Player(name = "测试$it", avatar = it) }
                    val game =
                        Game(
                            seats = players.map { it.id },
                            first = 0,
                            rule = initial.rules.single(),
                        )

                    val open = initial.copy(players = players).create(game)
                    store.save(initial, open)
                    val played =
                        game.start().record(Event(Kind.DARK, 1, listOf(Winner(1)))).copy(base = 2)
                    val book = open.update(game, played).copy(theme = 2, rules = emptyList())
                    store.save(open, book)
                    book
                }
            val finished =
                LocalStore(context, db).use { store ->
                    val book = store.load()
                    assertEquals(live, book)
                    val g = book.active!!
                    val locked = book.update(g, g.finish())
                    store.save(book, locked)
                    assertTrue(runCatching { store.save(locked, book) }.isFailure)
                    locked
                }
            LocalStore(context, db).use { assertEquals(finished, it.load()) }
        } finally {
            context.deleteDatabase(db)
        }
    }
}
