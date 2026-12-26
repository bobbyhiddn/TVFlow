# Making it look right on a TV

- **Fit one screen.** Run `./tvflow shots`: it says how many pixels too tall each screen is. If it must scroll, put what matters first.
- **Lead with the answer.** Make the heading say it ("3 left for Ada"), and let the chart back it up.
- **Text sizes follow the screen's width,** so use `rem`, not `px`. Nothing under about 0.9rem can be read from a couch.
- **Never rely on color alone.** Put the number or word beside it.
- **Some TV browsers darken light pages by force.** `color-scheme:dark` in `web/base.css` stops that. Keep it, and set your own colors by hand, even on a white page.
- **Pictures** go in the app's folder and are served from `/app/`. Pages load nothing from other websites.
- **Your code shares one page with TVFlow's.** If a name such as `list` or `step` is already taken, the browser says so: pick another.
- **A mistake in a screen** shows the error on that screen. The other screens keep working.

## The TV's own remote

Up and Down move between buttons, or scroll if there are none. OK presses, Left and Right change screens, and Back closes what is open.

## Android and Google TV

Turn on developer options and network debugging on the TV, then:

```sh
./tvflow tv connect 192.0.2.10    # the TV's address; accept the question on the TV
./tvflow tv open                  # opens the app in the TV's browser
./tvflow tv shot real.png         # a photo of what is really on the TV
./tvflow tv wake                  # clears the screensaver, but never turns the TV on
```

### Without the browser

`./tvflow shell on` installs a small app of our own that shows your web apps full screen. The remote's arrows, OK and Back reach the page as keys, there are no tabs or address bar, and the page stops when you leave it. It uses the TV's own web engine, so pages look the same, and it only opens addresses on the home network. It needs the same tools as [the Home screen](HOME.md). Tiles on that Home use it by themselves.

Each app needs its key once more: `./tvflow tv open`. For another app, send its address through a pipe so the key stays out of your shell history: `some-command | ./tvflow shell open -`. `./tvflow shell off` goes back to the browser.

`./tvflow shell say "Dinner is ready"` shows a short message over whatever is playing. It fades by itself. Only a computer allowed to debug the TV can send one.

Check with `tv shot` before you trust a layout: TV browsers have their own fonts and opinions. Network debugging gives full control of the TV, so turn it off if you do not need it.
