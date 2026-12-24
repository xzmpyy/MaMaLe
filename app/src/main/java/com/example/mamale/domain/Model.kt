package com.example.mamale.domain

import java.util.UUID
import kotlinx.serialization.Serializable

fun newId() = UUID.randomUUID().toString()

@Serializable
data class Player(
    val id: String = newId(),
    val name: String,
    val avatar: Int,
    val archived: Boolean = false,
)

@Serializable data class Option(val name: String, val times: Int = 1)

@Serializable
data class Group(
    val name: String,
    val multi: Boolean,
    val required: Boolean,
    val options: List<Option>,
)

enum class Kind(val label: String, val ends: Boolean = false) {
    OPEN("明杠"),
    DARK("暗杠"),
    EXTRA("补杠"),
    SELF("自摸", true),
    DISCARD("点炮", true),
    DRAW("流局", true),
}

@Serializable
data class Rule(
    val id: String = newId(),
    val name: String,
    val dealer: Int = 2,
    val cap: Int? = null,
    val factors: Map<Kind, Int> =
        Kind.entries.filter { it != Kind.DRAW }.associateWith { if (it == Kind.DARK) 2 else 1 },
    val groups: List<Group> = emptyList(),
    val presetVersion: Int? = null,
) {
    fun validate() {
        require(name.isNotBlank()) { "请填写玩法名称" }
        require(
            dealer > 0 &&
                (cap ?: 1) > 0 &&
                Kind.entries.all { it == Kind.DRAW || (factors[it] ?: 0) > 0 }
        ) {
            "倍率必须为正整数"
        }
        require(groups.map { it.name }.distinct().size == groups.size) { "分类名称不能重复" }
        groups.forEach { group ->
            require(group.name.isNotBlank() && group.options.isNotEmpty()) { "请填写分类名并添加选项" }
            require(
                group.options.map { it.name }.distinct().size == group.options.size &&
                    group.options.all { it.name.isNotBlank() && it.times > 0 }
            ) {
                "选项名称不能为空或重复，倍率须为正整数"
            }
        }
    }

    companion object {
        fun beijing() =
            Rule(
                name = "北京麻将",
                presetVersion = 4,
                factors =
                    Kind.entries
                        .filter { it != Kind.DRAW }
                        .associateWith { if (it == Kind.DARK || it == Kind.SELF) 2 else 1 },
                groups =
                    listOf(
                        Group(
                            "基础牌型",
                            false,
                            true,
                            listOf(
                                Option("屁胡"),
                                Option("一条龙", 2),
                                Option("七小对", 2),
                                Option("豪华七小对", 4),
                            ),
                        ),
                        Group(
                            "附加番型",
                            true,
                            false,
                            listOf(
                                Option("门清", 2),
                                Option("无混儿", 2),
                                Option("清一色", 2),
                                Option("杠开", 2),
                                Option("天胡", 2),
                                Option("明杠", 1),
                                Option("暗杠", 2),
                            ),
                        ),
                    ),
            )
    }
}

// All participant references below are seat indices in the frozen counter-clockwise order.
@Serializable
data class Winner(
    val seat: Int,
    val choices: Map<Int, Set<Int>> = emptyMap(),
    val custom: Map<Int, Int> = emptyMap(),
)

@Serializable
data class Event(
    val kind: Kind,
    val base: Int,
    val winners: List<Winner> = emptyList(),
    val source: Int? = null,
)

@Serializable
data class Payment(val from: Int, val to: Int, val amount: Long, val formula: String = "")

@Serializable
data class Entry(val event: Event, val payments: List<Payment>) {
    val delta by lazy { totals(payments) }
}

// 彩头：多对多同分转账，每位付款人分别向每位收款人各付 amount。
@Serializable
data class Bonus(val from: List<Int>, val to: List<Int>, val amount: Long) {
    fun payments(): List<Payment> {
        require(amount > 0) { "分数须为正整数" }
        require(from.isNotEmpty() && to.isNotEmpty()) { "请选择付款人和收款人" }
        require((from + to).all { it in 0..3 }) { "玩家无效" }
        require(from.distinct().size == from.size && to.distinct().size == to.size)
        require(from.none { it in to }) { "付款人和收款人不能是同一人" }
        return from.flatMap { f -> to.map { t -> Payment(f, t, amount, "彩头") } }
    }

    fun delta(): List<Long> = totals(payments())
}

