import sqlite3
import time

SCHEMA = """
CREATE TABLE IF NOT EXISTS devices(
  mac TEXT PRIMARY KEY, ip TEXT, hostname TEXT, vendor TEXT, label TEXT,
  known INTEGER NOT NULL DEFAULT 0, first_seen INTEGER, last_seen INTEGER);
CREATE TABLE IF NOT EXISTS dns_hourly(
  client TEXT, hour_ts INTEGER, queries INTEGER DEFAULT 0, blocked INTEGER DEFAULT 0,
  new_domains INTEGER DEFAULT 0, PRIMARY KEY(client, hour_ts));
CREATE TABLE IF NOT EXISTS domains_seen(
  client TEXT, domain TEXT, first_seen INTEGER, PRIMARY KEY(client, domain));
CREATE TABLE IF NOT EXISTS domain_daily(
  day INTEGER, domain TEXT, queries INTEGER DEFAULT 0, PRIMARY KEY(day, domain));
CREATE TABLE IF NOT EXISTS state(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE IF NOT EXISTS alerts(
  id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER, kind TEXT, key TEXT, message TEXT);
"""


def connect(path):
    con = sqlite3.connect(path)
    con.row_factory = sqlite3.Row
    con.executescript(SCHEMA)
    have = {r["name"] for r in con.execute("PRAGMA table_info(devices)")}
    for col in ("os_guess", "ports", "details", "fingerprinted_at"):
        if col not in have:
            con.execute(f"ALTER TABLE devices ADD COLUMN {col} " + ("INTEGER" if col.endswith("_at") else "TEXT"))
    con.commit()
    return con


def get_state(con, key, default=None):
    r = con.execute("SELECT value FROM state WHERE key=?", (key,)).fetchone()
    return r["value"] if r else default


def set_state(con, key, value):
    con.execute("INSERT INTO state(key,value) VALUES(?,?) "
                "ON CONFLICT(key) DO UPDATE SET value=excluded.value", (key, str(value)))
    con.commit()


def record_alert(con, kind, key, message, cooldown_hours):
    """Store an alert; return True only if it is new (not repeated inside the cooldown)."""
    now = int(time.time())
    r = con.execute("SELECT 1 FROM alerts WHERE kind=? AND key=? AND ts>?",
                    (kind, key, now - cooldown_hours * 3600)).fetchone()
    if r:
        return False
    con.execute("INSERT INTO alerts(ts,kind,key,message) VALUES(?,?,?,?)", (now, kind, key, message))
    con.commit()
    return True
