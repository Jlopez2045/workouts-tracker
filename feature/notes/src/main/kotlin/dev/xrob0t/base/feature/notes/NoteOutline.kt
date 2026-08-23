package dev.xrob0t.base.feature.notes

import org.commonmark.node.Heading
import org.commonmark.node.Node

/**
 * A heading and the blocks written under it.
 *
 * A long note is a document, and a document is read by its structure: the
 * outline is what turns a thousand-block wall of text into something you can
 * see the shape of, jump around inside, and open a piece at a time.
 *
 * Flat, with a [parentId], rather than a tree of children. The reader is a lazy
 * list — a flat sequence of rows — so a tree would only have to be flattened
 * again at the point of use, and the one question the nesting has to answer
 * ("is everything above me open?") is a walk up the parents either way.
 *
 * @param id position in document order; stable for as long as the text is, which
 *   is what lets an open/closed set and a scroll position be remembered.
 * @param level the heading's level, or 0 for the blocks before the first heading
 *   — those belong to no section, are never collapsible, and are always shown.
 */
internal data class NoteSection(
    val id: Int,
    val level: Int,
    val title: String,
    val heading: Heading?,
    val blocks: List<Node>,
    val parentId: Int?,
) {
    /** The preamble is content, not a section: there is no heading to fold it into. */
    val isCollapsible: Boolean get() = heading != null

    val slug: String get() = title.toSlug()
}

/** The note's sections, in document order, from its top-level blocks. */
internal fun List<Node>.noteOutline(): List<NoteSection> {
    val sections = mutableListOf<MutableSection>()

    // The sections still open above the one being filled, outermost first. A
    // heading closes every open section at its level or deeper — that is what
    // makes `## Cues` a child of `# Rear delts` and a sibling of the next `##`.
    val ancestors = ArrayDeque<MutableSection>()

    forEach { node ->
        val heading = node as? Heading

        if (heading == null) {
            (sections.lastOrNull() ?: preamble().also(sections::add)).blocks += node
            return@forEach
        }

        while (ancestors.isNotEmpty() && ancestors.last().level >= heading.level) ancestors.removeLast()

        val section = MutableSection(
            id = sections.size,
            level = heading.level,
            title = heading.textContent(),
            heading = heading,
            parentId = ancestors.lastOrNull()?.id,
        )
        sections += section
        ancestors.addLast(section)
    }

    return sections.map(MutableSection::toSection)
}

/**
 * The sections to show, given which are open.
 *
 * A section is visible when every section enclosing it is open — closing a
 * chapter takes its sub-headings with it, which is the difference between an
 * outline and a list of every heading in the note.
 */
internal fun List<NoteSection>.visibleWith(expanded: Set<Int>): List<NoteSection> {
    val parents = associate { it.id to it.parentId }

    return filter { section ->
        generateSequence(section.parentId) { parents[it] }.all { it in expanded }
    }
}

/** Everything that has to be open for [id] to be on screen, [id] included. */
internal fun List<NoteSection>.chainTo(id: Int): Set<Int> {
    val parents = associate { it.id to it.parentId }

    return generateSequence(id) { parents[it] }.toSet()
}

/** Every section that can be opened — what "expand all" means. */
internal fun List<NoteSection>.collapsibleIds(): Set<Int> =
    filter(NoteSection::isCollapsible).mapTo(mutableSetOf(), NoteSection::id)

private class MutableSection(
    val id: Int,
    val level: Int,
    val title: String,
    val heading: Heading?,
    val parentId: Int?,
) {
    val blocks = mutableListOf<Node>()

    fun toSection() = NoteSection(id, level, title, heading, blocks.toList(), parentId)
}

/** The blocks before the first heading, which belong to no section. */
private fun preamble() = MutableSection(id = 0, level = 0, title = "", heading = null, parentId = null)

/**
 * One line of the reader: a heading you can tap, or a block under one.
 *
 * The rows are built before anything is drawn rather than emitted straight into
 * the list, because two other features need to count them. Jumping to an anchor
 * has to know which row a heading ended up on, and the scroll index has to know
 * which section a row belongs to — both of which are guesswork if the order only
 * exists inside a `LazyListScope` lambda.
 */