@Serializable
data class Round(
    val dealer: Int,
    val entries: List<Entry> = emptyList(),
    // 旧版局没有快照，优先使用终局或最后一笔的底分。
    val base: Int? = null,
    // 彩头属于当前局，计入本局得分；缺省为空兼容旧数据。
    val bonuses: List<Bonus> = emptyList(),
) {
    fun lockedBase(fallback: Int) = base ?: entries.lastOrNull()?.event?.base ?: fallback

    val result
        get() = entries.lastOrNull()?.event?.takeIf { it.kind.ends }

    val next
        get() =
            if (result?.kind == Kind.DRAW || result?.winners?.any { it.seat == dealer } == true)
                dealer
            else (dealer + 1) % 4

    val scores by lazy {
        totals(entries.flatMap { it.payments } + bonuses.flatMap { it.payments() })
    }
}

@Serializable
data class Game(
    val id: String = newId(),
    val created: Long = System.currentTimeMillis(),
    val seats: List<String>,
    val first: Int,
    val rule: Rule,
    val base: Int = 1,
    val rounds: List<Round> = emptyList(),
    val closed: Long? = null,
    val settlement: List<Payment> = emptyList(),
    val summary: GameSummary? = null,
) {
    init {
        require(seats.size == 4 && seats.distinct().size == 4 && first in 0..3 && base > 0)
    }

    val current
        get() = rounds.lastOrNull()?.takeIf { it.result == null }

    val dealer
        get() = current?.dealer ?: rounds.lastOrNull()?.next ?: first

    val scores by lazy {
        summary?.points
            ?: List(4) { i -> rounds.fold(0L) { sum, r -> Math.addExact(sum, r.scores[i]) } }
    }

    val handCount
        get() = summary?.hands ?: rounds.size

    fun won(seat: Int) =
        summary?.wins?.get(seat)
            ?: rounds.count { r -> r.result?.winners.orEmpty().any { it.seat == seat } }

    fun compact(): Game {
        if (closed == null || summary != null) return this
        return copy(
            rounds = emptyList(),
            summary = GameSummary(rounds.size, scores, List(4) { won(it) }),
        )
    }

    private fun open() = check(closed == null) { "场次已结算" }

    fun changeBase(value: Int): Game {
        open()
        check(current == null) { "本局底分已锁定" }
        require(value > 0) { "底分须为正整数" }
        return copy(base = value)
    }

    fun baseFor(index: Int = -1, item: Int = -1): Int {
        val round = if (index < 0) checkNotNull(current) else rounds[index]
        // 更正旧版混合底分记录时保留原事件的底分。
        return if (item >= 0) round.entries[item].event.base else round.lockedBase(base)
    }

    fun start(): Game {
        open()
        check(current == null)
        return copy(rounds = rounds + Round(dealer, base = base))
    }

    fun cancel(): Game {
        open()
        check(current != null)
        return copy(rounds = rounds.dropLast(1))
    }

    fun record(event: Event): Game {
        open()
        require(event.base == baseFor()) { "底分已更新，请重新核对" }
        val round = checkNotNull(current)
        val updated =
            round.copy(base = event.base, entries = round.entries + score(rule, dealer, event))
        return copy(rounds = rounds.dropLast(1) + updated).also { it.scores }
    }

    private fun currentRound(change: (Round) -> Round): Game {
        val round = checkNotNull(current) { "请先开始本局" }
        val updated = change(round)
        return copy(rounds = rounds.dropLast(1) + updated).also { it.scores }
    }

    // 彩头属于当前局：立即计入本局得分，可更正、删除；取消本局一并撤回，流局保留。
    fun addBonus(bonus: Bonus): Game {
        open()
        bonus.payments()
        return currentRound { it.copy(bonuses = it.bonuses + bonus) }
    }

    fun updateBonus(index: Int, bonus: Bonus): Game {
        open()
        bonus.payments()
        return currentRound { round ->
            require(index in round.bonuses.indices) { "彩头记录不存在" }
            round.copy(bonuses = round.bonuses.toMutableList().also { it[index] = bonus })
        }
    }

    fun removeBonus(index: Int): Game {
        open()
        return currentRound { round ->
            require(index in round.bonuses.indices) { "彩头记录不存在" }
            round.copy(bonuses = round.bonuses.filterIndexed { i, _ -> i != index })
        }
    }

    // Removing a past terminal event must not leave two concurrent rounds.
    fun correct(index: Int, item: Int, replacement: Event?, removeRound: Boolean = false): Game {
        open()
        val old = rounds[index].entries[item].event
        require(
            replacement == null ||
                (replacement.base == old.base && replacement.kind.ends == old.kind.ends)
        )
        require(!removeRound || (old.kind.ends && replacement == null))
        require(!old.kind.ends || replacement != null || removeRound || index == rounds.lastIndex)
        val rebuilt = rounds.take(index).toMutableList()
        for (i in index..rounds.lastIndex) {
            if (i == index && removeRound) continue
            val dealer = rebuilt.lastOrNull()?.next ?: first
            val entries =
                rounds[i].entries.mapIndexedNotNull { j, entry ->
                    val event = if (i == index && j == item) replacement else entry.event
                    event?.let { score(rule, dealer, it) }
                }
            rebuilt += Round(dealer, entries, baseFor(i), rounds[i].bonuses)
        }
        return copy(rounds = rebuilt).also { it.scores }
    }

    // 补记杠：插入在该局已录事件之后、终局之前；杠不改变庄家，后续局原样。
    fun add(index: Int, event: Event): Game {
        open()
        require(!event.kind.ends) { "只能补记杠" }
        val round = rounds[index]
        require(event.base == baseFor(index)) { "请使用该局底分" }
        val at = if (round.result == null) round.entries.size else round.entries.lastIndex
        val inserted =
            round.entries.subList(0, at) +
                score(rule, round.dealer, event) +
                round.entries.subList(at, round.entries.size)
        return copy(
                rounds =
                    rounds.take(index) +
                        round.copy(entries = inserted, base = event.base) +
                        rounds.drop(index + 1)
            )
            .also { it.scores }
    }

    fun finish(time: Long = System.currentTimeMillis()): Game {
        open()
        val final = if (current == null) this else record(Event(Kind.DRAW, baseFor()))
        return final.copy(closed = time, settlement = settle(final.scores))
    }
}

