#!/usr/bin/env python3
"""Make QR code images for the Briefing and Faith tabs.

Reads data.json next to this script: one code per headline link
(photos/headline-N.png), one per faith study (photos/study-N.png),
and the briefing roundup link (photos/roundup-qr.png). Needs the
qrcode package: pip install qrcode. Run after update_dashboard.py
so headline codes match the current stories.
"""
import json
from pathlib import Path

import qrcode

APP = Path(__file__).resolve().parent
data = json.loads((APP / "data.json").read_text())
photos = APP / "photos"
photos.mkdir(exist_ok=True)

for i, item in enumerate(data.get("news", [])):
    if item.get("link"):
        qrcode.make(item["link"]).save(photos / f"headline-{i}.png")
for i, study in enumerate((data.get("faith") or {}).get("studies", [])):
    if study.get("url"):
        qrcode.make(study["url"]).save(photos / f"study-{i}.png")
link = (data.get("briefing") or {}).get("link")
if link:
    url = link if link.startswith("http") else "https://" + link
    qrcode.make(url).save(photos / "roundup-qr.png")
print("QR codes written to", photos)
