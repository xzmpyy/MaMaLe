package com.example.mamale.domain

fun Winner.choose(rule: Rule, group: Int, option: Int): Winner {
    val multi = rule.groups[group].multi
    val selected = choices[group].orEmpty()
    val next =
        when {
            option in selected -> selected - option
            multi -> selected + option
            else -> setOf(option)
        }
    return copy(choices = choices + (group to next), custom = if (multi) custom else custom - group)
}

fun Winner.temporary(rule: Rule, group: Int, times: Int?): Winner {
    if (times == null) return copy(custom = custom - group)
    require(times > 0 && times % 2 == 0)
    return copy(
        choices = if (rule.groups[group].multi) choices else choices - group,
        custom = custom + (group to times),
    )
}

data class RecordPreview(val next: Game, val delta: List<Long>)

data class RecordDraft(
    val kind: Kind?,
    val source: Int?,
    val winners: List<Winner>,
    val base: String,
) {
    fun preview(
        game: Game,
        index: Int,
        item: Int,
        deletion: Boolean,
        names: List<String>,
        kong: Boolean,
    ): RecordPreview {
        val next =
            if (deletion)
                game.correct(
                    index,
                    item,
                    null,
                    game.rounds[index].entries[item].event.kind.ends &&
                        index != game.rounds.lastIndex,
                )
            else {
                if (kind != Kind.DRAW)
                    require(winners.isNotEmpty()) { if (kong) "请选择杠牌者" else "请选择胡牌者" }
                require(kind != null) { if (kong) "请选择杠牌方式" else "请选择自摸或点炮" }
                if (kind == Kind.OPEN || kind == Kind.DISCARD) require(source != null) { "请选择出牌人" }
                if (kind.ends)
                    winners.forEach { w ->
                        game.rule.groups.forEachIndexed { i, group ->
                            require(
                                !group.required || !w.choices[i].isNullOrEmpty() || i in w.custom
                            ) {
                                "${names[w.seat]}还没选${group.name}"
                            }
                        }
                    }
                val value = base.toIntOrNull()
                require(value != null && value > 0) { "底分须为正整数" }
                val event = Event(kind, value, winners, source)
                when {
                    item >= 0 -> game.correct(index, item, event)
                    index >= 0 -> game.add(index, event)
                    else -> game.record(event)
                }
            }
        return RecordPreview(
            next,
            next.scores.mapIndexed { i, v -> Math.subtractExact(v, game.scores[i]) },
        )
    }
}
