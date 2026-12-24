package com.example.mamale.domain

/** Frozen historical templates. Never reconstruct an old template from current defaults. */
object Presets {
    fun legacy(version: Int, id: String): Rule {
        require(version in 1..2)
        val basic =
            if (version == 1) listOf(Option("平胡")) else listOf(Option("屁胡"), Option("一条龙", 2))
        val extras =
            listOf("门清", "无混儿") +
                (if (version == 1) listOf("一条龙") else emptyList()) +
                listOf("清一色", "杠开", "天胡")
        return Rule(
            id = id,
            name = "北京麻将",
            dealer = 2,
            cap = null,
            factors =
                mapOf(
                    Kind.SELF to 1,
                    Kind.DISCARD to 1,
                    Kind.OPEN to 1,
                    Kind.DARK to 2,
                    Kind.EXTRA to 1,
                ),
            groups =
                listOf(
                    Group(
                        "基础牌型",
                        false,
                        true,
                        basic + listOf(Option("七小对", 2), Option("豪华七小对", 4)),
                    ),
                    Group("附加番型", true, false, extras.map { Option(it, 2) }),
                ),
        )
    }

    fun upgrade(old: List<Rule>, version: Int): List<Rule> {
        if (version == 3)
            return old.map { if (it.presetVersion == 3) Rule.beijing().copy(id = it.id) else it }
        val target = old.singleOrNull { it == legacy(version, it.id) } ?: return old
        return old.map { if (it.id == target.id) Rule.beijing().copy(id = it.id) else it }
    }
}
