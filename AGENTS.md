## Coding Guidelines

### Correctness & Type Safety
- Type Safety & Type-Driven Development
- Always-valid, rich domain models
- Design by Contract (preconditions, postconditions, invariants)
- Defensive & Negative Space Programming
- Meaningful runtime assertions
- Input validation at trust boundaries

### Discipline & Style
- Tiger Style Programming (https://raw.githubusercontent.com/tigerbeetle/tigerbeetle/refs/heads/main/docs/TIGER_STYLE.md)
- Idiomatic patterns for the language and ecosystem
- Functions under 50 lines, single responsibility
- Cyclomatic complexity < 10 per function
- No code duplication
- Clear, concise, intention-revealing names
- Always Declarative code style (no imperative loops, no mutable state, no side effects in the middle of a function)
- Use category-prefix at the data layer. Use event-first at the public application layer. Map at the boundary.

### Architecture & Design
- Efficient algorithms & state encapsulation
- Dependency Injection where applicable
- Backward and forward compatibility
- Appropriate data structures for the access pattern
- No nested loops where maps/filters/sets suffice

### Data Modeling
- Designed with analytics and reporting in mind
- Data provenance and lineage captured
- Auditable, append-only where appropriate
- Explicit units, time zones (UTC at rest), and schemas

### Production Readiness
- Robustness, resiliency, and operational maturity
- Sensitive data handled properly (no secrets in code, logs, or errors)
- Error messages informative without leaking internals
- No obvious performance bottlenecks

### Readability & Maintainability
- Very concise and simple to understand at first read
- Self-documenting code; comments must be concise and only explain *why*, not *what*
- Reusable, modular, and easy to change
- Optimize for performance without sacrificing readability
- Avoid premature optimization, but recognize obvious inefficiencies
- Follow YAGNI and KISS principles

### Testability
- Code structured to be easily testable
- Pure functions where possible; side effects at the edges
- Dependencies injectable for deterministic tests

### Deterministic simulations (DST), everywhere in the app (MANDATORY)

**Bugs**
- Investigate EVERY failure: it is a bug in the code or in the simulation. Fix the one at fault, at its root.
- NEVER get a pass by narrowing a generator, loosening a check, raising a limit, skipping a suite or pinning a seed. If a behaviour
  is intended, write the reason where the check allows it.
- Leave one permanent test per bug, and PROVE it fails with the fix reverted (in a copy, never in the live tree):
  - save the smallest failing case as data. A seed is NOT a test: it draws another case once the generator changes;
  - add a unit test when the cause is pure logic. NEVER mock Android, the Room database or the order of events to get one.
- Plant a bug (mutant) for every check. A check that misses its bug proves nothing: fix it.
- Detail EVERY bug in the commit message: symptom, cause (file, function, mechanism), fix, seed, test, and whether existing
  user data or backups change. List simulation errors, unproven fixes and open limits apart; NEVER call them fixed bugs.

**Code: Tiger Style, in Kotlin's terms**
- Take all chance from the seed (`Random(seed)`) and all time from the virtual clock (an injected `Clock` and dispatcher, both on
  the `TestCoroutineScheduler`). The same seed MUST give the same run.
- Inject every fault real I/O has: late, failed, repeated, never answered.
- Check safety after every step. At the end, stop the faults and demand that everything asked for arrives within a bound.
- Assert (`require`, `check`) what cannot be false, in the simulation AND the code under test: at least two per function that holds
  state or decides, one condition each, what must happen and what must not. Handle bad input and I/O errors; NEVER assert them.
- Bound every loop, queue, wait and retry with a named limit (`MAX_…`); reaching it is a failure. NEVER recurse.
- Keep functions under 50 lines: flow in the parent, pure helpers below. Put units last in names (`timeoutMillis`), never abbreviate,
  and pass library options in full.
- Open each suite with what it simulates, what is real and how it is checked.

### Observability

- When asked to debug and fix and a sentry event id is provided, before anything else fetch all the details using the sentry mcp, the event, trace, logs, and absolutely all the context from sentry and provide a detailed analysis of the root cause, and then provide a fix. Do not make any assumptions about the root cause without first analyzing the data.
