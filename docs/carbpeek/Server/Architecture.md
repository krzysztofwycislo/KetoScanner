---
parent: "[[Server]]"
order: 4
---
# Architecture

Routes, services and repositories in one Ktor build; jOOQ on Postgres, versioned API paths, privacy rules and hosting behind Cloudflare.

Section numbers stay as they were in the single architecture document: 0 is the note Repository, 1 to 11 the mobile app, 12 the server and 13 the shared code.

## 12. Backend (server/)

Rules for the Ktor server.

### Build
- A separate JVM-only Gradle build with one Gradle project, no `build-logic`, and versions from the root catalog
  (`gradle/libs.versions.toml`). It includes `shared/` with `includeBuild("../shared")`.
- Java 21 toolchain (`kotlin { jvmToolchain(21) }`, needed by jOOQ 3.21), provisioned by the foojay resolver settings
  plugin when the machine has no JDK 21. Gradle itself may still run on JDK 17.
- JVM-only libraries are fine. The server never depends on a mobile module.
- The image is built from `installDist` (the `application` plugin) by `server/Dockerfile` (build context: repo root,
  ignore file `server/Dockerfile.dockerignore`), runs as a non-root user and has a `HEALTHCHECK` on `/health`.
  `server/docker/compose.dev.yml` runs the dev Postgres, and the server too with `--profile server`; it binds ports
  only to `127.0.0.1`. The image is built on the PC and not pushed anywhere yet.

### Package layout
Reference layout under `server/src/main/kotlin/app/carbpeek/server/`. A package is created when it is first needed.

| Package | Holds |
|---|---|
| `Application.kt` | `main`, plugin install, Koin start, routing |
| `config/` | Typed config |
| `http/` | Routes per feature, `StatusPages`, headers, request id |
| `common/` | `Outcome` and `ServerError` |
| `product/`, `report/` | Per feature: service, repository, and source clients or storage |
| `product/openfoodfacts/` | The server's own copy of the Open Food Facts client and mapping |
| `product/importer/` | The bulk product import: `ProductImporter`, its repository and the dump interface |
| `admin/` | Admin routes and services, if needed |
| `db/` | `DataSource`, jOOQ `DSLContext`, transaction helper |
| `jobs/` | CLI entry points: import, export, backup check |

Flyway migrations live in `server/src/main/resources/db/migration/`.

### Layering
- `http` -> service -> repository or client.
- Routes only parse and validate input, map DTO <-> domain, and pick status codes.
- Services hold the logic, use no Ktor types, and are tested without Ktor.
- Repositories are the only jOOQ users and return domain models, never jOOQ records.
- Outbound clients (Open Food Facts, later FDC, object storage) sit behind interfaces so services can be tested with
  fakes. An interface is for a boundary, as in section 3.

### DI
- Koin with its Ktor plugin (`koin-ktor`, same BOM as the app).
- One Koin module per feature package, plus one for config and db. Constructor injection, `singleOf`/`factoryOf` style
  as in section 4.
- Tests build classes directly or swap Koin modules.

### Errors
- Services return a result type (`Outcome`-style). It is the server's own: `core:common`'s `Outcome`/`AppError` model
  app UI errors and do not move to `shared/`. `common/Outcome.kt` holds `Outcome` (`Success`,
  `Failure`) and the sealed `ServerError` (`NotFound`, `InvalidRequest`, `Unavailable(retryAfter)`, `Internal` for a
  failed job). Repositories
  and clients log expected failures and return them, they do not throw them.
- A route sends a deliberate error by throwing `ErrorResponseException` (`http/ErrorHandling.kt`). It never responds
  with a bare 404 status, because the `status(NotFound)` handler would replace its body.
- Every error envelope has `Cache-Control: no-store`, unless the route gives another value (a product that is not
  found).
- One `StatusPages` setup maps domain errors and unhandled exceptions to the error envelope
  `{"error":{"code":"...","message":"...","requestId":"..."}}`.
