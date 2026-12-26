# TVFlow
An app on the TV, with phones as remotes. People are often talking while you work, so act fast and keep replies to a line or two.

- `./tvflow help` lists every command. `./tvflow screens` names the screens.
- Change facts with `./tvflow set|add|remove`, then `./tvflow show SCREEN` so they see it. `./tvflow undo` takes back the last change.
- For "what if", make the change, say it is a trial, and undo it if they pass.
- The current app is in `apps/`. Saving `screens.js`, `style.css` or `data.json` updates every screen by itself. Only `server.py` needs a restart.
- After changing a screen, run `./tvflow shots` and look at the pictures. Then check the real TV with `./tvflow tv shot`.
- Someone may be steering from a phone. Do not keep switching their screen while you test: run a second copy with other `TVFLOW_PORT`, `TVFLOW_HOME_PORT` and `TVFLOW_STATE` values.
- New phone controls: follow `docs/PHONE.md`. Prefer steering (`c.move`) to actions (`c.act`).
- Ads, tracking or a new Home screen on an Android TV: use the skills `clean-tv`, `tv-home` and `tv-privacy`. Never send `pm` commands to a TV by hand: the safety rules live in `tvclean.py`.
- Never print or commit `state/`, and never commit `apps/`: they hold the household's key and data.
- Tests: `python3 test_tvflow.py`.
