---
name: tv-privacy
description: Turn off a smart TV's own tracking in its menus and on the network, for any brand (Samsung, LG, Roku, Vizio, Fire TV, Sony, TCL, Hisense). Use when a TV has no Android debugging, when someone asks about ACR or their TV spying on them, or after clean-tv.
---
# Privacy settings on any TV

Most smart TVs can recognize what is on the screen, HDMI included, and report it. That is called automatic content recognition (ACR). Menus move between models and versions: use these as a start, look up the exact model, and have the person read you what they see.

| TV | Where to look | Turn off |
|---|---|---|
| Samsung | Settings > Terms & Privacy, or Privacy Choices | Viewing Information Services, interest-based ads |
| LG | Settings > General > System > Additional Settings | Live Plus. Then withdraw the Viewing Information agreement under Support > Privacy & Terms |
| Roku, and TCL or Hisense with Roku | Settings > Privacy > Smart TV Experience | Automatic Content Recognition, or "Use info from TV inputs" |
| Vizio | All Settings > Privacy & Legal, or Admin & Privacy | Viewing Data |
| Fire TV | Settings > Preferences > Privacy Settings | Automatic Content Recognition, device and app usage data, interest-based ads |
| Sony | Settings > System Preferences or Privacy | Samba Interactive TV |
| Any Google TV | Settings > Privacy | Usage and diagnostics, ad personalization |

Sources: [Consumer Reports](https://www.consumerreports.org/electronics/privacy/how-to-turn-off-smart-tv-snooping-features-a4840102036/), [RTINGS](https://www.rtings.com/tv/learn/research/smart-tv-tracking), [Malwarebytes](https://www.malwarebytes.com/blog/news/2026/03/samsung-tvs-stop-spying-on-viewers-in-texas-heres-how-to-disable-acr-anywhere).

## On the network

Some TVs are reported to keep sending after the setting is off, so a block on the router or on a DNS filter such as Pi-hole is a good second layer. Known screen-recognition hosts: `samba.tv`, `alphonso.tv`, `samsungacr.com`, `acr-us-prd.samsungcloud.tv`, `tvinteractive.tv`, `acr.unruly.co`, `scribe.logs.roku.com`. A TV can go around DNS, so check the filter's log. Change someone's router only if they ask.

The strongest option is to keep the TV off the network and use a separate streaming box.

## Be honest

- These settings reduce what is collected. The maker still learns some things, and the apps have their own tracking.
- Updates can turn settings back on. Suggest checking again every few months.
