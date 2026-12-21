---
parent: "[[Server/General]]"
order: 2
---
# Hosting and security

One machine at netcup in the EU, reached only through a Cloudflare Tunnel, so it opens no port. Cloudflare does HTTPS, caching and rate limits.

- Address for the app: `api.carbpeek.app`.
- No secrets in the repository; real settings live only on the machine.
