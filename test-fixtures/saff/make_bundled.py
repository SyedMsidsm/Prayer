"""Writes app/src/main/assets/official/*.json and the Rajab 1448 expected file. Run from the repo root."""
import datetime as dt, json, subprocess

NAMES = ["fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha"]
# Typed by hand from test-fixtures/saff/bhatkal-rajab-1448.webp, one row per day from 10 Dec 2026, 12-hour as printed.
RAJAB = """
5:24 6:44 12:30 3:41 6:06 7:16
5:24 6:45 12:30 3:41 6:07 7:17
5:25 6:45 12:31 3:41 6:07 7:17
5:25 6:46 12:31 3:42 6:08 7:17
5:26 6:46 12:32 3:42 6:08 7:18
5:26 6:47 12:32 3:43 6:08 7:18
5:27 6:47 12:33 3:43 6:09 7:19
5:27 6:48 12:33 3:44 6:09 7:19
5:28 6:49 12:34 3:44 6:10 7:20
5:28 6:49 12:34 3:44 6:10 7:20
5:29 6:50 12:35 3:45 6:11 7:21
5:29 6:50 12:35 3:45 6:11 7:21
5:30 6:51 12:36 3:46 6:12 7:22
5:30 6:51 12:36 3:46 6:12 7:22
5:31 6:52 12:37 3:47 6:13 7:23
5:31 6:52 12:37 3:47 6:13 7:23
5:32 6:53 12:38 3:48 6:14 7:24
5:32 6:53 12:38 3:48 6:14 7:24
5:33 6:53 12:39 3:49 6:15 7:25
5:33 6:54 12:39 3:49 6:15 7:25
5:34 6:54 12:40 3:50 6:16 7:26
5:34 6:55 12:40 3:51 6:16 7:26
5:35 6:55 12:41 3:51 6:17 7:27
5:35 6:56 12:41 3:52 6:18 7:27
5:35 6:56 12:42 3:52 6:18 7:28
5:36 6:56 12:42 3:53 6:19 7:28
5:36 6:57 12:42 3:53 6:19 7:29
5:37 6:57 12:43 3:54 6:20 7:29
5:37 6:57 12:43 3:54 6:20 7:30
5:37 6:58 12:44 3:55 6:21 7:30
""".split("\n")[1:-1]

def h24(name, t):
    h, m = map(int, t.split(":"))
    if name in ("asr", "maghrib", "isha"):
        h += 12
    return f"{h:02d}:{m:02d}"

def write(path, obj):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
        f.write("\n")

def table(month, year, rows, imported):
    days = [{"date": d, "times": {n.upper(): t[n] for n in NAMES},
             "hijri": {"day": hd, "month": month, "year": year}} for d, hd, t in rows]
    return {"schemaVersion": 2, "kind": "prayerreminder.timetable", "placeId": "bhatkal-official",
            "placeName": "Bhatkal", "timeZone": "Asia/Kolkata", "revision": 1, "edited": False,
            "importedAt": imported, "days": days}

assets = "app/src/main/assets/official/"
for imported, name in enumerate(["default_timetable", "bhatkal_1448_06"], 1):
    old = json.loads(subprocess.check_output(["git", "show", f"main:app/src/main/assets/{name}.json"]))
    rows = [(d["date"], d["hijriDay"], d["times"]) for d in old["days"]]
    write(f"{assets}bhatkal-{old['firstDate']}.json", table(old["hijriMonth"], old["hijriYear"], rows, imported))

start = dt.date(2026, 12, 10)
rajab = [(str(start + dt.timedelta(i)), i + 1, {n: h24(n, v) for n, v in zip(NAMES, line.split())})
         for i, line in enumerate(RAJAB)]
assert len(rajab) == 30
write(f"{assets}bhatkal-{start}.json", table(7, 1448, rajab, 3))
write("test-fixtures/saff/bhatkal-rajab-1448.expected.json", {
    "place": "Bhatkal", "hijriMonth": 7, "hijriYear": 1448, "timeZone": "Asia/Kolkata",
    "days": [{"date": d, "hijriDay": h, "times": t} for d, h, t in rajab]})
