"""Hourly check: compare each device's last full hour with its own normal for that time of day."""
import logging
import time

from . import baseline, db

log = logging.getLogger("anomaly")


def label_for(con, client):
    r = con.execute("SELECT COALESCE(label,hostname,vendor,mac) n FROM devices WHERE ip=?",
                    (client,)).fetchone()
    return f"{r['n']} ({client})" if r else client


def check(con, cfg, now=None):
    """Returns a list of (kind, key, message) for alerts that should be sent."""
    now = int(now or time.time())
    first = db.get_state(con, "first_data_ts")
    if not baseline.learning_done(int(first) if first else None, cfg.learn_days, now):
        return []
    hour = now - now % 3600 - 3600  # last complete hour
    want = baseline.bucket(hour)
    out = []
    for row in con.execute("SELECT client, queries, new_domains FROM dns_hourly WHERE hour_ts=?", (hour,)):
        hist = con.execute("SELECT hour_ts, queries, new_domains FROM dns_hourly "
                           "WHERE client=? AND hour_ts<?", (row["client"], hour)).fetchall()
        same = [h for h in hist if baseline.bucket(h["hour_ts"]) == want]
        qh = [h["queries"] for h in same]
        nh = [h["new_domains"] for h in same]
        who = label_for(con, row["client"])
        if baseline.is_anomalous(qh, row["queries"], cfg.min_queries_alert):
            out.append(("traffic", row["client"],
                        f"{who}: {row['queries']} DNS lookups last hour, far above its normal "
                        f"(~{sum(qh) // max(len(qh), 1)}) for this time of day."))
        if baseline.is_anomalous(nh, row["new_domains"], 30):
            out.append(("new-sites", row["client"],
                        f"{who}: contacted {row['new_domains']} sites it has never used before in one hour."))
    return out
