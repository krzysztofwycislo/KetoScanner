# CarbPeek production server

The production server runs Postgres, the CarbPeek server and a Cloudflare Tunnel with Docker Compose on one Ubuntu
machine. Nothing on it is reachable from the internet except SSH: the Tunnel connects out to Cloudflare, and Cloudflare
serves `https://api.carbpeek.app`.

A new version is built and tested on the PC from the local `master` and copied to the server with one command. The
server needs no git, registry or access to GitHub.

Nothing in this folder may hold an address, a host name, a user name, a key or a token. Real values live only on the
server (`/srv/carbpeek/.env`) and in the password manager.

## How it fits together

| Where | What |
|---|---|
| `/srv/carbpeek/.env` | All settings and secrets (root, mode 600), see `.env.example` |
| `/srv/carbpeek/age.key` | The key that encrypts and decrypts the backups (root, mode 600) |
| `/srv/carbpeek/releases/<commit>/` | Compose file and scripts of one version, image `carbpeek-server:<commit>` |
| `/srv/carbpeek/current` | Link to the running version |
| `/srv/carbpeek/previous` | The commit of the version before, used by a rollback |
| `/srv/carbpeek/lock` | Lets only one of deploy, nightly job and restore check run at a time |

The newest 3 versions, the current and the previous one are kept; older folders and images are deleted by the deploy.

Every night at 02:30 UTC the nightly job takes an encrypted backup of the database, then runs the Open Food Facts update
(`import-update`), then checks the space of the report photos. It reports to two Healthchecks.io checks.

Every 5 minutes a second timer asks `https://api.carbpeek.app/health` through Cloudflare and pings a third check,
"server up", only when it answers 200. A missing ping is the alert.

## Set up, once

Do these in order. Each step says why.

1. **Approve and merge.** The code is reviewed and merged into `develop`, then `develop` goes into `master`. Only
   `master` is deployed, and the upload limits for reports must be in the first version that goes live.
2. **Cloudflare R2.** Create two buckets, both with the jurisdiction "European Union" (it cannot be changed later): one
   for report photos and one for backups. Create one API token with "Object Read & Write" for each, limited to its
   bucket, and note its endpoint, access key and secret key. Add lifecycle rules: in the photo bucket delete `reports/`
   after 60 days; in the backup bucket delete `daily/` after 14 days and `weekly/` after 56 days. A stolen photo key
   then cannot reach the backups, and old data disappears by itself.
3. **Cloudflare Tunnel.** Create a Tunnel (Zero Trust, Networks, Tunnels, type Cloudflared) and copy only its token.
   Don't add a hostname yet: the server connects, but nobody can reach it.
4. **Monitoring.** In Healthchecks.io create three checks: "nightly job" and "photo space", each with a period of 1 day
   and a grace time of 4 hours, and "server up", with a period of 5 minutes and a grace time of 10 minutes. Copy their
   ping URLs.
5. **SSH from the PC.** Add an entry to `~/.ssh/config` on the PC, with your own values:

   ```
   Host carbpeek
       HostName <address of the server>
       User <your user on the server>
       IdentityFile ~/.ssh/<your key for the server>
       IdentitiesOnly yes
   ```

   `ssh carbpeek` must log in without a password prompt for the key. `sudo` may ask for your password.
6. **Prepare the server.** Log in with `ssh carbpeek` and run:

   ```
   uname -m
   sudo apt install age curl
   sudo install -d -m 755 /srv/carbpeek
   sudo sh -c 'umask 077 && age-keygen -o /srv/carbpeek/age.key'
   sudo install -m 600 /dev/null /srv/carbpeek/.env
   sudoedit /srv/carbpeek/.env
   ```

   `uname -m` must print `x86_64`, because the PC builds the image for that processor. Fill `.env` with every line of
   `.env.example` and the real values: a long random `DB_PASSWORD`, the Tunnel token, the photo bucket's endpoint, name
   and keys, the backup bucket's endpoint, name and keys, and the three ping URLs. Write plain `KEY=value` lines without
   quotes, spaces or `$`, because both bash and Compose read the file. Keep `REPORT_PHOTOS_MAX_GB=50` and
   `MIN_SUPPORTED_VERSION_CODE=0` unless you mean to change them.

   Save a copy of `/srv/carbpeek/age.key` (`sudo cat /srv/carbpeek/age.key`) and of every `.env` value in the
   password manager. Without the key the backups are useless when the server is lost, and without the `.env` values
   (above all `DB_PASSWORD` and the bucket keys) a new server can't be set up the same way.
7. **First deploy.** On the PC, run `server\deploy\deploy.ps1` (see below). The server starts, still invisible from
   outside.
