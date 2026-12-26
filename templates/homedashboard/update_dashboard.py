#!/usr/bin/env python3
"""Refresh home dashboard data.json from public sources.

Owns: weather, forecast, coming-up, countdowns, verse, faith, rivers,
generation schedule, alerts, news, fleet, health, sun/moon.
Preserves keys owned elsewhere: teams, slides (phone
actions), calendar, briefing, home, finance, video. Fill those from
your own sources; seed values in data.json are examples only.

Run it on a timer (cron or systemd) from the app folder, or pass the
app folder as an argument. Edit CONFIG below for your place first.
"""
import json
import math
import shutil
import subprocess
import urllib.request
import xml.etree.ElementTree as ET
from datetime import date, datetime, timezone
from pathlib import Path

import sys
APP = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parent
DATA = APP / "data.json"
UA = {"User-Agent": "TVFlowHomeDashboard/1.0 (home dashboard)"}

# CONFIG: set these for your house. Defaults are a neutral example
# (Nashville, Tennessee) so the template runs before you edit it.
PLACE = "Nashville"
LATITUDE = 36.163
LONGITUDE = -86.782
TIMEZONE = "America/Chicago"

CODES = {
    0: "Clear", 1: "Mostly clear", 2: "Partly cloudy", 3: "Overcast",
    45: "Fog", 48: "Fog", 51: "Light drizzle", 53: "Drizzle", 55: "Drizzle",
    61: "Light rain", 63: "Rain", 65: "Heavy rain", 66: "Freezing rain",
    67: "Freezing rain", 71: "Light snow", 73: "Snow", 75: "Heavy snow",
    77: "Snow grains", 80: "Light showers", 81: "Showers", 82: "Heavy showers",
    85: "Snow showers", 86: "Snow showers", 95: "Thunderstorm",
    96: "Thunderstorm, hail", 99: "Thunderstorm, hail",
}

# Dated items for Today and Calendar countdowns: (ISO date, label).
COMING = [
    # ("2027-01-15", "Example dated item"),
]

# Host names to look for in `tailscale status` output on the Fleet tab.
# Leave empty if you do not use Tailscale; fill data.fleethealth from
# your own collector either way (see README).
FLEET = []

VERSES = [
    ("This is the day that the LORD has made; let us rejoice and be glad in it.", "Psalm 118:24 (ESV)"),
    ("The heavens declare the glory of God, and the sky above proclaims his handiwork.", "Psalm 19:1 (ESV)"),
    ("Be still, and know that I am God.", "Psalm 46:10 (ESV)"),
    ("The LORD is my shepherd; I shall not want.", "Psalm 23:1 (ESV)"),
    ("In the beginning, God created the heavens and the earth.", "Genesis 1:1 (ESV)"),
    ("For by grace you have been saved through faith. And this is not your own doing; it is the gift of God.", "Ephesians 2:8 (ESV)"),
    ("Trust in the LORD with all your heart, and do not lean on your own understanding.", "Proverbs 3:5 (ESV)"),
    ("I can do all things through him who strengthens me.", "Philippians 4:13 (ESV)"),
    ("The grass withers, the flower fades, but the word of our God will stand forever.", "Isaiah 40:8 (ESV)"),
    ("Let all that you do be done in love.", "1 Corinthians 16:14 (ESV)"),
    ("And we know that for those who love God all things work together for good.", "Romans 8:28 (ESV)"),
    ("Your word is a lamp to my feet and a light to my path.", "Psalm 119:105 (ESV)"),
    ("Great is thy faithfulness.", "Lamentations 3:23 (ESV)"),
    ("Rejoice in hope, be patient in tribulation, be constant in prayer.", "Romans 12:12 (ESV)"),
]

# CONFIG: USGS instantaneous values: site, display name, green ceiling,
# red floor, in cubic feet per second. These Tennessee tailwaters are a
# worked example; swap in your rivers and wading bands.
# South Holston has no live USGS gauge below the dam; TVA discharge fills it.
RIVERS = [
    ("03424860", "Caney Fork at Stonewall", 600, 1300),
    ("03486000", "Watauga at Elizabethton", 800, 1500),
    ("03597860", "Duck River at Shelbyville", 400, 800),
    ("03582000", "Elk River (example gauge)", 450, 900),
]

