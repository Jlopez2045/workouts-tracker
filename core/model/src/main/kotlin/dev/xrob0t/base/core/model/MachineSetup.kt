package dev.xrob0t.base.core.model

/**
 * An adjustment on a machine. A closed set: open keys ("seat", "Seat height") cannot be compared.
 * Declaration order is print order, so every setup line reads the same way.
 */
enum class SetupSlot(val key: Char) {
    SEAT('S'),
    PAD('P'),
    HANDLE('H'),
    RANGE('R'),
    FOOT('F'),
    ;

    companion object {
        private val byKey: Map<Char, SetupSlot> = entries.associateBy(SetupSlot::key)

        fun forKey(key: Char): SetupSlot? = byKey[key.uppercaseChar()]
    }
}

/** The label printed on the machine. Upper-cased so `b` and `B` never read as a change. */
@JvmInline
value class SetupValue private constructor(val text: String) {
    companion object {
        const val MAX_LENGTH = 8

        /** Digits, letters and the marks real labels use: `2-7`, `1/2`, `1.5`. */
        private val SHAPE = Regex("[A-Z0-9][A-Z0-9./-]{0,${MAX_LENGTH - 1}}")

        internal fun of(raw: String): SetupValue? = raw.trim().uppercase().takeIf(SHAPE::matches)?.let(::SetupValue)
    }
}

/** Machine settings as slots, so a change can be detected rather than read out of free text. Built via [parse]. */
@ConsistentCopyVisibility
data class MachineSetup internal constructor(val slots: Map<SetupSlot, SetupValue>) {
    val isEmpty: Boolean get() = slots.isEmpty()

    operator fun get(slot: SetupSlot): SetupValue? = slots[slot]

    /** `S:3 H:2`, slots in enum order whatever order they were typed in. Not localised: it is notation. */
    fun notation(): String = SetupSlot.entries
        .mapNotNull { slot -> slots[slot]?.let { "${slot.key}$SEPARATOR${it.text}" } }
        .joinToString(" ")

    companion object {
        internal const val SEPARATOR = ':'

        val NONE = MachineSetup(emptyMap())

        /** Null when [text] is not a setup line. Blank is [NONE]: free weights have no setup. */
        fun parse(text: String): MachineSetup? {
            val entries = text.split(WHITESPACE)
                .filter(String::isNotEmpty)
                .map { token -> parseToken(token) ?: return null }

            val isRepeated = entries.distinctBy { (slot, _) -> slot }.size != entries.size
            return if (isRepeated) null else MachineSetup(entries.toMap())
        }

        /** Trusted rows degrade to [NONE] rather than crash the screen drawing them. */
        fun fromStorage(notation: String): MachineSetup = parse(notation) ?: NONE

        private val WHITESPACE = Regex("\\s+")

        /** `S:3`: key, separator, at least one character. */
        private const val MIN_TOKEN_LENGTH = 3

        private fun parseToken(token: String): Pair<SetupSlot, SetupValue>? {
            if (token.length < MIN_TOKEN_LENGTH || token[1] != SEPARATOR) return null
            val slot = SetupSlot.forKey(token[0]) ?: return null
            val value = SetupValue.of(token.substring(MIN_TOKEN_LENGTH - 1)) ?: return null
            return slot to value
        }
    }
}
