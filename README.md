# android-base

A Kotlin + Compose Android skeleton. No product logic — just the structure,
wired end to end so the first real feature is a copy-paste away.

Verified green: `assembleDebug` (strict), `testDebugUnitTest` (3/3), `lintDebug`,
`spotlessCheck`.

## Requirements

Nix, and nothing else:

```bash
nix develop            # JDK 21 + Android SDK 37.0 + build-tools 37.0.0 + adb
nix develop .#emulator # the above, plus emulator and an x86_64 system image
```

`flake.nix` pins nixpkgs to an exact revision and pins every SDK component, so
the toolchain is identical on any machine and across any rebuild. Two constraints
follow from the SDK living in the read-only Nix store, and both are already
handled in the flake and build config:

- **`buildToolsVersion` is pinned explicitly** in `libs.versions.toml`. Left
  unset, AGP picks its own default and tries to download it — which cannot work
  against `/nix/store`.
- **`aapt2` is overridden** to the Nix-patched binary via `GRADLE_OPTS`. The one
  AGP fetches from Maven is an unpatched ELF and will not exec on NixOS.

Anything else the build needs must be added to `composeAndroidPackages` in
`flake.nix` — AGP cannot fetch it at build time.

## Commands

```bash
./gradlew assembleDebug          # build the APK
./gradlew testDebugUnitTest      # JVM unit tests — fast, no emulator
./gradlew connectedDebugAndroidTest  # instrumented tests, needs a device
./gradlew lintDebug              # Android Lint (warnings are errors)
./gradlew spotlessApply          # format
./gradlew :app:dependencies      # inspect the graph
```

Add `-Pbase.strict=true` to make Kotlin warnings fail the build, as CI does.

## Module graph

```
:app                    single Activity, bottom nav bar, nav graph, DI entry point
 ├─ :feature:exercises  the exercise catalogue — template for every new feature
 ├─ :core:designsystem  theme, typography, shared composables
 ├─ :core:data          repositories — the only place exceptions stop
 ├─ :core:database      Room entities, DAOs, migrations, committed schemas
 ├─ :core:observability crash/performance reporting. The only module that names
                        `io.sentry`; everything else depends on `Telemetry`
 ├─ :core:drive         Google Drive backup. The only module that names
                        `com.google.android.gms`; everything else sees
                        `DriveBackupStore` and `DriveAuthorizer`
 └─ :core:model         pure Kotlin domain types. No Android dependency at all,
                        so its tests are instant and an `android.*` import here
                        is a compile error rather than a review comment.
```

Adding a tab: one constant in `TopLevelDestination`, one `NavGraphBuilder`
extension in the feature module. The nav bar, selected-state logic and back-stack
handling never change.

Rules that keep this from degenerating:

- **Features never depend on features.** If two need the same thing, it belongs
  in `:core:`. `:app` is the only module that sees everything.
- **`:core:designsystem` depends on nothing in this project.** It is a leaf.
- **Implementations are `internal`.** Other modules see interfaces only, which
  is what makes substituting a fake in tests a one-line DI change.

## Architecture

Unidirectional data flow, one layer per concern:

```
Compose UI  ──event──▶  ViewModel  ──suspend/Flow──▶  Repository  ──▶  data source
     ◀────StateFlow<UiState>────      ◀────DataResult<T>────
```

- **UI state is a sealed interface** (`HomeUiState`), not a bag of booleans.
  Illegal states are unrepresentable and `when` is exhaustiveness-checked.
- **Errors are values, not exceptions.** Repositories return
  `DataResult<T>`; exceptions are caught at the repository edge and mapped to a
  `DataError`. Nothing above `:core:data` sees a raw `Throwable`. Adding an error
  case breaks compilation at every site that must handle it — this is the closest
  Kotlin gets to Rust's `Result`, and the reason it is enforced by convention here
  rather than by the compiler.
- **Dispatchers are injected**, never referenced statically, so the data layer is
  testable on the JVM without Robolectric.
