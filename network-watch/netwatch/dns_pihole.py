"""Reads Pi-hole's FTL database (mounted read-only) and rolls it into hourly counts.

ASSUMPTION (not verified on your Pi-hole): the database has a `queries` table or view with
columns timestamp, client, domain, status. Pi-hole v5 has the table; v6 is believed to keep a
`queries` view. If your version differs, `netwatch ingest` will log the SQL error.
"""
import logging
import sqlite3
import time

from . import db
from .baseline import registrable

log = logging.getLogger("dns")

# Pi-hole status codes that mean "blocked" (gravity, regex, blacklist, CNAME variants)
BLOCKED = {1, 4, 5, 6, 7, 8, 9, 10, 11}
BATCH = 100_000


def ingest(con, ftl_path):
    last = int(db.get_state(con, "dns_last_ts", 0))
    src = sqlite3.connect(f"file:{ftl_path}?mode=ro", uri=True, timeout=10)
    try:
        rows = src.execute(
            "SELECT timestamp, client, domain, status FROM queries "
            "WHERE timestamp > ? ORDER BY timestamp LIMIT ?", (last, BATCH)).fetchall()
    finally:
        src.close()
    if not rows:
        return 0
    if db.get_state(con, "first_data_ts") is None:
        db.set_state(con, "first_data_ts", int(rows[0][0]))
    now = int(time.time())
    for ts, client, domain, status in rows:
        ts = int(ts)
        hour = ts - ts % 3600
        day = ts - ts % 86400
        site = registrable(domain or "")
        if not site:
            continue
        new = con.execute("INSERT OR IGNORE INTO domains_seen(client,domain,first_seen) "
                          "VALUES(?,?,?)", (client, site, now)).rowcount
        blocked = 1 if status in BLOCKED else 0
        con.execute("INSERT INTO dns_hourly(client,hour_ts,queries,blocked,new_domains) "
                    "VALUES(?,?,1,?,?) ON CONFLICT(client,hour_ts) DO UPDATE SET "
                    "queries=queries+1, blocked=blocked+?, new_domains=new_domains+?",
                    (client, hour, blocked, new, blocked, new))
        con.execute("INSERT INTO domain_daily(day,domain,queries) VALUES(?,?,1) "
                    "ON CONFLICT(day,domain) DO UPDATE SET queries=queries+1", (day, site))
    db.set_state(con, "dns_last_ts", int(rows[-1][0]))
    con.commit()
    log.info("ingested %d DNS queries", len(rows))
    return len(rows)
