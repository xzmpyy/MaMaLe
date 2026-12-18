package com.example.mamale

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mamale.data.LocalStore
import com.example.mamale.domain.*
import kotlinx.serialization.json.Json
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

    // 手工按 v1 结构建旧库样本，user_version 置 1，具体数据由调用方填充。
    private fun v1Database(context: Context, name: String, json: Json, fill: (SQLiteDatabase) -> Unit) {
        context.getDatabasePath(name).parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            db.execSQL("CREATE TABLE settings(revision INTEGER NOT NULL, theme INTEGER NOT NULL)")
            db.execSQL("INSERT INTO settings VALUES(0,0)")
            db.execSQL(
                "CREATE TABLE players(id TEXT PRIMARY KEY, name TEXT UNIQUE NOT NULL, payload TEXT NOT NULL)"
            )
            db.execSQL("CREATE TABLE rules(id TEXT PRIMARY KEY, payload TEXT NOT NULL)")
            db.execSQL(
                "CREATE TABLE games(id TEXT PRIMARY KEY, created INTEGER NOT NULL, closed INTEGER, payload TEXT NOT NULL)"
            )
            db.execSQL("CREATE UNIQUE INDEX one_active ON games((1)) WHERE closed IS NULL")
            db.execSQL(
                """CREATE TABLE seats(game TEXT REFERENCES games ON DELETE CASCADE,
                player TEXT REFERENCES players, seat INTEGER CHECK(seat BETWEEN 0 AND 3),
                PRIMARY KEY(game,seat), UNIQUE(game,player))"""
            )
            db.execSQL(
                """CREATE TABLE rounds(game TEXT REFERENCES games ON DELETE CASCADE,
                seq INTEGER NOT NULL, payload TEXT NOT NULL, PRIMARY KEY(game,seq))"""
            )
            fill(db)
            db.version = 1
        }
    }

    @Test
    fun migrateV1RewritesPresetAndKeepsData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val db = "migrate-${newId()}.db"
        try {
            val player = Player(name = "旧玩家", avatar = 3)
            val legacy =
                Rule(
                    name = "北京麻将",
                    groups =
                        listOf(
                            Group(
                                "基础牌型",
                                false,
                                true,
                                listOf(Option("平胡"), Option("七小对", 2), Option("豪华七小对", 4)),
                            ),
                            Group(
                                "附加番型",
                                true,
                                false,
                                listOf("门清", "无混儿", "一条龙", "清一色", "杠开", "天胡").map {
                                    Option(it, 2)
                                },
                            ),
                        ),
                )
            v1Database(context, db, json) {
                it.execSQL(
                    "INSERT INTO players VALUES(?,?)",
                    arrayOf(player.id, player.name, json.encodeToString(player))
                )
                it.execSQL(
                    "INSERT INTO rules VALUES(?,?)",
                    arrayOf(legacy.id, json.encodeToString(legacy))
                )
            }
            LocalStore(context, db).use { store ->
                val book = store.load()
                assertEquals("旧玩家", book.players.single().name)
                val rule = book.rules.single()
                assertEquals(legacy.id, rule.id)
                assertEquals(
                    listOf("屁胡" to 1, "一条龙" to 2, "七小对" to 2, "豪华七小对" to 4),
                    rule.groups[0].options.map { it.name to it.times }
                )
                assertEquals(
                    listOf("门清", "无混儿", "清一色", "杠开", "天胡"),
                    rule.groups[1].options.map { it.name }
                )
            }
        } finally {
            context.deleteDatabase(db)
        }
    }

    @Test
    fun migrateV1KeepsDeletedRulesEmpty() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val db = "migrate-empty-${newId()}.db"
        try {
            v1Database(context, db, json) {} // 玩法库已被用户删空，迁移后不重新生成预置玩法
            LocalStore(context, db).use { assertTrue(it.load().rules.isEmpty()) }
        } finally {
            context.deleteDatabase(db)
        }
    }
}
