package com.example.mamale.domain

import java.math.BigInteger

fun totals(payments: List<Payment>): List<Long> {
    val result = LongArray(4)
    for (p in payments) {
        result[p.from] = Math.subtractExact(result[p.from], p.amount)
        result[p.to] = Math.addExact(result[p.to], p.amount)
    }
    return result.toList()
}

fun score(rule: Rule, dealer: Int, event: Event): Entry {
    val (kind, base, winners, source) = event
    require(base > 0 && dealer in 0..3)
    if (kind == Kind.DRAW) {
        require(winners.isEmpty() && source == null)
        return Entry(event, emptyList())
    }
    if (kind == Kind.DISCARD || kind == Kind.OPEN) {
        require(source != null && source in 0..3) { "请选择出牌人" }
    } else if (kind == Kind.DARK) {
        // 暗杠可自摸四张（其余三人付），也可接别人打出的牌（打出者包付）。
        require(source == null || source in 0..3) { "请选择出牌人" }
    } else require(source == null)
    require(winners.isNotEmpty() && winners.size <= (if (kind == Kind.DISCARD) 3 else 1)) {
        if (kind == Kind.SELF) "自摸只能有一个赢家" else "请选择玩家"
    }
    require(winners.map { it.seat }.distinct().size == winners.size)
    val payments =
        winners.flatMap { winner ->
            require(winner.seat in 0..3 && winner.seat != source)
            val factors = mutableListOf(Option(kind.label, rule.factors.getValue(kind)))
            if (kind.ends) {
                require(winner.custom.keys.all { it in rule.groups.indices })
                require(winner.choices.keys.all { it in rule.groups.indices })
                rule.groups.forEachIndexed { i, group ->
                    val choices = winner.choices[i].orEmpty()
                    val temporary = winner.custom[i]
                    if (temporary != null) {
                        require(temporary > 0 && temporary % 2 == 0) { "临时倍率须为正偶数" }
                        factors += Option(group.name + "·自定义", temporary)
                    }
                    require(!group.required || choices.isNotEmpty() || temporary != null) {
                        "请选择" + group.name
                    }
                    require(group.multi || choices.size + (if (temporary == null) 0 else 1) <= 1)
                    choices.sorted().forEach {
                        require(it in group.options.indices)
                        factors += group.options[it]
                    }
                }
            } else require(winner.choices.isEmpty() && winner.custom.isEmpty())
            val payers = source?.let { listOf(it) } ?: (0..3).filter { it != winner.seat }
            payers.map { payer ->
                val all =
                    if (dealer == payer || dealer == winner.seat)
                        factors + Option("庄家", rule.dealer)
                    else factors
                val raw = all.fold(BigInteger.ONE) { acc, opt -> acc * opt.times.toBigInteger() }
                val multiplier =
                    if (kind.ends && rule.cap != null) raw.min(rule.cap.toBigInteger()) else raw
                val value = (base.toBigInteger() * multiplier).longValueExact()
                require(value > 0)
                val formula =
                    "底分 $base" +
                        all.joinToString("") { " × ${it.name} ${it.times}" } +
                        if (raw != multiplier) "（$raw 倍封顶至 $multiplier 倍）" else ""
                Payment(payer, winner.seat, value, formula)
            }
        }
    return Entry(event, payments).also { it.delta }
}

// Exhaustive search over four seats; every transfer clears at least one balance.
fun settle(net: List<Long>): List<Payment> {
    require(net.size == 4 && net.sumOf { it.toBigInteger() } == BigInteger.ZERO)
    var best: List<Payment>? = null
    for (i in net.indices) if (net[i] < 0) {
        for (j in net.indices) if (net[j] > 0) {
            val amount = if (net[i] <= -net[j]) net[j] else -net[i]
            val rest = net.toMutableList()
            rest[i] += amount
            rest[j] -= amount
            val path = listOf(Payment(i, j, amount)) + settle(rest)
            if (best == null || path.size < best.size) best = path
        }
    }
    return best.orEmpty()
}