@Serializable data class GameSummary(val hands: Int, val points: List<Long>, val wins: List<Int>)

data class PlayerStats(
    val sessions: Int,
    val rounds: Int,
    val wins: Int,
    val points: java.math.BigInteger,
)

data class Ledger(
    val players: List<Player>,
    val rules: List<Rule>,
    val games: List<Game>,
    val theme: Int = 0,
) {
    val active
        get() = games.firstOrNull { it.closed == null }

    val participation by lazy {
        games.filter { it.closed != null }.flatMap { it.seats }.groupingBy { it }.eachCount()
    }

    fun stats(id: String): PlayerStats {
        val played = games.filter { it.closed != null && id in it.seats }
        return PlayerStats(
            played.size,
            played.sumOf { it.handCount },
            played.sumOf { game -> game.won(game.seats.indexOf(id)) },
            played.sumOf { it.scores[it.seats.indexOf(id)].toBigInteger() },
        )
    }

    // 已结算场次按创建时间正序，返回该玩家每场结算后的累计净分。
    fun progression(id: String): List<java.math.BigInteger> {
        var sum = java.math.BigInteger.ZERO
        return games
            .filter { it.closed != null && id in it.seats }
            .sortedBy { it.created }
            .map { game ->
                sum = sum.add(game.scores[game.seats.indexOf(id)].toBigInteger())
                sum
            }
    }

    fun saveRule(rule: Rule): Ledger {
        rule.validate()
        val previous = rules.find { it.id == rule.id }
        if (previous == rule) return this
        val custom = rule.copy(presetVersion = null)
        return copy(
            rules =
                if (previous == null) rules + custom
                else rules.map { if (it.id == rule.id) custom else it }
        )
    }

    fun player(id: String) = players.first { it.id == id }

    fun savePlayer(p: Player): Ledger {
        val name = p.name.trim()
        require(name.isNotEmpty() && p.avatar in 1..30) { "请填写昵称" }
        val conflict = players.firstOrNull { it.id != p.id && it.name == name }
        require(conflict == null) { if (conflict?.archived == true) "昵称已在归档中" else "昵称已存在" }
        require(!p.archived || active?.seats?.contains(p.id) != true) { "参场中不能归档" }
        return copy(players = players.filterNot { it.id == p.id } + p.copy(name = name))
    }

    fun deletePlayer(id: String): Ledger {
        require(games.none { id in it.seats }) { "已有场次记录，请归档" }
        return copy(players = players.filterNot { it.id == id })
    }

    fun create(game: Game): Ledger {
        check(active == null && game.closed == null && game.rounds.isEmpty())
        require(game.seats.all { !player(it).archived } && game.rule in rules)
        game.rule.validate()
        return copy(games = listOf(game) + games)
    }

    fun update(old: Game, next: Game?): Ledger {
        check(active == old && old.closed == null) { "场次已变化，请重新核对" }
        require(
            next == null ||
                (old.id == next.id &&
                    old.seats == next.seats &&
                    old.rule == next.rule &&
                    old.first == next.first)
        )
        require(old.current == null || next == null || old.base == next.base) { "本局底分已锁定" }
        return copy(games = listOfNotNull(next) + games.filterNot { it.id == old.id })
    }
}
