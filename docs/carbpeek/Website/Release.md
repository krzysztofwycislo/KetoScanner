---
parent: "[[Website]]"
order: 2
---
# Release

Every push of `master` goes live on Cloudflare Pages, without a build step.

## Cloudflare Pages

Every push of `master` goes live from the folder `web/`, with no build step. Only the owner pushes.

## Caching

Browsers keep the stylesheet for a day and pictures for a week, so a style change gets a new version number in the stylesheet link.
