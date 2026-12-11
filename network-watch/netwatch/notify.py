"""Home Assistant push and Memos posting. Plain urllib, no extra packages."""
import json
import logging
import urllib.request

log = logging.getLogger("notify")


def _post(url, payload, token, timeout=15):
    req = urllib.request.Request(
        url, data=json.dumps(payload).encode(), method="POST",
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status


def push(cfg, title, message):
    """Phone push through Home Assistant's notify service (mobile app)."""
    if cfg.dry_run or not (cfg.ha_url and cfg.ha_token):
        log.info("[push %s] %s: %s", "dry-run" if cfg.dry_run else "HA not configured", title, message)
        return False
    try:
        url = cfg.ha_url.rstrip("/") + "/api/services/" + cfg.ha_notify
        _post(url, {"title": title, "message": message}, cfg.ha_token)
        return True
    except Exception:
        log.exception("HA push failed")
        return False


def memo(cfg, content):
    if cfg.dry_run or not (cfg.memos_url and cfg.memos_token):
        log.info("[memo %s]\n%s", "dry-run" if cfg.dry_run else "Memos not configured", content)
        return False
    try:
        _post(cfg.memos_url.rstrip("/") + "/api/memos",
              {"content": content, "visibility": "PRIVATE"}, cfg.memos_token)
        return True
    except Exception:
        log.exception("Memos post failed")
        return False