- Codes are stable strings:

  | Code | Status |
  |---|---|
  | `NOT_FOUND` | 404 |
  | `INVALID_REQUEST` | 400 |
  | `PAYLOAD_TOO_LARGE` | 413 |
  | `UPGRADE_REQUIRED` | 426 |
  | `RATE_LIMITED` | 429, with `Retry-After` |
  | `UNAVAILABLE` | 503, with `Retry-After` |
  | `INTERNAL` | 500 |

- Ktor's own 405, 406 and 415 answers also use the envelope with `INVALID_REQUEST`, keeping their status.
- `message` is for logs and is never shown to users.
- No response body ever contains a stack trace, an exception message from a library, or a secret.

### API compatibility
- Paths are versioned (`/v1/...`). Within a version only additive changes are allowed: new optional fields, new
  endpoints, new enum values.
- Removing or renaming anything means `/v2`, served in parallel until no supported app version uses `/v1`.
- The app decodes with `ignoreUnknownKeys = true`, `explicitNulls = false` and `coerceInputValues = true`, and every
  enum it decodes has an `UNKNOWN` fallback. Exception: `ProductNutriScore` is nullable with the default `null`, so an
  unknown score decodes to "no score".
- The app sends `X-App-Version-Code`. The version gate is the application plugin in `http/AppVersionGate.kt`, installed
  before the rate limits, so a refused call does not count against them. It covers every route except `/health` and
  `/v1/meta`, including routes added later:
  - no header: the call passes (curl, the health check, tools);
  - a header that is not a whole number of 0 or more: 400 `INVALID_REQUEST`;
  - below `MIN_SUPPORTED_VERSION_CODE`: 426 `UPGRADE_REQUIRED` with `no-store`.
- The minimum is raised by changing `MIN_SUPPORTED_VERSION_CODE` and redeploying (decided 2026-12-11). `/v1/meta` shows it.
- Cloudflare answers cached product GETs without reaching the server, so an old app gets no 426 on a cache hit. The app
  therefore also reads `minSupportedVersionCode` from `/v1/meta`. The gate never adds `Vary` or another
  version-dependent header to cached answers.
- Request and response DTOs live only in `shared/contract`. JSON is camelCase, with units in
  ambiguous names (`carbohydratesPer100g`).
- Every endpoint has golden JSON files in `shared/contract`. Existing golden files change only additively.

### A second API version
Described only; nothing of it is built.
- v1 DTOs stay in `app.carbpeek.shared.contract`. A `/v2` adds only the DTOs that differ, in
  `app.carbpeek.shared.contract.v2`, and reuses the rest. Its golden files go into `golden/v2/`. `ApiPaths` gets `V2`
  constants next to the v1 ones.
- On the server the v1 routes and their mappers stay in `http/`; v2 routes and their mappers go into `http/v2/` and map
  the same domain models. Services and repositories have no version.
- `/health` stays unversioned. The version gate covers both versions; `/v1/meta` stays exempt.
- `/v1` is served until the share of `/v1` requests in the server log is near zero, and at least 3 months after the
  first app release that uses `/v2`. Removing it is a task of its own.

### Headers
- `X-App-Version-Code`: app -> server, on all calls.
- `X-Install-Id`: a random UUID from the device, sent only on report calls, never on product reads.
- `X-Request-Id`: server -> app, and in every log line.
- `Cache-Control`: set by the server on product GETs and on every error envelope.
- Products, reports and errors are sent with `respondJson`, which encodes the body first, then sets `Cache-Control`, then
  uses `respondText`: content negotiation could turn the answer into a 406 that keeps the cache header. They send no
  `X-RateLimit-*` headers.
- Product responses depend only on the path (no cookies, no install id, empty `Vary`) so Cloudflare can cache them.

### Database
- Postgres 18 (`postgres:18`, the same image in Compose, tests and codegen; set once as `postgresImage` in
  `server/build.gradle.kts`), changed only through Flyway migrations (`V<n>__<name>.sql`, run on server start before
  the port is bound). Flyway's history table stays in `public`.
- Never edit a migration that is committed.
- Renames and drops use expand/contract, and each migration stays compatible with the previous server version for one
  deploy, so a rollback works.
