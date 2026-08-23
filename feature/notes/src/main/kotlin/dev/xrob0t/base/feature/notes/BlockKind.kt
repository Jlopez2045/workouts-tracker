package dev.xrob0t.base.feature.notes

/**
 * What a line announces itself to be, judged from its first characters alone.
 *
 * Only the *editor* asks this question. The read view parses the note properly
 * — see [parseMarkdown] — but while you are typing, the text on screen has to
 * stay the text you typed, character for character, so the cursor lands where
 * you aimed it. Dimming a marker in place needs a kind and an offset, not a tree.
 */
internal enum class BlockKind { PARAGRAPH, HEADING, SUBHEADING, BULLET, NUMBERED, QUOTE, BLANK }
