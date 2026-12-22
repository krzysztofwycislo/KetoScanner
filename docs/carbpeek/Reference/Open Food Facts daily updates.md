---
parent: "[[Reference]]"
order: 3
---
# Open Food Facts daily updates

How the daily change files of Open Food Facts work, how the monthly reload is scheduled, and what the ODbL asks of our copy.

Checked on 2026-11-30, for the daily updates and the monthly reload, with the
index, HEAD requests of every listed file, a 1 MB range of the newest file and Open Food Facts' data page
(https://world.openfoodfacts.org/data). Adds to the note "Open Food Facts exports".

## Daily change files
- List: `https://static.openfoodfacts.org/data/delta/index.txt`, plain text, one file name per line, **newest first**,
  13 lines on 2026-11-30, rewritten when a new file appears (Last-Modified 06:33:40 UTC that day). No redirect.
- File: `https://static.openfoodfacts.org/data/delta/<name>`, served by static.openfoodfacts.org itself (no S3
  redirect, `Accept-Ranges: bytes`).
- Name: `openfoodfacts_products_<first>_<last>.json.gz`, UNIX seconds of the first and the last change in the file.
  The series is contiguous: the `<last>` of one file is the `<first>` of the next. A change at exactly that second may
  be in both files; the "not older" rule makes that harmless.
- Written once a day between 06:31 and 06:49 UTC (13 files seen). Data page: "Daily delta exports are provided for the
  previous 14 days".
- Size: 18.1 MB to 48.2 MB compressed (median about 25 MB). The 1 MB range gave 311 complete lines, so a file holds
  roughly 5,000 to 15,000 changed products (all countries).
- Lines: the same JSONL product document as the full export. Order is roughly newest change first, not sorted by code.
  `product_type` was `food` on all 311 sampled lines; 9 lines had the state `en:empty`; no line has a `deleted` field.
- **Deleted products never appear.** Data page, verbatim: "the delta files cannot tell you about deleted products. To
  remove deleted products from your database, you will need to import the full MongoDB dump." Only a full reload finds
  them.
- **static.openfoodfacts.org answers HTTP 429 to quick bursts.** 13 HEAD requests within a few seconds were answered,
  the 14th and every request right after got 429 (no `Retry-After` header seen). A catch-up of several files must pause
  between files and treat 429 as a failure of that run.
- The full export is rewritten at about 05:30 to 05:45 UTC (Last-Modified "Mon, 30 Nov 2026 05:28:43 GMT" on
  2026-11-30, 05:41:49 on 2026-11-26).

## Growth of `products.product` on a reload (options compared)
- Measured: the third full run rewrote every row and the table grew from 1,403 MB to 1,902 MB, because an update writes
  a new row version and the old one stays until VACUUM.
- Chosen: **skip unchanged rows.** The upsert updates a row only when the stored row is live, or when the incoming
  content differs (`row(...) is distinct from row(excluded...)`, all data columns and `source_modified_at`, not
  `fetched_at` or `imported_at`). A reload after daily updates then writes only the few products that changed since,
  and a mapping change in our code still reaches every row once. Plain `VACUUM (ANALYZE)` after each full run makes the
  space of removed and replaced rows reusable without locking lookups.
- Rejected: `VACUUM FULL` after the reload (takes an exclusive lock on the table for minutes, so lookups stop); loading
  into a fresh table and swapping (double disk, all indexes rebuilt, live rows written during the load must be merged,
  more code); relying on autovacuum alone (works, but the rewritten 2.8 million row versions still double the table
  first).
- A table that is already bloated (only the dev database on the PC) shrinks only with a one-time `VACUUM FULL` by hand.
  Production starts empty.

## Scheduling on the VPS (design for the go-live work; not code of this task)
Fits the go-live plan of 2026-11-30 (Compose project `carbpeek` in `server/deploy/`, wrapper `carbpeek-compose.sh`,
systemd timers, Healthchecks.io heartbeats, the server pulls deploys):
- One command does everything: `carbpeek-server import-update` applies the due daily files and, when due, first the
  full reload (monthly, or after a gap). So there is one timer, one heartbeat and no separate monthly job.
- `server/deploy/import.sh`: pings `<IMPORT_HEARTBEAT_URL>/start`, runs
  `flock -w 3600 <state>/ops.lock carbpeek-compose.sh run --rm -T server import-update`, then pings
  `<IMPORT_HEARTBEAT_URL>/<exit code>` (Healthchecks.io treats 0 as success, anything else as failure), each with
  `curl -fsS -m 10 --retry 3`. `deploy.sh` takes the same lock with `flock -n` and skips that cycle while an import runs,
  so a deploy never recreates Postgres under a running import and the import never starts in the middle of a deploy.
- `carbpeek-import.service` (oneshot, `EnvironmentFile=/srv/carbpeek/.env`, `TimeoutStartSec=3h`) and
  `carbpeek-import.timer` (`OnCalendar=*-*-* 07:30:00 UTC`, `Persistent=true`, `RandomizedDelaySec=10m`): after Open
  Food Facts writes its files (full about 05:40, daily about 06:30 to 06:50) and far from the backup at 03:30.
- Healthchecks.io check for the import: period 1 day, grace 3 hours (a reload takes about 30 minutes plus the delay).
- The run uses the deployed image tag (`state/server-tag.env`), so the job's migrations are always those of the running
  server; the risk accepted on 2026-11-30 (a newer image migrating under an older server) cannot happen through the
  timer. Flyway's own lock keeps a job and a starting server from migrating at the same time.
- The backup's `pg_dump` should add `--exclude-table-data=products.import_seen` (it is empty outside a reload anyway).
- Memory: the import container gets the server service's limit (1536 MB, heap about 1.1 GB); measured peak 740 MiB.

## ODbL: what the licence asks of us (not legal advice)
- Open Food Facts: database under ODbL 1.0, contents under DbCL, images under CC BY-SA.
- **Attribution (ODbL 4.2, 4.3):** any public use of the database or a produced work must name it, for example
  "Contains data from Open Food Facts, available under the Open Database License". Already done: the app's About screen
  (`about_data_source`) and the website footer and legal page.
- **Share-alike (ODbL 4.4, 4.6):** our `products` schema is a derivative database (a selection of EU food products,
  mapped, with live fetches added). Using it publicly (the app shows it, the API serves it) means we must offer, in a
  machine-readable form, either (a) the entire derivative database, or (b) "a file containing all of the alterations
  made to the Database or the method of making the alterations to the Database (such as an algorithm), including any
  additional Contents".
- Today every row comes from Open Food Facts through our public code (the GitHub repository), with no content of our
  own. Option (b), publishing the method (the source code at the deployed commit and the name of the Open Food Facts
  export it reads), is likely enough until our own content exists. The first own content is "corrections from reports";
  from then on we should publish the derivative database, or at least the
  corrections, under the ODbL.
- Open Food Facts also asks (not a licence term) to send corrections back to it through its API.
- Options for a full export when it is needed: a monthly gzip JSONL of `products.product` (about 2.8 million rows, an
  estimated 300 to 500 MB compressed) in a public R2 bucket or under `carbpeek.app/data/`, with a README naming the
  licence and the source. Still to decide: option (a) or (b) now, where to publish, how often.
