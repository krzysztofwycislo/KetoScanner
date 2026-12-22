---
parent: "[[CarbPeek]]"
order: 10
color: "#607d8b"
---
# Repository

One repository with a folder per part, each its own Gradle build run with the root wrapper; every build and check runs on the PC.

Section numbers stay as they were in the single architecture document: 0 is the note Repository, 1 to 11 the mobile app, 12 the server and 13 the shared code.

How CarbPeek is structured: modules, layers, and the pattern every screen follows. This document describes the code
as it is. New screens, new modules and anything rewritten follow it. A plan that has to deviate says so, with the reason.
Sections 1 to 11 describe the Android app in `mobile/`, section 12 the server in `server/`, and section 13 the shared
code in `shared/`.

The main constraints behind it:

- **Kotlin Multiplatform (KMP) readiness.** The app is Android-only and has no KMP plugin yet, but code is written so that
  everything outside the Android-only zones (section 9) can move to `commonMain` without rewrites.
- **Koin** for dependency injection.
- **Compose-only UI** with Navigation Compose.
- **A small app with one developer.** Few modules, little ceremony.

`Foo` and `mobile/feature/foo` are placeholders. Library versions are not fixed here; the analyst checks the current stable
version (and its KMP support) when planning.

---

## 0. Repository layout

The repository holds every part of the product, one top-level folder per part:

| Folder | Holds | Build |
|---|---|---|
| `mobile/` | The Android app: `app`, `core/*`, `feature/*`, `carbpeekapi`, `openfoodapi`, `barcodescanner`, `photocamera`, and its `build-logic/` convention plugins | Its own Gradle build, `./gradlew -p mobile ...` |
| `server/` | The Ktor backend with Postgres, Flyway and jOOQ, today serving `GET /health`, `GET /v1/meta` and `GET /v1/products/{barcode}`; its `Dockerfile`, the dev Compose file in `server/docker/`, and production in `server/deploy/` (Compose file, deploy, backup and nightly scripts, runbook) | Its own Gradle build, `./gradlew -p server ...` |
| `shared/` | Code used by both the app and the server, today `shared/contract` (the API contract), and `shared/fixtures` (test data both read) | Its own Gradle build, `./gradlew -p shared ...` |
| `web/` | The static landing page for carbpeek.app | None, static files |
| `gradle/` | The Gradle wrapper and the one version catalog `libs.versions.toml`, used by `mobile`, its `build-logic`, `server` and `shared` | |
| `tools/` | Developer helpers, such as the barcode test page | None |

The repository root holds only what every part uses: the wrapper, `gradle/`, `.editorconfig`, and a thin
`settings.gradle.kts` with no projects that includes `mobile`, `server` and `shared` (`includeBuild`) so Android Studio
opens the root and shows all three. Its `gradle.properties` has only `org.gradle.*` settings for that IDE composite.

### Mobile
- `mobile/` is a complete Gradle build: its own `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`,
  `local.properties` and `build-logic/`, run with the root wrapper as `./gradlew -p mobile ...`. It reads the root
  version catalog (`../gradle/libs.versions.toml`). Gradle project paths are `:app`, `:core:common`, `:feature:...`.
- The address of our server is `carbpeek.serverUrl` in `mobile/gradle.properties`. A debug build takes
  `carbpeek.debugServerUrl` from `mobile/local.properties` (git-ignored) when it is set. Plain http is allowed only in
  debug, and only for `10.0.2.2` and `localhost`.
- The release build runs R8 (`optimization { enable = true }` in `mobile/app/build.gradle.kts`). Our rules are in
  `mobile/app/proguard-rules.pro`, only for what a library doesn't cover. An enum used as a route argument needs `@Keep`,
  because Navigation finds it by its class name. Until the release the build is signed with the local debug key.

### Server
- `server/` is a separate JVM-only Gradle build with its own `settings.gradle.kts`, run with the root wrapper as
  `./gradlew -p server ...`. It reads the root version catalog (`../gradle/libs.versions.toml`), so Kotlin and Ktor
  versions match the app. It does not use `build-logic`.
- It is outside the KMP rules of section 1: JVM-only libraries (Netty, Logback) are fine there.
- The server never depends on a mobile module, and no mobile module depends on the server. Code both need goes to
  `shared/`.
- The root composite includes it only so Android Studio shows and syncs it in the same window. Mobile commands
  (`-p mobile`) never run server tasks.
- `server/deploy/` holds everything production needs; its `README.md` is the runbook. Files there and the `Dockerfile`
  have LF line endings (`.gitattributes`).
- Rules: section 12.

### Shared
- `shared/` is its own Gradle build (`rootProject.name = "carbpeek-shared"`), run with the root wrapper as
  `./gradlew -p shared ...`. The server and the mobile build both include it (`includeBuild("../shared")`) and consume
  it by coordinates (`app.carbpeek.shared:contract`). It cannot be a project of the mobile build, because the server
  would then have to include the whole Android build.
- Plain Kotlin/JVM now and KMP after the KMP move, never AGP, so the server stays free of the Android SDK.
- It holds the server API contract (`shared/contract`) and later the analysis engine.
- Rules: section 13.

### Web
- `web/` holds static files with no build step.
- `web/` (landing page and privacy policy) is hosted on Cloudflare Pages at carbpeek.app, not on the server host.

### Builds and checks
GitHub only holds the code (decision "GitHub is only the code repository, no GitHub Actions", 2026-12-11). Every
build and check runs on the PC, before a change is approved.

---
