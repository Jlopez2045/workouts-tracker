package dev.xrob0t.base.core.model

@JvmInline
value class NoteId(val value: Long) {
    companion object {
        /** Sentinel for a row that has not been inserted yet. */
        val NONE = NoteId(0L)
    }
}

/**
 * Something the user wrote down.
 *
 * The catalogue answers "what is this exercise" and the log answers "what did I
 * do". Neither has anywhere to put *why* — the cue that finally made a lateral
 * raise feel right, the programme worth trying next block, the study a coach
 * cited. That is what a note is, and it is a first-class page rather than a
 * field on something else because it usually spans several exercises and
 * outlives all of them.
 *
 * [body] is Markdown. Storing the marks rather than a parse tree keeps a note
 * readable in a backup, greppable, and portable to anywhere the user might paste
 * it — the same reasoning that keeps weights in grams rather than in a rendered
 * string.
 *
 * Always valid: built through [NoteDraft.validate].
 */
@ConsistentCopyVisibility
data class Note
internal constructor(
    val id: NoteId,
    val title: String,
    val body: String,
    /** Free-form, lower-cased on the way in so "Technique" and "technique" are one tag. */
    val tags: Set<String>,
    /** Exercises this note is about, in the order the user added them. */
    val exerciseIds: List<ExerciseId>,
    val isPinned: Boolean,
    val createdAtUtcMillis: Long,
    val updatedAtUtcMillis: Long,
) {
    /**
     * Every web address in the body, in order, without duplicates.
     *
     * Derived rather than stored, which is what makes the previews *free*: you
     * paste a link into the text and a card appears, with no second field to
     * fill in and nothing to keep in step with the writing.
     */
    val links: List<String> get() = body.webLinks()

    /**
     * The first line of prose, for a list that has no room for the whole note.
     *
     * Marks are stripped rather than rendered: a card shows a sentence, and
     * `**elbows lead**` on a summary line is the machinery showing through.
     */
    val summary: String
        get() = body.lineSequence()
            .map { it.trim().trimStart('#', '-', '*', '>', ' ').replace(INLINE_MARKS, "").trim() }
            .firstOrNull(String::isNotBlank)
            .orEmpty()

    companion object {
        const val TITLE_MAX_LENGTH = 120
        const val TAG_MAX_LENGTH = 24
        const val MAX_TAGS = 12

        /**
         * The tags the picker offers before the user has invented any.
         *
         * A starting vocabulary, not a fixed one: without suggestions everyone
         * types their own spelling of the same six ideas, and tags that do not
         * agree cannot be filtered on. These are the categories a training note
         * actually falls into — how to do it, how to programme it, what went
         * wrong, and where it came from.
         */
        val DEFAULT_TAGS = listOf(
            "technique",
            "programming",
            "recovery",
            "nutrition",
            "injury",
            "equipment",
            "mindset",
            "research",
        )

        @Suppress("LongParameterList") // Mirrors the row it rebuilds, field for field.
        fun fromStorage(
            id: NoteId,
            title: String,
            body: String,
            tags: Set<String>,
            exerciseIds: List<ExerciseId>,
            isPinned: Boolean,
            createdAtUtcMillis: Long,
            updatedAtUtcMillis: Long,
        ): Note = Note(id, title, body, tags, exerciseIds, isPinned, createdAtUtcMillis, updatedAtUtcMillis)

        /** Bold, italic, strikethrough and code, in that order of greed. */
        private val INLINE_MARKS = Regex("""\*\*|~~|\*|`""")
    }
}

/** Raw, unvalidated note input, bound straight to the editor. */
data class NoteDraft(
    val id: NoteId = NoteId.NONE,
    val title: String = "",
    val body: String = "",
    val tags: Set<String> = emptySet(),
    val exerciseIds: List<ExerciseId> = emptyList(),
    val isPinned: Boolean = false,
) {
    /**
     * A note needs a title *or* a body, not both.
     *
     * Requiring a title would put a naming decision in front of writing anything
     * down, which is exactly the friction that stops a thought being captured.
     */
    fun localError(): DataError.Validation? {
        val trimmedTitle = title.trim()

        return when {
            trimmedTitle.isEmpty() && body.isBlank() ->
                DataError.Validation(DataError.Validation.Field.TITLE, DataError.Validation.Reason.BLANK)

            trimmedTitle.length > Note.TITLE_MAX_LENGTH ->
                DataError.Validation(DataError.Validation.Field.TITLE, DataError.Validation.Reason.TOO_LONG)

            tags.size > Note.MAX_TAGS ->
                DataError.Validation(DataError.Validation.Field.TAGS, DataError.Validation.Reason.OUT_OF_RANGE)

            tags.any { it.length > Note.TAG_MAX_LENGTH } ->
                DataError.Validation(DataError.Validation.Field.TAGS, DataError.Validation.Reason.TOO_LONG)

            else -> null
        }
    }

    /**
     * @param createdAtUtcMillis kept from the existing row on an edit, so a
     *   correction does not reorder the list.
     */
    fun validate(createdAtUtcMillis: Long, nowUtcMillis: Long): DataResult<Note> {
        localError()?.let { return DataResult.Failure(it) }

        return DataResult.Success(
            Note.fromStorage(
                id = id,
                title = title.trim(),
                body = body.trim(),
                tags = tags.mapNotNullTo(LinkedHashSet(), String::asTag),
                exerciseIds = exerciseIds.distinct(),
                isPinned = isPinned,
                createdAtUtcMillis = createdAtUtcMillis,
                updatedAtUtcMillis = nowUtcMillis,
            ),
        )
    }

    companion object {
        fun from(note: Note): NoteDraft = NoteDraft(
            id = note.id,
            title = note.title,
            body = note.body,
            tags = note.tags,
            exerciseIds = note.exerciseIds,
            isPinned = note.isPinned,
        )
    }
}

/**
 * Normalises a tag, or null when there is nothing left of it.
 *
 * Lower-cased and collapsed so "Rear Delt", "rear  delt" and "rear delt" are the
 * same tag. Tags that do not agree cannot be filtered on, which is the whole
 * point of having them.
 */
fun String.asTag(): String? = trim()
    .lowercase()
    .replace(WHITESPACE, " ")
    .take(Note.TAG_MAX_LENGTH)
    .takeIf(String::isNotBlank)

private val WHITESPACE = Regex("""\s+""")