# CONFIG: headline feeds. Third field is a paywall tag shown on the
# Briefing tab; keep it empty for free sources. Defaults are free to
# read. Add your local paper or station feed the same way, and tag it
# if it sits behind a paywall.
FEEDS = [
    ("OpenAI News", "https://openai.com/news/rss.xml", ""),
    ("Breaking Defense", "https://breakingdefense.com/feed", ""),
    ("Defense One", "https://www.defenseone.com/rss/all", ""),
    # ("Local News", "https://example.com/feed", ""),
]


def fetch(url, timeout=15):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def weather():
    url = (
        f"https://api.open-meteo.com/v1/forecast?latitude={LATITUDE}&longitude={LONGITUDE}"
        "&current=temperature_2m,weather_code,wind_speed_10m"
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,"
        "precipitation_probability_max,sunrise,sunset"
        "&temperature_unit=fahrenheit&wind_speed_unit=mph"
        f"&timezone={TIMEZONE.replace('/', '%2F')}&forecast_days=7"
    )
    return json.loads(fetch(url))


def moon_phase(today):
    # Synodic month from a known new moon, 2000-01-06.
    age = (today - date(2000, 1, 6)).days % 29.530588853
    names = ["New moon", "Waxing crescent", "First quarter", "Waxing gibbous",
             "Full moon", "Waning gibbous", "Last quarter", "Waning crescent"]
    return names[int((age / 29.530588853 * 8) + 0.5) % 8]


def rivers():
    sites = ",".join(s for s, _, _, _ in RIVERS)
    url = ("https://waterservices.usgs.gov/nwis/iv/?format=json"
           f"&sites={sites}&parameterCd=00060,00065&siteStatus=all")
    doc = json.loads(fetch(url, timeout=20))
    found = {}
    for series in doc["value"]["timeSeries"]:
        site = series["sourceInfo"]["siteCode"][0]["value"]
        param = series["variable"]["variableCode"][0]["value"]
        values = series["values"][0]["value"]
        if not values:
            continue
        last = values[-1]
        found.setdefault(site, {})[param] = (last["value"], last["dateTime"])
    def wade_label(flow_n, green, red):
        if flow_n <= green:
            return "Wadeable range"
        return "High, do not wade" if flow_n > red else "Rising, caution"

    rows = []
    for site, name, green, red in RIVERS:
        got = found.get(site, {})
        flow = got.get("00060", ("", ""))[0]
        gauge = got.get("00065", ("", ""))[0]
        when_raw = got.get("00060", ("", ""))[1]
        try:
            when = datetime.fromisoformat(when_raw).strftime("%a %-I:%M %p")
        except Exception:
            when = ""
        try:
            flow_n = float(flow)
            wade = wade_label(flow_n, green, red)
            flow_txt = f"{flow_n:,.0f} cfs"
        except Exception:
            wade, flow_txt = "No reading", "-"
        rows.append({
            "name": name, "flow": flow_txt,
            "gauge": f"{float(gauge):.2f} ft" if gauge else "-",
            "when": when, "wade": wade,
        })
    # South Holston from TVA observed discharge, inserted after Caney Fork.
    try:
        doc = json.loads(fetch("https://www.tva.com/RestApi/observed-data/SHDT1.json"))
        last = doc[-1]
        flow_n = float(str(last["AverageHourlyDischarge"]).replace(",", ""))
        rows.insert(1, {
            "name": "South Holston below dam (TVA)",
            "flow": f"{flow_n:,.0f} cfs",
            "gauge": f"lake {last['ReservoirElevation']} ft",
            "when": f"{last['Day']} {last['Time']}",
            "wade": wade_label(flow_n, 300, 800),
        })
    except Exception as e:
        print(f"TVA South Holston failed: {e}")
        rows.insert(1, {"name": "South Holston below dam (TVA)", "flow": "-",
                        "gauge": "-", "when": "", "wade": "No reading"})
    # Center Hill predicted average outflow as forward look on Caney Fork row.
    try:
        doc = json.loads(fetch("https://www.tva.com/RestApi/predicted-data/CEHT1.json"))
        avg = doc[0].get("AverageOutflow", "")
        if avg:
            rows[0]["wade"] += f" · planned avg {avg} cfs today"
    except Exception as e:
        print(f"TVA Center Hill predicted failed: {e}")
    return rows


