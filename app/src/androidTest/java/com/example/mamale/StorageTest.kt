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
                        game.changeBase(2).start().record(Event(Kind.DARK, 2, listOf(Winner(1))))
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

    // 手工按 v1 结构建旧库样本，user_version 由样本指定，具体数据由调用方填充。
    private fun legacyDatabase(
        context: Context,
        name: String,
        version: Int = 1,
        fill: (SQLiteDatabase) -> Unit,
    ) {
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
            db.version = version
        }
    }

    @Test
    fun migrateV1RewritesPresetAndKeepsData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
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
                                listOf("门清", "无混儿", "一条龙", "清一色", "杠开", "天胡").map { Option(it, 2) },
                            ),
                        ),
                )
            legacyDatabase(context, db) {
                it.execSQL(
                    "INSERT INTO players VALUES(?,?,?)",
                    arrayOf(player.id, player.name, json.encodeToString(player)),
                )
                it.execSQL(
                    "INSERT INTO rules VALUES(?,?)",
                    arrayOf(legacy.id, json.encodeToString(legacy)),
                )
            }
            LocalStore(context, db).use { store ->
                val book = store.load()
                assertEquals("旧玩家", book.players.single().name)
                val rule = book.rules.single()
                assertEquals(legacy.id, rule.id)
                assertEquals(
                    listOf("屁胡" to 1, "一条龙" to 2, "七小对" to 2, "豪华七小对" to 4),
                    rule.groups[0].options.map { it.name to it.times },
                )
                assertEquals(
                    listOf("门清", "无混儿", "清一色", "杠开", "天胡", "明杠", "暗杠"),
                    rule.groups[1].options.map { it.name },
                )
            }
        } finally {
            context.deleteDatabase(db)
        }
    }

    @Test
    fun migrateV1KeepsDeletedRulesEmpty() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
        val db = "migrate-empty-${newId()}.db"
        try {
            legacyDatabase(context, db) {} // 玩法库已被用户删空，迁移后不重新生成预置玩法
            LocalStore(context, db).use { assertTrue(it.load().rules.isEmpty()) }
        } finally {
            context.deleteDatabase(db)
        }
    }

    @Test
    fun upgradePreservesEditedRulesAndBothSnapshots() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (version in 1..2) {
            val name = "upgrade-" + newId() + ".db"
            val legacy = Presets.legacy(version, newId())
            val changed = legacy.copy(id = newId(), dealer = 3, cap = 8)
            val players = (1..4).map { Player(name = "测试$it", avatar = it) }
            val original =
                Game(seats = players.map { it.id }, first = 0, rule = legacy, created = 2)
                    .start()
                    .record(Event(Kind.SELF, 1, listOf(Winner(1, mapOf(0 to setOf(0))))))
            // 旧版序列化的局中没有 base 字段，场次底分已经在局间改过。
            val live =
                original.copy(base = 2, rounds = original.rounds.map { it.copy(base = null) })
            val past = live.copy(id = newId(), created = 1).finish()
            try {
                legacyDatabase(context, name, version) { db ->
                    for (rule in listOf(legacy, changed)) db.execSQL(
                        "INSERT INTO rules VALUES(?,?)",
                        arrayOf(rule.id, Json.encodeToString(rule)),
                    )
                    for (p in players) db.execSQL(
                        "INSERT INTO players VALUES(?,?,?)",
                        arrayOf(p.id, p.name, Json.encodeToString(p)),
                    )
                    for (g in listOf(live, past)) {
                        db.execSQL(
                            "INSERT INTO games VALUES(?,?,?,?)",
                            arrayOf<Any?>(
                                g.id,
                                g.created,
                                g.closed,
                                Json.encodeToString(g.copy(rounds = emptyList())),
                            ),
                        )
                        g.seats.forEachIndexed { i, id ->
                            db.execSQL("INSERT INTO seats VALUES(?,?,?)", arrayOf<Any>(g.id, id, i))
                        }
                        db.execSQL(
                            "INSERT INTO rounds VALUES(?,0,?)",
                            arrayOf(g.id, Json.encodeToString(g.rounds.single())),
                        )
                    }
                }
                LocalStore(context, name).use { store ->
                    val book = store.load(compact = true)
                    assertEquals(changed, book.rules.single { it.id == changed.id })
                    val upgraded = book.rules.single { it.id == legacy.id }
                    assertEquals(Rule.beijing().copy(id = legacy.id), upgraded)
                    assertEquals(live, book.active)
                    assertEquals(1, book.active!!.baseFor(0))
                    assertEquals(past.compact(), book.games.last())
                    assertEquals(past, store.details(book.games.last()))
                    assertEquals(listOf(-2L, 4L, -1L, -1L), past.scores)
                    assertEquals(4.toBigInteger(), book.stats(players[1].id).points)
                    val event = Event(Kind.SELF, 2, listOf(Winner(1, custom = mapOf(0 to 6))))
                    val next =
                        book
                            .saveRule(upgraded.copy(dealer = 3))
                            .saveRule(upgraded)
                            .update(live, live.start().record(event))
                    store.save(book, next)
                }
                LocalStore(context, name).use { store ->
                    val book = store.load()
                    assertNull(book.rules.single { it.id == legacy.id }.presetVersion)
                    assertEquals(1, book.active!!.baseFor(0))
                    assertEquals(2, book.active!!.baseFor(1))
                    assertEquals(6, book.active!!.rounds.last().result!!.winners.single().custom[0])
                    assertEquals(past, book.games.last())
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }

    @Test
    fun upgradeTaggedPresetOnly() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "upgrade-" + newId() + ".db"
        val current = Rule.beijing()
        val previous =
            current.copy(
                presetVersion = 3,
                groups =
                    current.groups.map {
                        if (it.multi) it.copy(options = it.options.dropLast(2)) else it
                    },
            )
        val custom = previous.copy(id = newId(), presetVersion = null)
        try {
            legacyDatabase(context, name, 3) { db ->
                for (rule in listOf(previous, custom)) db.execSQL(
                    "INSERT INTO rules VALUES(?,?)",
                    arrayOf(rule.id, Json.encodeToString(rule)),
                )
            }
            LocalStore(context, name).use {
                assertEquals(setOf(current, custom), it.load().rules.toSet())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun resetIsAtomicAndRestoresDefaults() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "reset-" + newId() + ".db"
        try {
            val fresh =
                LocalStore(context, name).use { store ->
                    val initial = store.load()
                    val players =
                        (1..5).map { Player(name = "测试$it", avatar = it, archived = it == 5) }
                    val custom = Rule(name = "测试玩法")
                    val g =
                        Game(seats = players.take(4).map { it.id }, first = 0, rule = custom)
                            .start()
                            .record(Event(Kind.DARK, 1, listOf(Winner(1))))
                    val next =
                        Ledger(
                            players,
                            listOf(custom),
                            listOf(g, g.copy(id = newId(), created = g.created - 1).finish()),
                            2,
                        )
                    LocalStore(context, name).use { stale ->
                        stale.load()
                        store.save(initial, next)
                        assertTrue(runCatching { stale.reset() }.isFailure)
                    }
                    val db = store.writableDatabase
                    db.execSQL(
                        "CREATE TEMP TRIGGER reject_reset BEFORE INSERT ON rules BEGIN SELECT RAISE(ABORT,'test'); END"
                    )
                    assertTrue(runCatching { store.reset() }.isFailure)
                    assertEquals(next, store.load())
                    db.execSQL("DROP TRIGGER reject_reset")
                    val cleared = store.reset()
                    assertEquals(
                        Ledger(
                            emptyList(),
                            listOf(Rule.beijing().copy(id = cleared.rules.single().id)),
                            emptyList(),
                        ),
                        cleared,
                    )
                    for (table in listOf("rounds", "seats", "games", "players")) {
                        db.rawQuery("SELECT count(*) FROM $table", null).use {
                            assertTrue(it.moveToFirst())
                            assertEquals(0, it.getInt(0))
                        }
                    }
                    cleared
                }
            LocalStore(context, name).use { assertEquals(fresh, it.load()) }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