8. **Timer and first import.** Install the nightly timer and start the job once by hand:

   ```
   sudo cp /srv/carbpeek/current/carbpeek-nightly.service /srv/carbpeek/current/carbpeek-nightly.timer /etc/systemd/system/
   sudo systemctl daemon-reload
   sudo systemctl enable --now carbpeek-nightly.timer
   sudo systemctl start --no-block carbpeek-nightly.service
   journalctl -u carbpeek-nightly.service -f
   ```

   On an empty database the job loads all products (about 30 to 40 minutes). systemd keeps it running when the SSH
   connection drops. The app takes "not found" from our server as final, so this comes before the hostname. When it is
   done, check that the full import succeeded:

   ```
   sudo /srv/carbpeek/current/compose.sh exec postgres psql -U carbpeek -d carbpeek -c "select kind, status, finished_at from products.import_run order by id desc limit 3"
   ```

9. **Restore check.** Run it once (see below). A backup counts only after a restore has worked.
10. **Cloudflare rules,** before the hostname:
    - a Cache Rule for hostname `api.carbpeek.app` and a URI path starting with `/v1/products/`: eligible for cache,
      edge and browser lifetimes from the origin;
    - the one free rate limiting rule for a URI path starting with `/v1/`: 100 requests in 10 seconds per IP, block
      for 10 seconds;
    - Bot Fight Mode off, and no Browser Integrity Check for `api.carbpeek.app`.

    That means less load on the server and no browser challenges for the app.
11. **Hostname.** In the Tunnel add the public hostname `api.carbpeek.app` with the service `http://server:8080`. Now
    the server is live.
12. **Checks:** `https://api.carbpeek.app/health` answers 200, `https://api.carbpeek.app/v1/meta` shows the deployed
    commit, a product asked twice shows `cf-cache-status: HIT` the second time (`curl -sI`), a port scan from outside
    finds only port 22, and one real report with a photo from the phone is stored in `app.report` and in the photo
    bucket.
13. **Server up timer,** after the hostname, because before it every run fails:

    ```
    sudo cp /srv/carbpeek/current/carbpeek-server-up.service /srv/carbpeek/current/carbpeek-server-up.timer /etc/systemd/system/
    sudo systemctl daemon-reload
    sudo systemctl enable --now carbpeek-server-up.timer
    systemctl list-timers carbpeek-server-up.timer
    ```

    Within 5 minutes the "server up" check in Healthchecks.io turns up.

The data processing agreements with netcup and Cloudflare must be concluded before anyone except you uses the server.

## Deploy

On the PC, in PowerShell, from any folder of the repository:

```
server\deploy\deploy.ps1
```

It takes the commit of the local `master`, whatever branch or changes the working copy has. It runs the shared and
server tests and the integration tests (Docker Desktop must run), builds the image, copies image and files to the server
and starts them there. If the database runs, a backup is taken first. If the new version doesn't become healthy within
5 minutes, its last log lines are shown, the version before starts again, and the command ends with an error. At the
end it asks `https://api.carbpeek.app/v1/meta` for the version; a different answer or none is only a warning.

A deploy is refused while the nightly job, a restore check or another deploy runs. Try again later.

**Connection lost** during a deploy: run the same command again.

## Roll back

```
server\deploy\deploy.ps1 -Rollback
```

Starts the previous version with its own image and files, and makes the one that ran the previous one. Running it again
goes forward again. No backup is taken. Database changes of the newer version stay; each migration is compatible with
the version before.

## Logs and Compose

`compose.sh` runs Docker Compose with the files and settings of the current version:

```
sudo /srv/carbpeek/current/compose.sh ps
sudo /srv/carbpeek/current/compose.sh logs --tail 200 server
sudo /srv/carbpeek/current/compose.sh logs --tail 200 cloudflared
journalctl -u carbpeek-nightly.service --since yesterday
journalctl -u carbpeek-server-up.service --since -1h
```

The server logs a warning from 80% of the photo space and when it refuses a report whose photos don't fit:

```
sudo /srv/carbpeek/current/compose.sh logs server | grep -E "almost used up|don't fit"
```

## Nightly job

Starts by itself every night. To start it by hand:

```
sudo systemctl start --no-block carbpeek-nightly.service
journalctl -u carbpeek-nightly.service -f
```

It waits up to 30 minutes for the lock. The backup and the import each run even when the other failed. The nightly
check in Healthchecks.io gets one line with both results and fails when one of them failed. The photo space check gets
"<used> of <limit> MB used" and fails from 80% of `REPORT_PHOTOS_MAX_GB`, or when the space can't be read.

The backups hold the database without the Open Food Facts products, which the import loads again. Daily copies are in
`daily/`, Sunday copies also in `weekly/`.

## Server up ping

