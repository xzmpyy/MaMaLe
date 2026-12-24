package com.example.mamale.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.example.mamale.domain.*
import kotlinx.serialization.json.Json

// Persist versioned aggregates. Closed rounds contain the actual transfers, not just inputs.
class LocalStore(context: Context, name: String? = "mamale.db") :
    SQLiteOpenHelper(context, name, null, 4) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    private var revision = -1L

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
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
        db.insertPreset()
    }

    private fun SQLiteDatabase.insertPreset(): Rule {
        val rule = Rule.beijing()
        execSQL("INSERT INTO rules VALUES(?,?)", arrayOf(rule.id, json.encodeToString(rule)))
        return rule
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..3 && newVersion == 4)
        val old = db.read<Rule>("SELECT payload FROM rules")
        Presets.upgrade(old, oldVersion)
            .filterNot { it in old }
            .forEach {
                db.execSQL(
                    "UPDATE rules SET payload=? WHERE id=?",
                    arrayOf(json.encodeToString(it), it.id),
                )
            }
        if (oldVersion == 3) return
        // Backfill from stored transfers, never recompute historical results with new rules.
        db.read<Game>("SELECT payload FROM games WHERE closed IS NOT NULL").forEach { header ->
            val compact = header.copy(rounds = db.rounds(header.id)).compact()
            db.execSQL(
                "UPDATE games SET payload=? WHERE id=?",
                arrayOf(json.encodeToString(compact), header.id),
            )
        }
    }

    private fun SQLiteDatabase.rounds(id: String) =
        read<Round>("SELECT payload FROM rounds WHERE game=? ORDER BY seq", id)

    @Synchronized
    fun details(game: Game): Game {
        if (game.summary == null) return game
        return game.copy(rounds = readableDatabase.rounds(game.id), summary = null).also {
            check(it.compact() == game) { "场次明细与汇总不一致" }
        }
    }

    private inline fun <reified T> SQLiteDatabase.read(sql: String, vararg args: String): List<T> =
        rawQuery(sql, arrayOf(*args)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(json.decodeFromString<T>(cursor.getString(0)))
            }
        }

    @Synchronized
    fun load(compact: Boolean = false): Ledger =
        writableDatabase.transaction {
            val theme =
                rawQuery("SELECT revision,theme FROM settings", null).use {
                    check(it.moveToFirst())
                    revision = it.getLong(0)
                    it.getInt(1)
                }
            val games =
                read<Game>("SELECT payload FROM games ORDER BY created DESC,rowid DESC").map {
                    if (compact && it.summary != null) it
                    else it.copy(rounds = rounds(it.id), summary = null)
                }
            Ledger(
                read("SELECT payload FROM players"),
                read("SELECT payload FROM rules"),
                games,
                theme,
            )
        }

    private fun SQLiteDatabase.advanceRevision(theme: Int) {
        compileStatement("UPDATE settings SET theme=?,revision=revision+1 WHERE revision=?").use {
            it.bindLong(1, theme.toLong())
            it.bindLong(2, revision)
            check(it.executeUpdateDelete() == 1) { "数据已更新，请重新打开应用" }
        }
    }

    @Synchronized
    fun reset(): Ledger {
        val fresh =
            writableDatabase.transaction {
                advanceRevision(0)
                // 座次和逐局记录由外键级联删除。
                delete("games", null, null)
                delete("players", null, null)
                delete("rules", null, null)
                Ledger(emptyList(), listOf(insertPreset()), emptyList())
            }
        revision++
        return fresh
    }

    // Compare-and-swap guards against a stale activity writing after another one.
    @Synchronized
    fun save(old: Ledger, next: Ledger) {
        writableDatabase.transaction {
            advanceRevision(next.theme)
            val previous = old.games.associateBy { it.id }
            val updated = next.games.associateBy { it.id }
            previous.forEach { (id, game) ->
                if (game.closed != null) check(updated[id] == game) { "不能改动已结算的场次" }
                if (id !in updated) delete("games", "id=?", arrayOf(id))
            }
            for (player in old.players) if (next.players.none { it.id == player.id })
                delete("players", "id=?", arrayOf(player.id))
            for (p in next.players - old.players.toSet()) {
                execSQL(
                    """INSERT INTO players VALUES(?,?,?) ON CONFLICT(id) DO UPDATE SET
                    name=excluded.name,payload=excluded.payload""",
                    arrayOf(p.id, p.name, json.encodeToString(p)),
                )
            }
            if (next.rules != old.rules) {
                delete("rules", null, null)
                for (r in next.rules) {
                    r.validate()
                    execSQL("INSERT INTO rules VALUES(?,?)", arrayOf(r.id, json.encodeToString(r)))
                }
            }
            for (g in next.games) {
                val before = previous[g.id]
                if (g == before) continue
                val header = json.encodeToString(g.compact().copy(rounds = emptyList()))
                if (before == null) {
                    execSQL(
                        "INSERT INTO games VALUES(?,?,?,?)",
                        arrayOf<Any?>(g.id, g.created, g.closed, header),
                    )
                    g.seats.forEachIndexed { i, id ->
                        execSQL("INSERT INTO seats VALUES(?,?,?)", arrayOf<Any>(g.id, id, i))
                    }
                } else {
                    check(
                        g.seats == before.seats && g.rule == before.rule && g.first == before.first
                    )
                    execSQL(
                        "UPDATE games SET closed=?,payload=? WHERE id=?",
                        arrayOf<Any?>(g.closed, header, g.id),
                    )
                }
                g.rounds.forEachIndexed { i, round ->
                    if (round != before?.rounds?.getOrNull(i)) {
                        execSQL(
                            "INSERT OR REPLACE INTO rounds VALUES(?,?,?)",
                            arrayOf<Any>(g.id, i, json.encodeToString(round)),
                        )
                    }
                }
                delete("rounds", "game=? AND seq>=?", arrayOf(g.id, g.rounds.size.toString()))
            }
        }
        revision++
    }
}