internal sealed interface NoteRow {
    val section: NoteSection

    /** The heading itself, which is also the control that opens and closes it. */
    data class Head(override val section: NoteSection) : NoteRow

    data class Body(override val section: NoteSection, val node: Node, val position: Int) : NoteRow

    /** Unique and stable across an open or close, so the list keeps its scroll. */
    val key: String
        get() = when (this) {
            is Head -> "h${section.id}"
            is Body -> "b${section.id}.$position"
        }
}

/** The rows to draw, given which sections are open. */
internal fun List<NoteSection>.rows(expanded: Set<Int>): List<NoteRow> = buildList {
    visibleWith(expanded).forEach { section ->
        if (section.isCollapsible) add(NoteRow.Head(section))

        if (!section.isCollapsible || section.id in expanded) {
            section.blocks.forEachIndexed { position, node -> add(NoteRow.Body(section, node, position)) }
        }
    }
}

/** Where a section's heading ended up, or -1 when it is inside something closed. */
internal fun List<NoteRow>.rowOf(sectionId: Int): Int =
    indexOfFirst { it is NoteRow.Head && it.section.id == sectionId }

/** A section's place on the side index: its name, its row, and how far down it is. */
internal data class SectionMark(val title: String, val row: Int, val fraction: Float)

/**
 * The index down the side of a long note: where its chapters are.
 *
 * Only the shallowest heading level, because those are what a reader navigates
 * by — a reference document with three hundred sub-headings has eight parts, and
 * eight is a map where three hundred is a wall. Evenly sampled if even those are
 * too many to read at a glance, so the index stays legible on a note of any
 * size rather than degrading into a stack of overlapping text.
 */
internal fun List<NoteRow>.sectionMarks(limit: Int = MAX_MARKS): List<SectionMark> {
    val heads = mapIndexedNotNull { row, entry -> (entry as? NoteRow.Head)?.let { row to it.section } }
    if (heads.isEmpty()) return emptyList()

    val top = heads.minOf { (_, section) -> section.level }.let { level -> heads.filter { it.second.level == level } }
    val step = ((top.size + limit - 1) / limit).coerceAtLeast(1)
    val furthest = (size - 1).coerceAtLeast(1)

    return top
        .filterIndexed { index, _ -> index % step == 0 }
        .map { (row, section) -> SectionMark(section.title, row, row.toFloat() / furthest) }
}

/** Which mark the given row is inside: the last one at or above it. */
internal fun List<SectionMark>.markAt(row: Int): SectionMark? = lastOrNull { it.row <= row } ?: firstOrNull()

/** More than a glance can take in, and more than a screen height can separate. */
private const val MAX_MARKS = 12

/**
 * Where the row with this [key] ended up — or, failing that, the nearest thing
 * to it that is still on screen.
 *
 * Opening or closing sections rewrites the whole list of rows: everything below
 * the change moves, and whatever was being read moves with it. The cure is to
 * remember the row at the top of the screen by key and put it back where it was.
 *
 * The fallback is what makes *closing* work. The paragraph is gone, so the
 * answer is its heading; and if that heading has been folded away too, the
 * answer is whatever encloses it — up the chain until something is actually
 * drawn. Closing everything from deep inside a chapter therefore leaves you
 * looking at that chapter, which is where you were, rather than at the top of a
 * note you had read half of.
 */
internal fun List<NoteRow>.indexOfKey(key: String, sections: List<NoteSection>): Int {
    val exact = indexOfFirst { it.key == key }
    if (exact >= 0) return exact

    val parents = sections.associate { it.id to it.parentId }
    var section: Int? = key.sectionId()

    while (section != null) {
        val heading = indexOfFirst { it is NoteRow.Head && it.section.id == section }
        if (heading >= 0) return heading
        section = parents[section]
    }

    return -1
}

/** `"h3"` and `"b3.7"` are both section 3. */
private fun String.sectionId(): Int? = drop(1).substringBefore('.').toIntOrNull()
