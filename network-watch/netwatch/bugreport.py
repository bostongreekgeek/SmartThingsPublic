"""'Report a bug': bundles recent log + secret-free settings into one text file (optionally to Memos)."""
import os
import time

from . import notify


def make(cfg, con, to_memo=False):
    os.makedirs(os.path.join(cfg.data_dir, "bugreports"), exist_ok=True)
    path = os.path.join(cfg.data_dir, "bugreports", time.strftime("bug-%Y%m%d-%H%M%S.txt"))
    tail = ""
    if os.path.exists(cfg.log_path):
        with open(cfg.log_path, errors="replace") as f:
            tail = "".join(f.readlines()[-300:])
    counts = {t: con.execute(f"SELECT COUNT(*) c FROM {t}").fetchone()["c"]
              for t in ("devices", "dns_hourly", "domains_seen", "alerts")}
    body = f"Network Watch bug report\nsettings: {cfg.masked()}\nrow counts: {counts}\n\n--- last 300 log lines ---\n{tail}"
    with open(path, "w") as f:
        f.write(body)
    if to_memo:
        notify.memo(cfg, "# Network Watch bug report\n```\n" + body[-6000:] + "\n```")
    return path
