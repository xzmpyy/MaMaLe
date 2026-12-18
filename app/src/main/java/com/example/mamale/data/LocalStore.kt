package com.example.mamale.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.example.mamale.domain.*
import kotlinx.serialization.json.Json

// Persist versioned aggregates. Closed rounds contain the actual transfers, not just inputs.
class LocalStore(context: Context, name: String? = "mamale.db") :
    SQLiteOpenHelper(context, name, null, 2) {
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
        val rule = Rule.beijing()
        db.execSQL("INSERT INTO rules VALUES(?,?)", arrayOf(rule.id, json.encodeToString(rule)))
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v1→v2：预置北京麻将改为屁胡、一条龙 ×2 入基础牌型。按名称原位改写玩法库行并保留 id，
            // 已删除的玩法不重建；已开场场次读各自的规则快照，不受影响。payload 结构未变。
            val seed = Rule.beijing()
            val targets =
                db.rawQuery("SELECT id,payload FROM rules", null).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            val old = runCatching { json.decodeFromString<Rule>(cursor.getString(1)) }.getOrNull()
                            if (old?.name == seed.name) add(cursor.getString(0))
                        }
                    }
                }
            targets.forEach { id ->
                db.execSQL(
                    "UPDATE rules SET payload=? WHERE id=?",
                    arrayOf(json.encodeToString(seed.copy(id = id)), id)
                )
            }
        }
    }

    private inline fun <reified T> SQLiteDatabase.read(sql: String, vararg args: String): List<T> =
        rawQuery(sql, arrayOf(*args)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(json.decodeFromString<T>(cursor.getString(0)))
            }
        }

    @Synchronized
    fun load(): Ledger =
        writableDatabase.transaction {
            val theme =
                rawQuery("SELECT revision,theme FROM settings", null).use {
                    check(it.moveToFirst())
                    revision = it.getLong(0)
                    it.getInt(1)
                }
            val games =
                read<Game>("SELECT payload FROM games ORDER BY created DESC,rowid DESC").map {
                    it.copy(
                        rounds = read("SELECT payload FROM rounds WHERE game=? ORDER BY seq", it.id)
                    )
                }
            Ledger(
                read("SELECT payload FROM players"),
                read("SELECT payload FROM rules"),
                games,
                theme,
            )
        }

    // Compare-and-swap guards against a stale activity writing after another one.
    @Synchronized
    fun save(old: Ledger, next: Ledger) {
        writableDatabase.transaction {
            compileStatement("UPDATE settings SET theme=?,revision=revision+1 WHERE revision=?")
                .use {
                    it.bindLong(1, next.theme.toLong())
                    it.bindLong(2, revision)
                    check(it.executeUpdateDelete() == 1) { "数据已更新，请重新打开应用" }
                }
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
                val header = json.encodeToString(g.copy(rounds = emptyList()))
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
