# Network Watch (Phase 1)

Runs 24/7 in Docker on the Ugreen NAS. Learns each device's normal DNS activity from Pi-hole,
keeps an inventory of devices on the LAN, pushes alerts to your phone through Home Assistant,
and posts a daily report to Memos. Alert-only: it never blocks anything.

Status: written and unit-tested in a cloud session (6 tests pass). NOT yet run on the Ugreen.
Assumptions to check on the NAS are marked ASSUMPTION below.

## What it does
- Every 5 min: ARP scan (nmap) for devices; a device never seen before -> phone alert.
  The very first scan is treated as the baseline (everything present is "known").
- Every 5 min: reads new Pi-hole queries (read-only copy of `pihole-FTL.db`).
- Hourly: compares each device's last hour with its own history for that time of day
  (weekday/weekend x hour). Alerts on a lookup surge or a burst of never-before-used sites.
  Silent for the first 7 days (learning).
- 21:00 daily: report to Memos (devices, lookups, blocked %, top devices, top sites, alerts).
- Failures never kill the loop: logged with traceback in `data/netwatch.log` and alerted once.
- `report-bug` bundles the log and settings (tokens masked) into `data/bugreports/`.

## Setup on the Ugreen (one step at a time; each step says what it installs)
1. SSH in: `ssh bggssh@192.168.4.74 -p 5122`. Nothing installed yet.
2. Check Docker works: `docker --version` and `docker compose version`. (Read-only check.)
3. Find the Pi-hole database file: `find /volume1 -name pihole-FTL.db 2>/dev/null`.
   ASSUMPTION: Pi-hole runs on the Ugreen or its data is reachable there. If Pi-hole runs on the
   Synology, tell me and we will copy/mount it another way.
4. Get the code: `git clone` this repo branch `claude/admiring-ptolemy-as7i3b` into
   `/volume1/docker/network-watch` (downloads from GitHub; no sudo needed if you own the folder).
5. `cd network-watch && cp .env.example .env`, then edit `.env`: set `NW_PIHOLE_DB_HOST` to the path
   from step 3. Leave `NW_DRY_RUN=1` for now. Leave tokens empty for now.
6. Build: `docker compose build` (downloads the python image and installs nmap inside the image).
7. Test each part by hand: `docker compose run --rm netwatch python -m netwatch scan`,
   then `... ingest`, then `... devices`, then `... report`. Paste me any errors.
8. Add HA and Memos tokens to `.env`, set `NW_DRY_RUN=0`, run `... report-bug` once to confirm,
   then `docker compose up -d`.
9. Mark your devices: `... trust <mac> "Living room TV"` (labels show up in alerts and reports).

## Identifying devices (deep fingerprint)
Every 15 min the loop deep-scans up to 2 devices (never fingerprinted, or older than 30 days), gently
(-T3, one device at a time). It records: OS guess, open ports/services and versions, web page titles,
NetBIOS/UPnP/mDNS names, certificate names. By hand:
- `... netwatch identify`  fingerprint 2 pending devices now (1-3 min each)
- `... netwatch devices`   list: NEW/ok, MAC, IP, name, vendor (or RANDOM-MAC), OS guess
- `... netwatch info <mac>` everything known about one device
Phones/laptops with "private Wi-Fi address" show RANDOM-MAC and no vendor; the name, OS guess and
ports are then the best clues. Sleeping devices may show little. Only scan your own network.
UNTESTED against real devices; OS detection may need extra container permissions (NET_ADMIN added).

## Known gaps / next
- Only devices that use Pi-hole for DNS are seen in DNS statistics. Others appear in the inventory only.
- Behind the eero's NAT, check whether Pi-hole sees real client IPs (if every query comes from one IP,
  per-device learning is meaningless until the UniFi gateway/AP-mode change).
- Not yet built: flow data (NetFlow/IPFIX from UniFi), blocklist matching, blocking actions.

Run tests: `python3 -m unittest discover -s tests`