Every 5 minutes, also after the machine was off, without catching up missed runs. It takes no lock and also runs during
a deploy, so one run may fail while the server restarts; that doesn't alert, because the check waits 15 minutes.

When the timer files change in a new version, copy them again as in "Set up", step 8 for the nightly job and step 13
for the server up ping.

## Restore check

```
sudo /srv/carbpeek/current/restore-check.sh
```

Takes a fresh backup, downloads the newest one, decrypts it, restores it into a throwaway Postgres without network and
compares the newest migration and the number of installs and reports with production. It ends with "Restore check
passed." or an error. Run it at least once a month. If a report arrives while it runs, production has one more
report than the backup and the check fails; running it again settles that.

## Change a setting

Edit `/srv/carbpeek/.env` with `sudoedit`, then deploy again, so that the server and the nightly check both use the new
value. For `REPORT_PHOTOS_MAX_GB` this is the only way: the server refuses reports above the limit, and the nightly
check alerts from 80% of it.

## Update Postgres, cloudflared and rclone

All three are pinned in `compose.yml`. For a new `cloudflared` or `rclone`, change its version there, merge it into
`master` and deploy; the deploy's backup pulls the new rclone image. For the newest Postgres 18 image:

```
sudo /srv/carbpeek/current/compose.sh pull postgres
sudo /srv/carbpeek/current/compose.sh up -d postgres
```

A new major version of Postgres needs a dump and restore and is a task of its own.

## Real restore

When the database is lost or broken:

1. Stop the server: `sudo /srv/carbpeek/current/compose.sh stop server`.
2. Download and decrypt a backup. rclone runs in the `rclone` container of `compose.yml`, which knows the backup
   bucket's settings, and `common.sh` gives the helper `run_rclone`. List the backups, pick one (`<file>`) and download
   it through it:

   ```
   sudo bash -c 'source /srv/carbpeek/current/common.sh && run_rclone lsf "backup:$BACKUP_BUCKET/daily/"'
   sudo bash -c 'source /srv/carbpeek/current/common.sh && run_rclone cat "backup:$BACKUP_BUCKET/daily/<file>" > /root/restore.age'
   sudo age -d -i /srv/carbpeek/age.key -o /root/restore.dump /root/restore.age
   ```
3. Make the database empty and restore:

   ```
   sudo /srv/carbpeek/current/compose.sh exec postgres psql -U carbpeek -d postgres -c "drop database carbpeek with (force)"
   sudo /srv/carbpeek/current/compose.sh exec postgres psql -U carbpeek -d postgres -c "create database carbpeek owner carbpeek"
   sudo /srv/carbpeek/current/compose.sh exec -T postgres pg_restore --no-owner --exit-on-error -U carbpeek -d carbpeek < /root/restore.dump
   ```

4. Start the server: `sudo /srv/carbpeek/current/compose.sh up -d server`.
5. Start the nightly job by hand. The restored database has no products, so it loads all of them again.
6. Delete `/root/restore.age` and `/root/restore.dump`.

## The machine is lost

When the server is gone and a new machine takes its place, the backups in R2 and the copies in the password manager
are all that is left. Do these in order:

1. Set up the new machine as the old one was (Ubuntu, firewall, swap, Docker with `sudo`).
2. "Set up", step 5: change `HostName` in the `Host carbpeek` entry on the PC to the new address, and check the new
   host key at the first login.
3. "Set up", step 6, with one difference: don't run `age-keygen`, because a new key can't decrypt any old backup.
   Write the saved key from the password manager into the key file instead, and fill `.env` with the saved values:

   ```
   uname -m
   sudo apt install age curl
   sudo install -d -m 755 /srv/carbpeek
   sudo install -m 600 /dev/null /srv/carbpeek/age.key
   sudoedit /srv/carbpeek/age.key
   sudo install -m 600 /dev/null /srv/carbpeek/.env
   sudoedit /srv/carbpeek/.env
   ```

4. In Cloudflare, remove the public hostname `api.carbpeek.app` from the Tunnel. The Tunnel token is the same, so
   the new server would answer at once, on an empty database, and the app takes its "not found" as final.
5. First deploy: on the PC, run `server\deploy\deploy.ps1`. The server starts on an empty database.
6. "Real restore", steps 1 to 4 and 6: stop the server, download and decrypt the newest backup, restore it, start the
   server, delete the files.
7. "Set up", step 8: install the timer and start the nightly job by hand. It loads all products again and takes the
   first backup of the new machine.
8. When the nightly job has finished, check the import as in "Set up", step 8, then add the hostname
   `api.carbpeek.app` to the Tunnel again ("Set up", step 11), and install the server up timer ("Set up", step 13).
9. Run the restore check.