- **Navigation routes are `@Serializable` types**, not strings. Arguments are
  constructor parameters the compiler checks.

## Build configuration

Every version lives in `gradle/libs.versions.toml`. Every shared build setting
lives in `build-logic/` as a convention plugin. A module's `build.gradle.kts`
should be its namespace and its own dependencies — nothing else.

| Convention plugin | Applies |
|---|---|
| `base.android.application` | AGP application, Kotlin, R8, build types |
| `base.android.library` | AGP library, Kotlin, unit-test options |
| `base.android.compose` | Compose compiler, BOM, tooling (debug-only) |
| `base.hilt` | Hilt via KSP |
| `base.android.feature` | all of the above + navigation + `:core:` deps |

| `base.jvm.library` | pure-Kotlin module, no Android |
| `base.room` | Room via KSP, schema export to `schemas/` |

Three build types:

| Type | What it is | When |
|---|---|---|
| `debug` | debuggable, unminified, `.debug` app id | writing code |
| `release` | minified, shrunk, the shipping app | shipping |
| `fast` | `release` settings under the **`.debug` app id** | using it, and measuring it |

`fast` exists because a debug build is not the app: it renders at roughly 11ms a
frame against release's 7ms, which on a 120Hz screen is the difference between
smooth and not. Sharing the debug app id means `installFast` upgrades the debug
app in place and keeps the training log, so the same install can be measured,
lived with, and swapped back to `installDebug` when something needs a debugger.

Adding a feature module:

1. `mkdir -p feature/foo/src/main/kotlin/...`
2. `build.gradle.kts` → `plugins { alias(libs.plugins.base.android.feature) }` + namespace
3. `include(":feature:foo")` in `settings.gradle.kts`
4. Add its `fooSection()` to `AppNavHost`

## Observability

Sentry, wired for a single-user app where losing a report matters more than
quota. Full options and the reasoning for each are in `SentryInitializer`.

- **Started by hand** in `MainApplication.onCreate`, before `super.onCreate()`,
  so a Hilt graph failure is still reported. Manifest auto-init is off — it
  cannot carry the redaction callbacks or build-dependent sampling.
- **`Telemetry` is the app-wide interface.** `:core:observability` is the only
  module allowed to import `io.sentry`. Features and repositories inject
  `Telemetry`, which is what makes "was this reported?" a unit-testable question.
- **`DataGuard` closes the reporting hole.** Repositories catch every `Throwable`
  and return `DataError.Unexpected`, so none of them ever reach the crash
  handler. `DataGuard` maps *and* reports at that edge, splitting expected
  failures (a uniqueness violation) from bugs, and rethrowing cancellation.
- **Auto-instrumentation** comes from the Gradle plugin: a span per Room query,
  file I/O, Compose navigation, and `android.util.Log` at WARNING+ as structured
  logs. Screen transactions come from `withSentryObservableEffect` in
  `AppScaffold`.
- **Privacy.** `sendDefaultPii` is off; `TelemetryScrubber` strips hostnames, IPs
  and every URL query string before send; session replay records only on error
  and masks all text and images. Reporting is switchable in Settings
  (`TelemetryConsent`), and off means the SDK is never started.

Environment separation is by build type — `debug` vs `production` — so a run on
a developer's desk can never be mistaken for a real device.

### Release uploads

`SENTRY_AUTH_TOKEN` (an org auth token, env var only) enables ProGuard mapping
and source-context upload. Without it those steps are skipped and the build still
succeeds, so no contributor needs a Sentry account. The DSN is not a secret and
lives in `gradle.properties`; override it with the `SENTRY_DSN` env var, or set
it empty to build a variant that reports nothing.

Org `memyselfi-0g`, project `kotlin`.

## Backups

Two destinations, one format. `BackupRepository` produces the whole database as
one JSON document and restores it by replacing everything; where that document
goes is the only difference between them.