- Every table has a primary key and `created_at timestamptz`. All times are UTC `timestamptz`.
- Schema `products` holds data derived from Open Food Facts and our corrections to it (ODbL). Schema `app` holds our own
  data (reports, installs, photo metadata). No foreign key from `products` to `app`, and no `app` data copied into
  `products`.
- jOOQ uses the Kotlin generator. Generated code lives in `server/src/generated/jooq` (package
  `app.carbpeek.server.db.generated`), is committed together with the migration that produced it, and is never
  hand-edited. It is regenerated only by `./gradlew -p server generateJooq` (needs Docker): a forked `JavaExec` over the
  `jooqCodegen` source set that starts a Testcontainers Postgres, applies the migrations and runs the generator. No
  other task depends on it. Before a server change is approved it is run again, and the generated code must not change.
- Generated code is exempt from the formatting (120 columns) and no-comments rules.
- `Database.transaction` has the signature `suspend fun <T> transaction(block: DSLContext.() -> T): T`: the block does
  not suspend, so no pooled connection is held across a suspension.
- The Hikari pool has `connectionTimeout` 2 s and `validationTimeout` 1 s, so `/health` answers within about 2 s when
  the database stops answering.
- Queries have two limits, set in `createDataSource`: Postgres cancels a statement after 2 s (`statement_timeout`, the
  connection stays usable), and the driver gives up on a silent database after 5 s (`socketTimeout`). Flyway gets its
  own connection from the URL, not from the pool, so migrations have neither limit.
- Bulk jobs (the Open Food Facts import) use their own small pool from `createImportDataSource`, without the 2 s
  statement limit and with a 10-minute socket limit, and start their own Koin application without Ktor.
- Import jobs (`import-full`, `import-update`) hold a Postgres session advisory lock (`PostgresImportLock`) on their own
  connection for the whole run; a second import fails at once with exit code 1. This connection is held across
  suspensions on purpose; the rule above is for the request pool.
- The import upsert writes a row only when the stored one is live or its content or last change differs. Dead rows are
  left to Postgres' autovacuum; the import runs no VACUUM of its own (decided 2026-12-11).

### Concurrency
- Suspend all the way.
- Blocking JDBC and object-storage calls run only inside `withContext(Dispatchers.IO)`, in the `db` or storage code.
- The server may use `Dispatchers` directly; the `AppDispatchers` rule of section 4 is for the app.
- Work that outlives a request (shared Open Food Facts calls, background refreshes) runs in the server-owned
  `CoroutineScope` of `productModule`.
- Open Food Facts documents a limit of 15 product reads per minute and IP address and may ban an address that reaches
  it (read on 2026-11-24). `RequestBudget` counts our calls in a sliding window of 60 seconds
  (`OFF_REQUESTS_PER_MINUTE`, default 10); background refreshes may use only half of it. The client follows no
  redirects, so one fetch is one request.

### Config and secrets
- Environment variables only, read once at startup into typed config data classes in `config/`. No other code reads the
  environment or `ApplicationConfig`.
- `server/.env.example` lists every variable with a dummy value.
- No secret in git, logs, error bodies or the app. Keys for keyed sources live on the server.

### Hosting and edge
- netcup VPS in the EU (decided 2026-11-24). The server and Postgres run as Docker containers with Docker
  Compose. There are two environments: dev on the PC and production. No staging (decided 2026-11-26); `ENVIRONMENT`
  is `dev` or `prod`.
- Deploy from the PC, no GitHub Actions and no registry (decided 2026-12-16): `server\deploy\deploy.ps1` tests and builds
  the commit of the local `master`, copies the image with the deploy files over SSH, and `deploy.sh` starts it under a
  lock. Every version keeps image, Compose file and scripts together in `/srv/carbpeek/releases/<commit>/`; `current`
  points to the running one, `previous` names the one before. An unhealthy version brings the running one back by
  itself; `-Rollback` starts the previous one. A deploy takes a backup first when the database runs.
