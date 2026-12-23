"""Compares Astro.java with PyEphem. Usage: python check.py <classes dir>"""
import ephem, math, subprocess, sys, datetime as dt
worst = {}
for when in ["2026-12-23 02:00", "2027-03-15 09:30", "2027-08-12 07:00", "2029-06-01 20:00"]:
    for lat, lon in [(42.87, -112.45), (-33.9, 151.2)]:
        t = dt.datetime.fromisoformat(when).replace(tzinfo=dt.timezone.utc)
        out = subprocess.run(["java", "-cp", sys.argv[1], "AstroDump", str(int(t.timestamp() * 1000)), str(lat), str(lon)], capture_output=True, text=True, check=True).stdout
        o = ephem.Observer(); o.lat, o.lon, o.date, o.pressure = str(lat), str(lon), t.strftime("%Y/%m/%d %H:%M:%S"), 0
        for line in out.split("\n"):
            if not line: continue
            name, az, alt = line.split()
            b = ephem.star(name) if name in ("Sirius", "Vega", "Polaris") else getattr(ephem, name)()
            b.compute(o)
            a1, h1, a2, h2 = math.radians(float(az)), math.radians(float(alt)), float(b.az), float(b.alt)
            sep = math.degrees(math.acos(min(1, math.sin(h1) * math.sin(h2) + math.cos(h1) * math.cos(h2) * math.cos(a1 - a2))))
            worst[name] = max(worst.get(name, 0), sep)
for k, v in worst.items(): print(f"{k:8s} worst error {v:.3f} deg")
assert max(worst.values()) < 0.5
