# Home dashboard template

A full household board for the TV: clock and verse, weather, rivers,
calendar, a briefing with audio, daily studies, a photo screensaver,
trivia, smart-home counts, host health, and music. It grew out of a
real living-room dashboard; everything personal was stripped out and
the seed data is example only.

## Try it

```sh
./tvflow new home --template homedashboard
./tvflow serve home
```

Then edit the CONFIG block at the top of `apps/home/update_dashboard.py`
(place, latitude, longitude, timezone, rivers, feeds) and refresh:

```sh
python3 apps/home/update_dashboard.py
pip install qrcode   # once, for the scan codes
python3 apps/home/make_qr.py
```

Run the updater on a timer (cron or systemd) to keep weather, rivers,
headlines, and the generation schedule current. It preserves keys it
does not own: calendar, briefing, home, finance, video, slides, teams.

## Tabs

| Tab | What it shows |
|---|---|
| Today | Big clock, date, verse of the day, weather tiles, coming up, headline ticker, weather alerts |
| Rivers | USGS flows with wading bands, plus a generation schedule: hourly units from the US Army Corps of Engineers Nashville preschedule and predicted average outflow from Tennessee Valley Authority dams. Wadeable windows are the off blocks |
| Week | Seven-day forecast, sunrise, sunset, moon phase |
| Calendar | Next seven days and countdowns, from `data.calendar` and `data.countdowns` |
| Briefing | Top stories card with a scan code, daily and weekly audio players (playing one pauses the music inset and the other player), and headlines each with its own scan code. Default feeds are free to read; a paywalled feed gets a tag beside its name |
| Faith | Verse of the day and daily Bible studies with scan codes (Reformed-leaning defaults, swap in `data.faith.studies`) |
| Photos | Slideshow with side arrows and phone stepping. Doubles as the screensaver: any other tab hands over to Photos after five idle minutes, plates advancing every 20 seconds. Briefing and Trivia are exempt and stay until steered off |
| Trivia | Up to six participants, category pills, shuffled questions that do not repeat in the same order, reveal, point awards, score corrections, add and remove participant, reset game. Phone keeps score too |
| Home | Smart-home count tiles from `data.home.tiles` (lights, plugs, other, responsive). Fill from your own source; no account code is included |
| Fleet | Host health table with load, memory, and disk bars from `data.fleethealth`. Fill from your own collector |
| Music | YouTube stations in categories (Lofi, Praise, Classical Lofi) with artwork overlay, previous and next, pause, and a dockable corner inset that keeps playing while you browse other tabs. The cross hides the inset; a Music pill brings it back. Clicking the inset opens the Music tab without changing station |
| Finance | Hidden from the menu on purpose. Spend-versus-line bars, cash donut, monthly history, account list, all from `data.finance`. Show it only when you mean to: `./tvflow show Finance`. Seed figures are zero |

## Notes and limits

- Music and Briefing audio need two server policy allowances, included
  in this pull request: the content security policy allows framing
  `https://www.youtube-nocookie.com` and loading artwork from
  `https://i.ytimg.com`, and `.mp3` joins the shared file types so
  briefing audio in the app folder can play. Embedded video picture
  can render black in some TV web views; the artwork overlay is the
  visual, and audio plays either way.
- Station artwork, photos, QR codes, and mp3 files are referenced by
  path (`photos/...`, `daily.mp3`, `roundup.mp3`) and are not included.
  Missing artwork hides itself; missing QR codes and audio show as
  empty slots until you add files. `make_qr.py` generates the codes.
- Tennessee Valley Authority publishes hourly unit schedules only in
  its own app and phone line, so its dams show daily predicted average
  outflow. The Corps preschedule is true hourly. Generation schedules
  change without notice; check live numbers before wading.
- The Finance screen pattern keeps figures off the television unless
  someone shows the screen on purpose. Nothing here fetches bank data.
- Late night: the theme dims after 10 PM, and overnight hours park on
  Today.

## Display: kiosk browser

The dashboard is plain web content and runs in any browser. The
household build this template came from displays it through Fully
Kiosk Browser (regular edition, sideloaded on a Fire TV Cube) pointed
at the dashboard address, with Keep Screen On, Unlock Screen, and
Launch on Boot enabled. That removed the stock browser chrome, kept
the household cookie, stopped the device screensaver from covering
the dashboard, and restored the dashboard unattended after a power
cut, which is what makes it behave like an appliance instead of a web
page. The free trial carries a watermark; the PLUS single license
removes it. Set the device screensaver to never start: the Photos
screensaver after five idle minutes is part of the template and is
separate from the device screensaver.

Human-Curated, AI-Enabled.