- Production files on the server: `/srv/carbpeek/.env` (all settings, read by Compose and the scripts; each container
  gets only its own variables) and `/srv/carbpeek/age.key`. Copies of both live only in the owner's password manager.
- A systemd timer runs `nightly.sh` at 02:30 UTC: an age-encrypted `pg_dump` without the product rows to an R2 bucket
  in the EU jurisdiction (daily 14 days, weekly 56 days, by bucket rules), then `import-update`, then a photo space
  check. Each pings Healthchecks.io. A second timer runs `server-up.sh` every 5 minutes: it asks the public `/health`
  through Cloudflare and pings Healthchecks.io only on 200. `restore-check.sh` proves a backup.
- Code and scripts use no provider-specific APIs or tooling, so the host can change.
- Clients talk only to Cloudflare: DNS, TLS, cache rules for product GETs, WAF and rate limiting.
- A `cloudflared` container (Cloudflare Tunnel) connects the origin to Cloudflare. The host opens no inbound HTTP ports,
  and Compose publishes no port of the server or Postgres on a public interface.
- Only because of that, the server takes the client IP from `CF-Connecting-IP` and never from `X-Forwarded-For`.
- Report photos go to Cloudflare R2 (S3-compatible) behind `ReportPhotoStorage`. Dev and the integration tests run the
  same code against an S3Mock container, which doesn't check signatures.
- Admin routes are mounted only on the admin host, which sits behind Cloudflare Access, and the server also validates
  the `Cf-Access-Jwt-Assertion` JWT. Admin routes are never reachable on `api.carbpeek.app`.
- App abuse protection is the Ktor `RateLimit` plugin (per IP, and for reports also in total; never per install id,
  because a sender can invent a new one) and, when needed, Play Integrity on report submission. No other challenge or
  captcha service is used for the app.
- `POST /v1/reports` takes the report and its photos in one multipart request. It needs `Content-Length`, because Ktor
  doesn't notice a body that was cut off without it. At most 8 are read at once, each within 120 s. The same report id
  is stored once, and changed content under a known id is not stored.
- All stored report photos together may take `REPORT_PHOTOS_MAX_GB` (default 50). The server adds up `photo_bytes` of
  `app.report` before it stores a new report: above the limit it answers 503 and stores nothing, from 80% on it logs a
  warning.

### Logging
- SLF4J with Logback and the request id (generated by the server, `X-Request-Id`) in the MDC of every line. Plain text,
  kept by Docker's `local` log driver (10 files of 50 MB per container); no log shipping.
- Never log request bodies, photos, install ids, full IP addresses or secrets. Passwords and keys in `config/` have the
  type `Secret`, which prints as `***`; `.value` is read only where a library needs it.

### Privacy
- Personal data (install ids, report text, photos) lives only in schema `app` and object storage.
- The app removes metadata from photos. The server doesn't strip it: it refuses a photo with EXIF, XMP or IPTC.
- Every new kind of stored personal data gets a retention period in the plan that adds it. Reports with their install
  id are deleted by the server (`ReportCleaner`) 60 days after they were sent, and their photos by a lifecycle rule of
  the bucket (decided 2026-12-16).

### Testing
- `kotlin.test` assertions, hand-written fakes, no Mockito, names like `` `when <condition> then <expectation>` ``.
- Layers:
  - pure logic: plain unit tests;
  - routes, serialization, error mapping and headers: Ktor `testApplication` with fake services;
  - outbound clients: Ktor `MockEngine`;
  - repositories and migrations: Testcontainers Postgres, same major version as production;
  - API contract: golden JSON files in `shared/contract`;
  - the same product from both sources: `SourceParityTest` with `shared/fixtures/parity` (section 13).
- Tests that need Docker live in the `integrationTest` JVM test suite (`server/src/integrationTest`, JUnit 4 like
  `test`), run with `./gradlew -p server integrationTest`. `check` and `build` do not depend on it, so they work
  without Docker. It sees `internal` server code and gets the Postgres image through the `carbpeek.postgresImage`
  system property.

### Code style
In the server coding rules that the coders follow.

---
