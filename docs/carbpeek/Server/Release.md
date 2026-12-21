---
parent: "[[Server]]"
order: 2
---
# Release

One command on the PC deploys `master`, with nightly backups and alerts.

## Deploy

One command on the PC tests, builds, copies and starts the commit of `master`, and goes back to the previous version if the new one isn't healthy.

## Backups

An encrypted database backup every night, before the product update.

## Monitoring

Alerts when the nightly job fails or doesn't run, when the photo space is 80% full, or when the server is down.

## Going live

The owner sets up Cloudflare, the storage buckets and the alert accounts, then runs the first deploy and the first import.
