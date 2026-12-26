---
name: clean-tv
description: Find and turn off tracking, ads, shop demos and unwanted apps on a connected Android TV or Google TV, reversibly. Use when someone wants bloatware, spyware, ads or sponsored content off their TV, wants to know what their TV reports, or wants such a cleanup undone or repeated after an update.
---
# Clean a TV

Only on a TV the person owns or runs. It works on Android TV and Google TV. For Samsung, LG, Roku, Vizio, or a Fire TV that refuses, use `tv-privacy`.

1. **Connect.** `./tvflow tv connect ADDRESS`. If it fails: on the TV, open Settings > System > About, press OK on the build number seven times, then turn on USB or network debugging in Developer options. Someone must accept the question on the TV.
2. **Look.** `./tvflow clean scan` changes nothing. Tell them in plain words what is on, starting with what watches the screen.
3. **Turn off** what they agree to: `./tvflow clean off watching tracking ads demo`. If they already asked for ads and tracking to go, that is agreement for those four groups.
4. **Ask about the `ask` group** in one question: remote support, voice search, casting, streaming apps, the screen reader. Turn off only what they name: `./tvflow clean off com.example.app`.
5. **Check.** Have them press Home, Input, Settings and Volume on the real remote and open one streaming app. Something wrong? `./tvflow clean undo`, or name one app to undo only that.
6. **Finish.** Do the menu settings in `tv-privacy`: they stop what no app list can. Ads on the Home screen itself come from the Home app: offer `tv-home`. Turn network debugging off if nothing else needs it.

## Rules

- Never send `pm uninstall`, `pm disable-user` or `pm clear` yourself, not even to get around a refusal. `tvclean.py` refuses what the TV needs, and it writes down what it changed so undo works.
- `look` and `hidden` in the scan are clues, not proof. Read `adb shell dumpsys package NAME`, look the name up, and say what you are unsure of before turning one off.
- `outside` means not installed from a store. It may be something they or you built. Ask.
- Updates can turn things back on. `clean scan` lists those under "on again".
- **Do not promise a TV is free of spyware.** This turns off known apps. It cannot see inside the maker's system software. If the scan reports public test keys, or it is a no-name box that came with "free" streaming, say that malware can live in the system itself, where no app list reaches. The safe answer is to take it off the network or replace it.
- Adding to `clean/packages.txt`: only names seen on a real TV, with what they do. If turning it off can cost someone a feature, it goes in `ask`.
