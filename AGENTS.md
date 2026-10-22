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

### Observability

- When asked to debug and fix and a sentry event id is provided, before anything else fetch all the details using the sentry mcp, the event, trace, logs, and absolutely all the context from sentry and provide a detailed analysis of the root cause, and then provide a fix. Do not make any assumptions about the root cause without first analyzing the data.
