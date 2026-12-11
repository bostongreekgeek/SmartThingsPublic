import os
import sqlite3
import sys
import tempfile
import time
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from netwatch import anomaly, baseline, db, devices, dns_pihole, report  # noqa: E402
from netwatch.config import Config  # noqa: E402

NMAP = """<nmaprun>
<host><address addr="192.168.4.20" addrtype="ipv4"/><address addr="AA:BB:CC:00:00:01" addrtype="mac" vendor="Acme"/>
<hostnames><hostname name="tv.lan"/></hostnames></host>
<host><address addr="192.168.4.74" addrtype="ipv4"/></host>
</nmaprun>"""


class T(unittest.TestCase):
    def setUp(self):
        self.d = tempfile.mkdtemp()
        self.con = db.connect(os.path.join(self.d, "t.db"))
        self.cfg = Config(data_dir=self.d, dry_run=True)

    def test_registrable(self):
        self.assertEqual(baseline.registrable("a.b.example.com"), "example.com")
        self.assertEqual(baseline.registrable("x.example.co.uk"), "example.co.uk")

    def test_is_anomalous(self):
        self.assertFalse(baseline.is_anomalous([10, 12, 11, 9], 500, 100))  # too few samples
        h = [100, 110, 90, 105, 95, 100]
        self.assertFalse(baseline.is_anomalous(h, 130, 100))
        self.assertTrue(baseline.is_anomalous(h, 900, 100))
        self.assertFalse(baseline.is_anomalous(h, 50, 100))

    def test_nmap_and_new_device(self):
        found = devices.parse_nmap_xml(NMAP)
        self.assertEqual(len(found), 1)  # host without MAC skipped
        self.assertEqual(devices.update_inventory(self.con, found, 6), [])  # first scan: baseline
        found.append({"mac": "aa:bb:cc:00:00:02", "ip": "192.168.4.21", "hostname": None, "vendor": None})
        new = devices.update_inventory(self.con, found, 6)
        self.assertEqual([n["mac"] for n in new], ["aa:bb:cc:00:00:02"])
        self.assertEqual(devices.update_inventory(self.con, found, 6), [])  # only alerts once

    def test_fingerprint_parse(self):
        xml = """<nmaprun><host><ports>
<port protocol="tcp" portid="80"><state state="open"/><service name="http" product="lighttpd" version="1.4"/>
<script id="http-title" output="Living Room Printer"/></port>
<port protocol="tcp" portid="22"><state state="closed"/></port></ports>
<os><osmatch name="Linux 5.x" accuracy="95"/></os>
<hostscript><script id="nbstat" output="NetBIOS name: PRINTER01"/></hostscript></host></nmaprun>"""
        fp = devices.parse_fingerprint_xml(xml)
        self.assertEqual(fp["os_guess"], "Linux 5.x (95%)")
        self.assertIn("80/tcp http lighttpd 1.4", fp["ports"])
        self.assertNotIn("22/tcp", fp["ports"])
        self.assertIn("Living Room Printer", fp["details"])
        self.assertIn("PRINTER01", fp["details"])
        self.assertTrue(devices.is_random_mac("da:a1:19:00:00:01"))
        self.assertFalse(devices.is_random_mac("aa:bb:cc:00:00:01"))

    def test_alert_cooldown(self):
        self.assertTrue(db.record_alert(self.con, "k", "x", "m", 6))
        self.assertFalse(db.record_alert(self.con, "k", "x", "m", 6))

    def _ftl(self, rows):
        p = os.path.join(self.d, "ftl.db")
        c = sqlite3.connect(p)
        c.execute("CREATE TABLE queries(timestamp INT, client TEXT, domain TEXT, status INT)")
        c.executemany("INSERT INTO queries VALUES(?,?,?,?)", rows)
        c.commit()
        c.close()
        return p

    def test_ingest_and_anomaly(self):
        now = int(time.time())
        now -= now % 3600
        rows = []
        # 8 days of normal traffic: 20 lookups/hour at every hour for one client
        for h in range(8 * 24, 1, -1):
            for i in range(20):
                rows.append((now - h * 3600 + i, "192.168.4.20", "api.example.com", 2))
        # last full hour: 900 lookups, 40 blocked, many new sites
        for i in range(900):
            rows.append((now - 3600 + i, "192.168.4.20", f"s{i % 60}.evil{i % 60}.net", 1 if i < 40 else 2))
        p = self._ftl(rows)
        n = dns_pihole.ingest(self.con, p)
        self.assertEqual(n, len(rows))
        self.assertEqual(dns_pihole.ingest(self.con, p), 0)  # incremental
        alerts = anomaly.check(self.con, self.cfg, now=now + 60)
        self.assertEqual({a[0] for a in alerts}, {"traffic", "new-sites"})
        text = report.build(self.con, self.cfg, now=now + 60)
        self.assertIn("192.168.4.20", text)
        self.assertIn("blocked", text)

    def test_no_alert_while_learning(self):
        now = int(time.time())
        now -= now % 3600
        rows = [(now - 3600 + i, "1.1.1.1", "a.com", 2) for i in range(900)]
        dns_pihole.ingest(self.con, self._ftl(rows))
        self.assertEqual(anomaly.check(self.con, self.cfg, now=now + 60), [])


if __name__ == "__main__":
    unittest.main()
