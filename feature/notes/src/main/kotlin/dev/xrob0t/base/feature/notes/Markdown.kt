package dev.xrob0t.base.feature.notes

/** Which kind of block a line is. See [BlockKind] for why the editor still asks. */
internal fun blockKindOf(line: String): BlockKind = when {
    line.isBlank() -> BlockKind.BLANK
    line.startsWith("## ") -> BlockKind.SUBHEADING
    line.startsWith("# ") -> BlockKind.HEADING
    line.startsWith("> ") -> BlockKind.QUOTE
    BULLET.containsMatchIn(line) -> BlockKind.BULLET
    NUMBERED.containsMatchIn(line) -> BlockKind.NUMBERED
    else -> BlockKind.PARAGRAPH
}

/**
 * How many characters announce the kind of line this is.
 *
 * The one definition of it. The read view drops them and the editor dims them,
 * and two answers to "where does the marker end" would eventually disagree by a
 * character — a wrongly painted letter in one, a stray `#` in the other.
 */
internal fun markerLengthOf(line: String): Int = when (blockKindOf(line)) {
    BlockKind.SUBHEADING -> "## ".length
    BlockKind.HEADING -> "# ".length
    BlockKind.QUOTE -> "> ".length
    BlockKind.BULLET -> BULLET.find(line)?.value?.length ?: 0
    BlockKind.NUMBERED -> NUMBERED.find(line)?.value?.length ?: 0
    else -> 0
}

internal val BOLD = Regex("""\*\*(.+?)\*\*""")
internal val ITALIC = Regex("""(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)""")
internal val STRIKE = Regex("""~~(.+?)~~""")
internal val BULLET = Regex("""^\s*[-*]\s+""")
internal val NUMBERED = Regex("""^\s*\d+[.)]\s+""")
