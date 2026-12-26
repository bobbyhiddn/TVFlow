# TVFlow

Put an app on your TV, use your phone as the remote, and change the app while you talk about it.

- **The TV** shows one web page. Any TV with a browser works.
- **The phone** scans a code on the TV and becomes the remote. It shows a small live copy of the TV screen.
- **You, or a coding agent,** save a file or run one command. Every screen follows at once.

It needs Python 3.10 or newer on Linux or macOS. There is nothing else to install (pictures from `shots` need Chromium or Chrome), no account and no cloud: it runs on your computer and stays on your home network.

![The TV](docs/tv.png)

<img src="docs/phone.png" width="260" alt="The phone remote, with its live copy of the TV">

## Start

```sh
./tvflow new garden --template dashboard
./tvflow serve garden
```

Open `http://127.0.0.1:8780/tv` to see it on this computer. For the TV, run `./tvflow link tv` and open that address in the TV's browser once. It holds the household key, so keep it private. Phones scan the code on the TV.

## Templates

| Template | What it is | Phone pattern |
|---|---|---|
| `starter` | One screen, as small as it gets | Pick a screen |
| `dashboard` | Numbers, a table, and a chart you can open up | Open and back out |
| `checklist` | A shared list, by person | Filter, and tick |
| `slideshow` | Slides with pictures | Step through, with private notes |
| `scoreboard` | Keep score at game night | Count up and down, and ask before clearing |
| `home` | A Home screen for Android TVs, with no ads and a landscape it paints itself | Uses the TV's remote: see [a quiet Home screen](docs/HOME.md) |
| `homedashboard` | A full household board: today, rivers, briefing, faith, photos, trivia, home, fleet, music | Steer, step photos, keep trivia score, stop music |

`./tvflow new NAME --template TEMPLATE` copies one to `apps/NAME`. That folder is yours and git ignores it.

## An app

| File | What it holds |
|---|---|
| `screens.js` | What the TV draws, and the extra controls each screen puts on the phone |
| `data.json` | The facts the screens show |
| `style.css` | Colors and looks |
| `actions.py` | Optional: what a phone may change in the data |
| `public.py` | Optional: a function `public(data)` that trims what leaves the computer |

```js
app({name: 'Garden'});

screen('Beds', c => [
  h('h1', {}, 'What is growing where'),
  card('', bars(c.data.beds, name => c.move({bed: name}))),
], {
  phone: c => rows(c.data.beds, b => c.move({bed: b.name})),
});
```

`c.data` is your data. `c.view` is what is open, shared by the TV and every phone. `c.move()` changes the view, `c.go()` changes the screen, and `c.act()` runs one of your actions.

- [Phone controls: the pieces and when to use each](docs/PHONE.md)
- [Making it look right on a TV](docs/TV.md)

## Change it while you talk

```sh
./tvflow set tiles.0.value "4 of 5"     # change a fact
./tvflow show Beds bed="Long bed"       # put it on the TV, already open
./tvflow say "Dinner in ten minutes"    # a message across the screen
./tvflow undo                           # take back the last change
./tvflow shots                          # a picture of every screen, and which ones do not fit
```

[CLAUDE.md](CLAUDE.md) tells a coding agent how to work this way.

## Clean up an Android TV

![TVFlow's Home screen](docs/home.jpg)

```sh
./tvflow tv connect 192.0.2.10          # the TV's address
./tvflow clean scan                     # what tracks, advertises or came from nowhere; changes nothing
./tvflow clean off watching tracking ads demo
./tvflow home on                        # a quiet Home screen in place of the one with ads
./tvflow home off && ./tvflow clean undo   # put everything back
```

Nothing is uninstalled, and TVFlow refuses to touch what runs the picture, the inputs, Settings or the network. More in [docs/HOME.md](docs/HOME.md).

Coding agents get three skills for this in `.claude/skills`: `clean-tv`, `tv-home` and `tv-privacy`, which also covers Samsung, LG, Roku, Vizio and Fire TV.

## Keep it running (Linux)

```sh
./tvflow service > ~/.config/systemd/user/tvflow.service
systemctl --user enable --now tvflow
```

## Safety

- The TV and phone pages need the household key. It is made on first run, kept in `state/`, and never committed.
- A phone can look, steer, and run the actions you list. It cannot read files, change other data, or write messages on the TV.
- Everything in `data.json` goes to the TV and phones unless `public.py` trims it. If `public.py` fails, nothing is sent.
- The home network side uses plain HTTP. Use it on a network you trust, and never open its port to the internet.
- To make every device connect again, delete `state/home_key`.

## Settings

| Variable | Default | |
|---|---|---|
| `TVFLOW_PORT` | 8780 | This computer only |
| `TVFLOW_HOME_PORT` | 8790 | The TV and phones |
| `TVFLOW_IP` | found for you | This computer's home network address |
| `TVFLOW_APP` | the last app served | An app folder anywhere |
| `TVFLOW_STATE` | `state/` | The key, settings and undo copies |

## Tests

```sh
python3 test_tvflow.py
```

## License

[MIT](LICENSE). The bundled QR code library, and the lists behind `clean/packages.txt`, are MIT too: see [THIRD_PARTY.md](THIRD_PARTY.md).
