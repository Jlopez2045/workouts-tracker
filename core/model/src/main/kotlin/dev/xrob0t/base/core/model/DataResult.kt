package dev.xrob0t.base.core.model

/**
 * The project-wide result type. Repositories return this instead of throwing.
 *
 * Because [DataResult] is a sealed interface, a `when` over it that is used as an
 * expression is checked for exhaustiveness by the compiler: adding a new subtype
 * breaks every call site until it is handled. That is as close to Rust's
 * `Result<T, E>` as Kotlin gets, and it is the reason this project does not
 * surface exceptions across module boundaries.
 *
 * Rule: exceptions are caught at the repository edge and mapped to [Failure].
 * Nothing above `:core:data` should ever see a raw `Throwable`.
 *
 * It lives in `:core:model` rather than `:core:data` because the domain layer
 * validates too, and validation failures are the same kind of thing as storage
 * failures from the caller's point of view.
 */
sealed interface DataResult<out T> {
    data class Success<out T>(val data: T) : DataResult<T>

    data class Failure(val error: DataError) : DataResult<Nothing>
}

/**
 * Closed set of failure modes. Deliberately small — every variant must be
 * something the UI can render differently. If two variants would produce the
 * same screen, they should be one variant.
 */
sealed interface DataError {
    data object NotFound : DataError

    /** A uniqueness rule was violated, e.g. two exercises with the same name. */
    data object Conflict : DataError

    /** User input failed a domain invariant. [field] identifies the form field. */
    data class Validation(val field: Field, val reason: Reason) : DataError {
        enum class Field {
            NAME,
            PRIMARY_MUSCLES,
            SECONDARY_MUSCLES,
            PARENT,
            ENTRIES,
            SETS,
            REPS,
            LOAD,
            REST,
            EXERCISE,
            URL,
            TITLE,
            BODY,
            TAGS,
            SETUP,
            TEMPO,
            REASON,
        }

        enum class Reason { BLANK, EMPTY, OVERLAPPING, NOT_A_ROOT, TOO_LONG, OUT_OF_RANGE, INVALID }
    }

    data class Unexpected(val cause: Throwable) : DataError
}
