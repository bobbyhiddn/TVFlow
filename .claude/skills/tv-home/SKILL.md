---
name: tv-home
description: Replace an Android TV or Google TV Home screen full of ads with TVFlow's own, choose which apps it shows, and restyle it (season, light, colors, landscape). Use when someone wants sponsored content off the Home screen, a simpler or prettier TV Home, only the apps they use, or the old Home back.
---
# A quiet Home screen

It paints its own landscape from the season, the time and the day. It has no internet permission, so it cannot fetch an ad.

1. The TV must be connected (`./tvflow tv connect ADDRESS`). Building needs a Java development kit and Android's build tools: set `JAVA_HOME` and `ANDROID_HOME`.
2. `./tvflow home apps` lists the TV's apps by hours used. Suggest the ones they really use, plus the ones they built, then: `./tvflow home apps com.example.one com.example.two "My web app"`. The rest stay under All apps.
3. A web app needs `./tvflow home link "My web app" http://ADDRESS/tv` first. Leave household keys out of the address: open the page once from `./tvflow link tv` instead.
4. `./tvflow home preview` shows it without changing Home. **Say that Home still leads to the old screen** until the next step.
5. `./tvflow home on` hands over the Home button. It turns off the old Home and, if needed, Google's setup app, checks that Home answers, and puts everything back if it does not.
6. Have them press Home, Input and Settings on the real remote, and restart the TV once when it suits them. Casting from phones can stop after a restart while Google's setup app is off. `./tvflow home off` undoes all of it.

## Change the look while they watch

`./tvflow home set` lists the choices. `home set season autumn`, `home set time dusk`, `home set event dragon` and `home set accent lilac` show on the TV at once. They can do the same under Customize. The newest choice wins. Put trials back to `auto`.

## Change the design

`./tvflow new myhome --template home` makes their own copy, and `tvflow home` uses it from then on.

- `Scene.java` paints the picture. `SKY`, `LAMP`, `SHADE`, `LEAF` and `MEADOW` hold the colors.
- `Lake.java` joins the layers on the graphics chip: clouds, aurora, sunbeams, water. A mistake in its shader shows as a black picture and a `Shader:` line in `adb logcat -s TVFlow`.
- `Show.java` holds the hourly events. Each is a function of time only. `docs/HOME.md` says how to add one.
- `Weather.java` moves snow, petals, fireflies and leaves. All of these run the whole time Home is open, so keep them light.
- `Main.java` is the page: clock, apps, inputs, Customize.
- Draw soft, living shapes. Straight boxes look out of place here.
- `home set event NAME` and `home set skip SECONDS` jump to a moment of an event. Look at several with `./tvflow tv shot`, by day and by night, then put `skip` back to `""` and the rest to `auto`.
- Check the page with the first, last and a middle app chosen, and with All apps scrolled down.
