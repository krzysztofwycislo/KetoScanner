---
parent: "[[Server]]"
order: 3
---
# General

Kotlin with Ktor and Postgres in Docker, on one machine in the EU reached only through a Cloudflare Tunnel. Logs hold no personal data.

## Technology

Kotlin with Ktor, PostgreSQL, Flyway and jOOQ, in Docker. Dev on the PC and production; no staging.

- Folder `server/`. Every build and check runs on the PC; GitHub only holds the code.

## Hosting and security

One machine at netcup in the EU, reached only through a Cloudflare Tunnel, so it opens no port. Cloudflare does HTTPS, caching and rate limits.

- Address for the app: `api.carbpeek.app`.
- No secrets in the repository; real settings live only on the machine.

## Privacy

Logs never hold report texts, photos, app IDs or full IP addresses. Personal data lives only in the reports and their photos.

## Next

Going live, the admin console's sign-in, and later ratings on the server and lookup counts without any user ID.
