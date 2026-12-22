---
parent: "[[Infrastructure]]"
order: 5
---
# Healthchecks.io

Alerts when the nightly backup and product update fail or don't run, and when the photo space is 80% full. It also alerts when the server stops answering: every 5 minutes the server asks its own `/health` through Cloudflare and pings it on 200. Set up when the server goes live.
