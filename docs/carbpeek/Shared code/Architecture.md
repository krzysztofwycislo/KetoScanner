---
parent: "[[Shared code]]"
order: 3
---
# Architecture

Plain Kotlin modules used by the app and the server: the API contract with golden JSON files, and shared test products.

Section numbers stay as they were in the single architecture document: 0 is the note Repository, 1 to 11 the mobile app, 12 the server and 13 the shared code.

## 13. Shared modules (shared/)

- Its own Gradle build: plain Kotlin/JVM now and KMP after the KMP move, never AGP. Included by the mobile and server
  builds and consumed by coordinates (section 0).
- Build layout: `shared/settings.gradle.kts` reads the root catalog and includes the modules; each module sets
  `group = "app.carbpeek.shared"` and compiles to bytecode 17 (no toolchain), because the app (JVM 17) consumes it.
  There is no `build-logic` until a second module (`shared/analysis`) needs the same setup.
- Golden JSON files live in the module's `src/test/resources/golden/v1/` and are read from the test classpath by a
  small test helper (the only JVM API use in `shared/`; it moves to `jvmTest` at the KMP move).
- `shared/fixtures/parity/<barcode>/` holds real products as test data, three files each: `export.json` (the line of the
  Open Food Facts export), `openfoodfacts.json` (the API's answer) and `server.json` (what our server must answer). The
  server's `SourceParityTest` turns the first two into the third; the app's checks that both clients give an equal
  `Product`. A change of either Open Food Facts converter is made in both. Contributor names are never committed: the
  export line keeps only the keys the server reads.
- The KMP rules of section 1 apply in full: no `java.*` where a Kotlin API exists, no Android, `kotlin.test` only.
- Allowed libraries are KMP ones (kotlinx.serialization, kotlinx.coroutines, kotlinx-datetime). Never Ktor server,
  jOOQ, Logback, Koin-Ktor or anything else JVM-only.
- Modules (`shared/analysis` is only planned):
  - `shared/contract`: `@Serializable` DTOs, the error envelope, header names, API paths, barcode normalisation
    (by length, without check digits, because real codes exist that have none), golden JSON tests;
  - `shared/analysis`: the analysis engine, moved from `mobile/feature/analysis/domain`.
- DTOs are not app or server domain models: the app maps them in its data layer, the server in `http/`.
