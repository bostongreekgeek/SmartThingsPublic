"""Device inventory: ARP scan with nmap (needs the container to share the host network)."""
import logging
import subprocess
import time
import xml.etree.ElementTree as ET

from . import db

log = logging.getLogger("devices")


def parse_nmap_xml(xml_text):
    out = []
    for host in ET.fromstring(xml_text).findall("host"):
        ip = mac = vendor = name = None
        for a in host.findall("address"):
            if a.get("addrtype") == "ipv4":
                ip = a.get("addr")
            elif a.get("addrtype") == "mac":
                mac = a.get("addr").lower()
                vendor = a.get("vendor")
        hn = host.find("hostnames/hostname")
        if hn is not None:
            name = hn.get("name")
        # The machine running the scan has no MAC entry; it is skipped.
        if ip and mac:
            out.append({"mac": mac, "ip": ip, "hostname": name, "vendor": vendor})
    return out


def scan(cidr):
    r = subprocess.run(["nmap", "-sn", "-PR", "-oX", "-", cidr],
                       capture_output=True, text=True, timeout=300)
    if r.returncode != 0:
        raise RuntimeError(f"nmap failed: {r.stderr.strip()[:300]}")
    return parse_nmap_xml(r.stdout)


def update_inventory(con, found, cooldown_hours):
    """Store scan results. Returns a list of NEW devices (empty on the very first scan)."""
    now = int(time.time())
    first_ever = con.execute("SELECT COUNT(*) c FROM devices").fetchone()["c"] == 0
    new = []
    for d in found:
        row = con.execute("SELECT mac FROM devices WHERE mac=?", (d["mac"],)).fetchone()
        if row:
            con.execute("UPDATE devices SET ip=?, hostname=COALESCE(?,hostname), "
                        "vendor=COALESCE(?,vendor), last_seen=? WHERE mac=?",
                        (d["ip"], d["hostname"], d["vendor"], now, d["mac"]))
        else:
            # first scan: everything present is treated as known (baseline inventory)
            con.execute("INSERT INTO devices(mac,ip,hostname,vendor,known,first_seen,last_seen) "
                        "VALUES(?,?,?,?,?,?,?)",
                        (d["mac"], d["ip"], d["hostname"], d["vendor"],
                         1 if first_ever else 0, now, now))
            if not first_ever:
                new.append(d)
    con.commit()
    return new


# ---------------------------------------------------------------- fingerprinting
def is_random_mac(mac):
    """Locally-administered bit set -> phone/PC 'private Wi-Fi address'; vendor lookup is meaningless."""
    return bool(int(mac.split(":")[0], 16) & 2)


def parse_fingerprint_xml(xml_text):
    """Pull OS guess, open ports/services and script output (names, titles, certs) from nmap XML."""
    host = ET.fromstring(xml_text).find("host")
    if host is None:
        return {"os_guess": None, "ports": "", "details": ""}
    os_guess = None
    m = host.find("os/osmatch")
    if m is not None:
        os_guess = f"{m.get('name')} ({m.get('accuracy')}%)"
    ports, details = [], []
    for p in host.findall("ports/port"):
        st = p.find("state")
        if st is None or not st.get("state", "").startswith("open"):
            continue
        sv = p.find("service")
        desc = ""
        if sv is not None:
            desc = " ".join(x for x in (sv.get("name"), sv.get("product"), sv.get("version")) if x)
        ports.append(f"{p.get('portid')}/{p.get('protocol')} {desc}".strip())
        for sc in p.findall("script"):
            out = (sc.get("output") or "").strip().replace("\n", " | ")
            if out:
                details.append(f"{p.get('portid')} {sc.get('id')}: {out[:200]}")
    for sc in host.findall("hostscript/script"):
        out = (sc.get("output") or "").strip().replace("\n", " | ")
        if out:
            details.append(f"{sc.get('id')}: {out[:200]}")
    return {"os_guess": os_guess, "ports": "; ".join(ports), "details": "\n".join(details)}


def fingerprint(ip):
    """One gentle deep scan of a single device on your own network (about 1-3 minutes)."""
    r = subprocess.run(
        ["nmap", "-O", "-sV", "--version-light", "-sS", "-sU", "-T3",
         "-p", "T:1-1024,T:1883,T:1900,T:3389,T:5000,T:5900,T:8000-8123,T:8443,T:8888,T:9000,U:137,U:1900,U:5353",
         "--script", "nbstat,upnp-info,dns-service-discovery,http-title,ssl-cert,banner",
         "-oX", "-", ip],
        capture_output=True, text=True, timeout=900)
    if not r.stdout.strip():
        raise RuntimeError(f"nmap fingerprint failed: {r.stderr.strip()[:300]}")
    return parse_fingerprint_xml(r.stdout)


def fingerprint_pending(con, limit=2, max_age_days=30):
    """Fingerprint a few devices that have never been (or not recently) scanned. Returns count."""
    cutoff = int(time.time()) - max_age_days * 86400
    rows = con.execute("SELECT mac, ip FROM devices WHERE fingerprinted_at IS NULL OR fingerprinted_at<? "
                       "ORDER BY known, fingerprinted_at LIMIT ?", (cutoff, limit)).fetchall()
    n = 0
    for r in rows:
        try:
            fp = fingerprint(r["ip"])
        except Exception:
            log.exception("fingerprint %s failed", r["ip"])
            con.execute("UPDATE devices SET fingerprinted_at=? WHERE mac=?", (int(time.time()), r["mac"]))
            con.commit()
            continue
        con.execute("UPDATE devices SET os_guess=?, ports=?, details=?, fingerprinted_at=? WHERE mac=?",
                    (fp["os_guess"], fp["ports"], fp["details"], int(time.time()), r["mac"]))
        con.commit()
        n += 1
    return n


def describe(con, mac):
    d = con.execute("SELECT * FROM devices WHERE mac=?", (mac.lower(),)).fetchone()
    if not d:
        return "no such device"
    lines = [f"MAC:      {d['mac']}" + ("   (RANDOMISED private address: vendor unknown)" if is_random_mac(d['mac']) else ""),
             f"IP:       {d['ip']}", f"Hostname: {d['hostname'] or '-'}", f"Vendor:   {d['vendor'] or '-'}",
             f"Label:    {d['label'] or '-'}", f"OS guess: {d['os_guess'] or '-'}",
             f"Open:     {d['ports'] or '-'}"]
    if d["details"]:
        lines.append("Details:\n  " + d["details"].replace("\n", "\n  "))
    return "\n".join(lines)
