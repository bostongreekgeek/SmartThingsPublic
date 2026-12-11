"""Settings, read from environment variables (see .env.example)."""
import os
from dataclasses import dataclass


def _int(name, default):
    return int(os.environ.get(name, default))


@dataclass
class Config:
    data_dir: str = os.environ.get("NW_DATA_DIR", "/data")
    net_cidr: str = os.environ.get("NW_NET_CIDR", "192.168.4.0/24")  # assumption: your LAN
    pihole_db: str = os.environ.get("NW_PIHOLE_DB", "/pihole/pihole-FTL.db")
    scan_minutes: int = _int("NW_SCAN_MINUTES", 5)
    ingest_minutes: int = _int("NW_INGEST_MINUTES", 5)
    learn_days: int = _int("NW_LEARN_DAYS", 7)
    report_hour: int = _int("NW_REPORT_HOUR", 21)  # local time, 0-23
    min_queries_alert: int = _int("NW_MIN_QUERIES_ALERT", 100)
    alert_cooldown_hours: int = _int("NW_ALERT_COOLDOWN_HOURS", 6)
    # Home Assistant push (long-lived token, created in your HA profile)
    ha_url: str = os.environ.get("NW_HA_URL", "")
    ha_token: str = os.environ.get("NW_HA_TOKEN", "")
    ha_notify: str = os.environ.get("NW_HA_NOTIFY", "notify/mobile_app_pixel_fold")
    # Memos (daily report). Path /api/memos per the 2026-11-29 note (unverified here).
    memos_url: str = os.environ.get("NW_MEMOS_URL", "")
    memos_token: str = os.environ.get("NW_MEMOS_TOKEN", "")
    # Optional Ollama summary of the aggregate report (never raw traffic)
    ollama_url: str = os.environ.get("NW_OLLAMA_URL", "")
    ollama_model: str = os.environ.get("NW_OLLAMA_MODEL", "qwen3:8b")
    dry_run: bool = os.environ.get("NW_DRY_RUN", "0") == "1"

    @property
    def db_path(self):
        return os.path.join(self.data_dir, "netwatch.db")

    @property
    def log_path(self):
        return os.path.join(self.data_dir, "netwatch.log")

    def masked(self):
        d = dict(self.__dict__)
        for k in ("ha_token", "memos_token"):
            d[k] = "set" if d[k] else "not set"
        return d