def _windows(hours):
    """hours: list of (start_hour, units). Return text blocks."""
    blocks = []
    for h, units in hours:
        label = "off" if units == 0 else f"{units} unit" + ("s" if units > 1 else "")
        if blocks and blocks[-1][2] == label and blocks[-1][1] == h:
            blocks[-1][1] = h + 1
        else:
            blocks.append([h, h + 1, label])
    def fmt(h):
        h %= 24
        return f"{h % 12 or 12} {'AM' if h < 12 else 'PM'}"
    return "; ".join(f"{fmt(a)}-{fmt(b)} {label}" for a, b, label in blocks)


def genschedule():
    out = []
    # Center Hill hourly schedule from USACE Nashville preschedule.
    try:
        import re
        html = fetch("https://www.lrn-wc.usace.army.mil/preschedule.shtml", timeout=20).decode("utf-8", "ignore")
        days = []
        current = None
        for row in re.findall(r"<tr[^>]*>(.*?)</tr>", html, re.S):
            cells = [re.sub(r"<[^>]+>", "", c).strip()
                     for c in re.findall(r"<t[dh][^>]*>(.*?)</t[dh]>", row, re.S)]
            if not cells:
                continue
            if "Center Hill" in cells:
                current = {"day": cells[0], "idx": cells.index("Center Hill"), "hours": []}
                days.append(current)
            elif current and re.fullmatch(r"\d{4}", cells[0] or ""):
                try:
                    mw = float(cells[current["idx"]])
                except Exception:
                    continue
                units = 0 if mw < 20 else (1 if mw <= 60 else 2)
                current["hours"].append((int(cells[0][:2]) - 1, units))
        for day in days[:2]:
            out.append({"dam": f"Center Hill (Caney Fork) {day['day']}",
                        "schedule": _windows(day["hours"])})
    except Exception as e:
        print(f"USACE schedule failed: {e}")
    # TVA dams: predicted average outflow today and tomorrow.
    for code, name in [("SHDT1", "South Holston"), ("WL", "Wilbur (Watauga)"),
                       ("TMFT1", "Tims Ford (Elk)"), ("NRMT1", "Normandy (Duck)")]:
        try:
            doc = json.loads(fetch(f"https://www.tva.com/RestApi/predicted-data/{code}.json"))
            parts = [f"{r['Day'][:5]} avg outflow {r.get('AverageOutflow','?')} cfs" for r in doc[:2]]
            out.append({"dam": name, "schedule": "; ".join(parts)})
        except Exception as e:
            print(f"TVA {name} predicted failed: {e}")
    return out


def alerts():
    # National Weather Service active alerts for the configured point.
    url = f"https://api.weather.gov/alerts/active?point={LATITUDE},{LONGITUDE}"
    doc = json.loads(fetch(url))
    out = []
    for f in doc.get("features", []):
        p = f["properties"]
        out.append({"event": p.get("event", "Weather alert"),
                    "headline": p.get("headline", "")})
    return out


def news():
    items = []
    for source, url, paywall in FEEDS:
        try:
            root = ET.fromstring(fetch(url, timeout=12))
            entries = []
            for item in root.iter("item"):
                t = item.find("title")
                link = item.find("link")
                if t is not None and t.text:
                    entries.append((t.text.strip(),
                                    link.text.strip() if link is not None and link.text else ""))
            for title, link in entries[:3]:
                items.append({"source": source, "title": title[:140], "link": link, "paywall": paywall})
        except Exception as e:
            print(f"feed {source} failed: {e}")
    return items


def fleet():
    try:
        out = subprocess.run(["tailscale", "status"], capture_output=True,
                             text=True, timeout=15).stdout
    except Exception:
        out = ""
    rows = []
    for name in FLEET:
        line = next((ln for ln in out.splitlines() if ln.split()[1:2] == [name]), "")
        status = "not seen" if not line else "offline" if "offline" in line else "online"
        rows.append({"name": name, "status": status})
    return rows


def health():
    rows = []
    try:
        total, used, free = shutil.disk_usage("/")
        rows.append({"name": "Disk free", "value": f"{free // 2**30} GB of {total // 2**30} GB"})
    except Exception:
        pass
    try:
        load = Path("/proc/loadavg").read_text().split()[:3]
        rows.append({"name": "Load (1/5/15 min)", "value": " / ".join(load)})
    except Exception:
        pass
    for unit in ("tvflow.service",):
        try:
            state = subprocess.run(["systemctl", "is-active", unit],
                                   capture_output=True, text=True, timeout=10).stdout.strip()
        except Exception:
            state = "unknown"
        rows.append({"name": unit, "value": state})
    try:
        up = float(Path("/proc/uptime").read_text().split()[0])
        rows.append({"name": "Uptime", "value": f"{up / 86400:.1f} days"})
    except Exception:
        pass
    return rows


