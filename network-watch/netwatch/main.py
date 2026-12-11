"""Entry point: `python -m netwatch <command>`.

Commands: run (24/7 loop), scan, ingest, check, report, devices, trust, report-bug, config
"""
import argparse
import logging
import time

from . import anomaly, bugreport, db, devices, dns_pihole, logsetup, notify, report
from .config import Config

log = logging.getLogger("main")


def do_scan(con, cfg):
    new = devices.update_inventory(con, devices.scan(cfg.net_cidr), cfg.alert_cooldown_hours)
    for d in new:
        msg = f"New device on the network: {d['ip']} {d['mac']} {d['hostname'] or ''} {d['vendor'] or ''}"
        if db.record_alert(con, "new-device", d["mac"], msg, 24 * 365):
            notify.push(cfg, "Network Watch: new device", msg)
    return len(new)


def do_identify(con, cfg):
    return devices.fingerprint_pending(con, limit=2)


def do_ingest(con, cfg):
    return dns_pihole.ingest(con, cfg.pihole_db)


def do_check(con, cfg):
    sent = 0
    for kind, key, msg in anomaly.check(con, cfg):
        if db.record_alert(con, kind, key, msg, cfg.alert_cooldown_hours):
            notify.push(cfg, f"Network Watch: unusual {kind}", msg)
            sent += 1
    return sent


def do_report(con, cfg):
    text = report.build(con, cfg)
    notify.memo(cfg, text)
    db.set_state(con, "last_report_day", time.strftime("%Y-%m-%d"))
    return text


def safe(name, fn, con, cfg):
    """Run one task; a failure is logged with its traceback and alerted once, never kills the loop."""
    try:
        fn(con, cfg)
    except Exception as e:
        log.exception("task %s failed", name)
        if db.record_alert(con, "task-failed", name, f"{name} failed: {e}", 12):
            notify.push(cfg, "Network Watch: task failing", f"{name}: {e}. Run: python -m netwatch report-bug")


def run(cfg):
    con = db.connect(cfg.db_path)
    log.info("Network Watch started: %s", cfg.masked())
    last = {"scan": 0, "ingest": 0, "check": 0, "identify": 0}
    while True:
        now = time.time()
        if now - last["scan"] >= cfg.scan_minutes * 60:
            safe("scan", do_scan, con, cfg)
            last["scan"] = now
        if now - last["identify"] >= 15 * 60:  # 2 devices per 15 min: gentle on the network
            safe("identify", do_identify, con, cfg)
            last["identify"] = now
        if now - last["ingest"] >= cfg.ingest_minutes * 60:
            safe("ingest", do_ingest, con, cfg)
            last["ingest"] = now
        if now - last["check"] >= 3600:
            safe("check", do_check, con, cfg)
            last["check"] = now
        lt = time.localtime(now)
        if lt.tm_hour >= cfg.report_hour and db.get_state(con, "last_report_day") != time.strftime("%Y-%m-%d"):
            safe("report", do_report, con, cfg)
        time.sleep(30)


def main():
    p = argparse.ArgumentParser(prog="netwatch")
    sub = p.add_subparsers(dest="cmd", required=True)
    for c in ("run", "scan", "ingest", "check", "report", "devices", "config", "identify"):
        sub.add_parser(c)
    i = sub.add_parser("info", help="show everything known about one device")
    i.add_argument("mac")
    t = sub.add_parser("trust", help="mark a device as known: trust <mac> [label]")
    t.add_argument("mac")
    t.add_argument("label", nargs="?")
    b = sub.add_parser("report-bug")
    b.add_argument("--memo", action="store_true", help="also post it to Memos")
    a = p.parse_args()

    cfg = Config()
    logsetup.setup(cfg)
    if a.cmd == "config":
        print(cfg.masked())
        return
    con = db.connect(cfg.db_path)
    if a.cmd == "run":
        run(cfg)
    elif a.cmd == "scan":
        print("new devices:", do_scan(con, cfg))
    elif a.cmd == "ingest":
        print("queries ingested:", do_ingest(con, cfg))
    elif a.cmd == "check":
        print("alerts sent:", do_check(con, cfg))
    elif a.cmd == "report":
        print(do_report(con, cfg))
    elif a.cmd == "identify":
        print("fingerprinted:", do_identify(con, cfg))
    elif a.cmd == "info":
        print(devices.describe(con, a.mac))
    elif a.cmd == "devices":
        for d in con.execute("SELECT * FROM devices ORDER BY known, ip"):
            print(f"{'ok ' if d['known'] else 'NEW'} {d['mac']} {d['ip']:<15} "
                  f"{d['label'] or d['hostname'] or '':<22} {(d['vendor'] or ('RANDOM-MAC' if devices.is_random_mac(d['mac']) else '')):<22} {d['os_guess'] or ''}")
    elif a.cmd == "trust":
        n = con.execute("UPDATE devices SET known=1, label=COALESCE(?,label) WHERE mac=?",
                        (a.label, a.mac.lower())).rowcount
        con.commit()
        print("updated" if n else "no such device")
    elif a.cmd == "report-bug":
        print("saved:", bugreport.make(cfg, con, a.memo))


if __name__ == "__main__":
    main()