- **Google Drive** — `:core:drive`, one tap, and the destination that survives a
  phone that is lost rather than replaced on purpose. Files go to Drive's
  `appDataFolder`: per-app, per-account, invisible in the Drive UI, and
  therefore not something a tidy-out deletes six months from now. The last
  `DriveBackupStore.KEEP_BACKUPS` are kept and the restore picker lists them, so
  noticing on Thursday that Tuesday's data was wrong is recoverable.
- **A file** — the Storage Access Framework, unchanged. The escape hatch: it
  needs no account, no network and no Google, and it is what makes the data
  genuinely portable.

Restore replaces everything and asks first, from either source.

### Why the Drive stack looks like this

- **`drive.appdata`, and nothing wider.** It is a *non-sensitive* scope, so this
  needs no OAuth app verification, no privacy-policy review and no third-party
  security assessment. `drive` or `drive.readonly` would have needed all three.
- **`AuthorizationClient`, not `GoogleSignIn`.** The latter is deprecated, and
  the Credential Manager that replaced it issues identity tokens, not access
  tokens for a scope. This is the one supported path left.
- **`HttpURLConnection`, not `google-api-services-drive`.** That artifact drags
  in the whole legacy Google API client stack plus Guava to do what is, over the
  wire, four REST calls. See `DriveApi`, and `LinkPreviewFetcher` before it.
- **No token is stored.** Play services caches the grant and mints a fresh
  access token as the old one ages out, so every action asks it again rather
  than keeping a second, staler copy of the answer.

### One-time Google Cloud setup

Nothing in the tree identifies the app to Google — an Android OAuth client is
matched by package name and signing certificate, so there is no client id, no
secret and no `google-services.json` to keep out of git.

1. Create a project at <https://console.cloud.google.com>, and enable the
   **Google Drive API** under *APIs & Services → Library*.
2. Under *APIs & Services → OAuth consent screen*, pick **External**, fill in
   the app name and your own email, and add the `.../auth/drive.appdata` scope.
   Add your Google account under **Test users**.
3. Under *Credentials → Create credentials → OAuth client ID → Android*, create
   **two** clients, both with the debug keystore's SHA-1 (every build type here
   is signed with it, including `release`):

   | Package name | Build types |
   |---|---|
   | `dev.xrob0t.base.debug` | `debug`, `fast` |
   | `dev.xrob0t.base` | `release` |

   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore \
     -alias androiddebugkey -storepass android -keypass android
   ```

If Google starts asking for consent on every backup, move the consent screen
from *Testing* to *In production*. Test-mode grants expire after seven days;
publishing does not require verification, because the scope is non-sensitive.

## Domain rules

- An **exercise variant** is a row with a non-null `parentId`, nested exactly one
  level. Each variant keeps its own history and can override muscle emphasis.
- **Muscles are a fixed enum** grouped by region, so weekly volume per muscle
  group stays a real aggregate rather than string matching.
- `Exercise` is **always valid**: its constructor is internal and
  `@ConsistentCopyVisibility` makes `copy()` internal too. User input becomes a
  domain object only through `ExerciseDraft.validate()`.
- Uniqueness is enforced by a **DB index** on `(name, parent_id)`, not a
  pre-insert check — the latter is a race.

## Before shipping

- [ ] Replace the debug `signingConfig` in `AndroidApplicationConventionPlugin`
      with a real release key (loaded from an untracked `keystore.properties`).
- [ ] Replace the placeholder launcher icon in `app/src/main/res/`.
- [ ] Decide on `dynamicColor` in `AppTheme` — on by default here.
- [ ] Set `SENTRY_AUTH_TOKEN` in CI so release builds upload their ProGuard
      mapping — without it, release stack traces arrive minified.
- [ ] Add a baseline profile module (`androidx.baselineprofile`) — typically
      20-30% faster cold start for the cost of one Gradle module.
- [ ] Add crash reporting and a real data source to `:core:data`.