def main():
    now = datetime.now()
    today = date.today()
    try:
        old = json.loads(DATA.read_text())
    except Exception:
        old = {}
    data = dict(old)

    sunrise = sunset = ""
    try:
        w = weather()
        cur, daily = w["current"], w["daily"]
        sunrise = datetime.fromisoformat(daily["sunrise"][0]).strftime("%-I:%M %p")
        sunset = datetime.fromisoformat(daily["sunset"][0]).strftime("%-I:%M %p")
        rain_today = daily["precipitation_probability_max"][0]
        rain_tomorrow = daily["precipitation_probability_max"][1]
        data["tiles"] = [
            {"value": f"{round(cur['temperature_2m'])}°F",
             "label": f"{CODES.get(cur['weather_code'], PLACE)} in {PLACE}, wind {round(cur['wind_speed_10m'])} mph"},
            {"value": sunset, "label": "sunset today"},
            {"value": f"{rain_tomorrow}%",
             "label": f"rain chance tomorrow ({rain_today}% today)"},
        ]
        data["forecast"] = [
            {"day": datetime.fromisoformat(d).strftime("%a %b %-d"),
             "cond": CODES.get(c, ""), "hi": f"{round(hi)}°",
             "lo": f"{round(lo)}°", "rain": f"{rain}%"}
            for d, c, hi, lo, rain in zip(
                daily["time"], daily["weather_code"], daily["temperature_2m_max"],
                daily["temperature_2m_min"], daily["precipitation_probability_max"])
        ]
    except Exception as e:
        data.setdefault("tiles", [])
        data.setdefault("forecast", [])
        print(f"weather refresh failed, keeping prior data: {e}")

    data["sunmoon"] = (f"Sunrise {sunrise} · Sunset {sunset} · {moon_phase(today)}"
                       if sunrise else moon_phase(today))
    data["place"] = PLACE
    data["headline"] = now.strftime("%A, %B %-d")
    data["updated"] = now.strftime("Updated %-I:%M %p")
    data["coming"] = [
        {"when": datetime.fromisoformat(d).strftime("%a %b %-d"), "what": what}
        for d, what in COMING if date.fromisoformat(d) >= today
    ] or [{"when": "-", "what": "Nothing dated on the board"}]
    data["countdowns"] = [
        {"days": (date.fromisoformat(d) - today).days, "what": what}
        for d, what in COMING if date.fromisoformat(d) >= today
    ]
    text, ref = VERSES[today.toordinal() % len(VERSES)]
    data["verse"] = {"text": text, "ref": ref}
    sunday = today.fromordinal(today.toordinal() + (6 - today.weekday()) % 7)
    data["faith"] = {
        "studies": (old.get("faith") or {}).get("studies", []),
        "reading": [f"Verse rotation day {today.toordinal() % len(VERSES) + 1} of {len(VERSES)}",
                    "Reading plan slot open for your selection"],
        "church": f"Your church · next Sunday {sunday.strftime('%b %-d')}",
    }

    for key, fn in (("rivers", rivers), ("alerts", alerts), ("news", news), ("genschedule", genschedule)):
        try:
            data[key] = fn()
        except Exception as e:
            data.setdefault(key, [])
            print(f"{key} refresh failed, keeping prior data: {e}")

    data["fleet"] = fleet()
    data["health"] = health()

    # Seed phone-owned structures once; never overwrite them after.
    data.setdefault("teams", [{"name": "Player 1", "score": 0}, {"name": "Player 2", "score": 0}])
    data.setdefault("slides", [
        {"title": "Family photos", "points": ["Curated family photos land here."],
         "notes": "Drop photos in the app photos folder and list them in data.slides."},
    ])

    tmp = DATA.with_suffix(".json.tmp")
    tmp.write_text(json.dumps(data, indent=2) + "\n")
    tmp.replace(DATA)
    print(f"dashboard data refreshed {data['updated']}")


if __name__ == "__main__":
    main()
