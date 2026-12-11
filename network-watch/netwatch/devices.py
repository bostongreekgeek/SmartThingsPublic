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
