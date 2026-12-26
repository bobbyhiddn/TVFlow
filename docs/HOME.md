# A quiet Home screen

`./tvflow home on` replaces an Android or Google TV's Home screen with one that shows the time, your apps, and a mountain lake. There are no rows of suggestions, and the app has no internet permission, so it cannot fetch any.

The landscape is painted on the TV. Each day gets new mountains. The season sets the trees, the snow and what drifts through the air. The light follows the clock, from dawn to stars, and the moon has its real phase. December, Halloween, New Year and the Fourth of July bring small extras.

```sh
./tvflow home apps                       # what is installed, by hours used
./tvflow home link Garden http://192.0.2.20:8790/tv
./tvflow home apps com.example.video Garden
./tvflow home preview                    # look, without changing anything
./tvflow home on                         # make it the TV's Home
./tvflow home set season spring          # changes at once; the TV's Customize page does the same
./tvflow home off                        # the old Home comes back, and this one is removed
```

On the TV: hold OK on an app to move it. Under All apps, hold OK to hide or show one.

## What it needs

A Java development kit, and Android's `build-tools` and one `platform` from `sdkmanager`. Set `JAVA_HOME` and `ANDROID_HOME`. The TV needs Android 8 or newer with network debugging on. The app is signed with a key made in `state/`, which stays on your computer. Keep it, or the next version will not install over this one.

## What it changes on the TV

It turns off the old Home app and, on Google TV, the setup app that would otherwise take its place. It leaves the setup app alone if your Wi-Fi network belongs to it, because the TV would forget the network. If the Home button does not end up on the new screen, everything is put back. Casting from phones can stop after a restart while the setup app is off.

## Make it yours

`./tvflow new myhome --template home` copies the app to `apps/myhome`, and `tvflow home` builds that copy from then on. `Scene.java` paints, `Weather.java` moves things, and `Main.java` is the page.

To see pictures without showing them on the TV, let the TV paint to a file (season, hour, any number, file):

```sh
adb push state/home.apk /data/local/tmp/r.apk
adb shell "CLASSPATH=/data/local/tmp/r.apk app_process -Xmx512m / tv.flow.home.Render autumn 18.5 7 /data/local/tmp/r.jpg"
adb pull /data/local/tmp/r.jpg
```

# Cleaning

`./tvflow clean scan` compares the TV's apps with `clean/packages.txt` and changes nothing.

| Group | What is in it |
|---|---|
| `watching` | Recognizes what is on the screen and reports it |
| `tracking` | Reports how the TV is used |
| `ads` | Ads, promotions, and apps that install others |
| `demo` | Shop displays |
| `ask` | Useful to some homes, so each one must be named |

`./tvflow clean off GROUP` turns those apps off for the TV's main user. Nothing is uninstalled. What was turned off is written to `state/` first, and `./tvflow clean undo` turns exactly that back on. Apps that were already off stay off.

TVFlow asks the TV what runs Home, Settings, the inputs, the keyboard and the screensaver, and refuses to turn those off. It also refuses Android's own core. There is no override. It cannot see inside the maker's system software, so a clean scan does not prove a TV is free of tracking.
