"""Build TVFlow's quiet Home screen and put it on the TV in place of one that shows ads."""
import json
import os
import re
import shlex
import shutil
import subprocess
import tempfile
import time
import zipfile
from pathlib import Path

import server
import tvclean

SHELL = "tv.flow.shell"  # Our own full-screen window for web apps, in shell/
APP, SETUP = "tv.flow.home", "com.google.android.tungsten.setupwraith"
RESOLVE = "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
STOCK = ("com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher")


def newest(folder):
    found = sorted(folder.glob("*"), key=lambda p: [int(n) for n in re.findall(r"\d+", p.name)])
    if not found:
        raise tvclean.Trouble(f"Android's build tools are missing from {folder}. Install build-tools and a platform with sdkmanager, and set ANDROID_HOME.")
    return found[-1]


def source_folder():
    """Your own copy if you made one with: tvflow new NAME --template home"""
    own = server.ROOT / "apps" / server.config().get("home", " ")
    return own if (own / "AndroidManifest.xml").exists() else server.ROOT / "templates" / "home"


def build(source=None, name="home"):
    """The app as an APK in state/, signed with a key made here that never leaves this computer."""
    sdk = Path(os.environ.get("ANDROID_HOME") or Path.home() / "Android" / "Sdk")
    tools, jar = newest(sdk / "build-tools"), newest(sdk / "platforms") / "android.jar"
    java = [shutil.which(t, path=os.pathsep.join([os.path.join(os.environ.get("JAVA_HOME", ""), "bin"), os.environ.get("PATH", "")])) for t in ("javac", "keytool")]
    if not all(java):
        raise tvclean.Trouble("Install a Java development kit first, or set JAVA_HOME.")
    source, key, out = source or source_folder(), server.STATE / "home.keystore", server.STATE / f"{name}.apk"
    server.STATE.mkdir(mode=0o700, parents=True, exist_ok=True)

    def run(*command):
        done = subprocess.run([str(c) for c in command], capture_output=True, text=True, timeout=120)
        if done.returncode:
            raise tvclean.Trouble(f"{Path(command[0]).name} failed:\n{(done.stdout + done.stderr).strip()[-1500:]}")

    if not key.exists():
        run(java[1], "-genkeypair", "-keystore", key, "-storepass", "tvflow", "-alias", "home", "-keyalg", "RSA", "-keysize", "2048", "-validity", "20000", "-dname", "CN=TVFlow")
    with tempfile.TemporaryDirectory() as t:
        t = Path(t)
        run(tools / "aapt2", "compile", "--dir", source / "res", "-o", t / "res.zip")
        run(tools / "aapt2", "link", "-I", jar, "--manifest", source / "AndroidManifest.xml", "--min-sdk-version", 26, "--target-sdk-version", 34, "--version-code", 1, "--version-name", 1, "-o", t / "raw.apk", t / "res.zip")
        run(java[0], "-nowarn", "-Xlint:-options", "-source", "8", "-target", "8", "-bootclasspath", f"{jar}{os.pathsep}{tools / 'core-lambda-stubs.jar'}", "-d", t / "classes", *source.glob("src/**/*.java"))
        run(tools / "d8", "--release", "--min-api", 26, "--lib", jar, "--output", t, *t.glob("classes/**/*.class"))
        with zipfile.ZipFile(t / "raw.apk", "a") as apk:
            apk.write(t / "classes.dex", "classes.dex")
        run(tools / "zipalign", "-f", 4, t / "raw.apk", t / "flat.apk")
        run(tools / "apksigner", "sign", "--ks", key, "--ks-pass", "pass:tvflow", "--out", out, t / "flat.apk")
    return out


def home(tv):
    """The package that answers the Home button now."""
    found = re.findall(rf"^\s*({tvclean.NAME})/", tv.shell(RESOLVE), re.M)
    return found[-1] if found else ""


CHOICES = {"season": "auto winter spring summer autumn", "time": "auto dawn day dusk night", "event": "auto geese lanterns whale koi starlings balloons butterflies dragon jellyfish lotus", "motion": "on off", "accent": "auto gold lilac rose mint ice",
           "across": "10 5 6 7 8 9", "rows": "1 2", "names": "chosen all none", "clock": "large small none", "rest": "3 10 never", "south": "no yes"}


def sent(tv):
    said = tv.shell("settings get global tvflow_home").strip()
    return {} if said in ("", "null") else json.loads(said)


def choose(tv, **more):
    """Send settings to Home. It changes at once if it is on the screen. The newest choice wins, here or on the TV."""
    for key, value in more.items():
        if key in CHOICES and value not in CHOICES[key].split():
            raise tvclean.Trouble(f"{key} can be: {CHOICES[key]}")
        if key not in (*CHOICES, "landscape", "skip", "links", "first", "hide"):
            raise tvclean.Trouble("You can set: " + ", ".join((*CHOICES, "landscape")))
        if key in ("landscape", "skip") and not re.fullmatch(r"\d{0,9}", value):
            raise tvclean.Trouble('landscape is a number, or "" for a new one every day. skip is how many seconds into a chosen event to begin, or "".')
    config, now = sent(tv), int(time.time() * 1000)
    config.update({k: [v if isinstance(v, str) else json.dumps(v), now] for k, v in more.items()})
    tv.shell("settings put global tvflow_home " + shlex.quote(json.dumps(config, separators=(",", ":"))))


def value(config, key):
    """A list that was sent to Home before."""
    return json.loads(config[key][0]) if key in config else []


def on_tv(tv):
    """Apps the TV would show on a Home screen."""
    return sorted(set(re.findall(rf"^\s*({tvclean.NAME})/", tv.shell("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER"), re.M)) - {APP})


def used(tv):
    """What the TV itself recorded, most used first."""
    said = tv.shell("dumpsys usagestats").split("In-memory yearly stats")[-1]
    hours = {p: sum(int(n) * 60 ** i for i, n in enumerate(reversed(t.split(":")))) / 3600 for p, t in re.findall(r'package=(\S+) totalTimeUsed="([\d:]+)"', said)}
    return "\n".join(f"{hours.get(p, 0):8.1f} hours  {p}" for p in sorted(on_tv(tv), key=lambda p: -hours.get(p, 0)))


def apps(tv, wanted):
    """Show only these, in this order. Web apps go by their name."""
    links, there = {l["name"]: l["url"] for l in value(sent(tv), "links")}, on_tv(tv)
    unknown = [w for w in wanted if w not in there and w not in links]
    if unknown:
        raise tvclean.Trouble("Not on this TV: " + ", ".join(unknown))
    first = [links.get(w, w) for w in wanted]
    choose(tv, first=first, hide=[p for p in [*there, *links.values()] if p not in first])


def link(tv, name, url=None):
    config = sent(tv)
    links = [l for l in value(config, "links") if l["name"] != name]
    if url:
        if not re.fullmatch(r"https?://[^\s\"\\]+", url):
            raise tvclean.Trouble("Give the whole address, such as http://192.0.2.10:8790/tv")
        links.append({"name": name, "url": url})
    choose(tv, links=through(tv, links))


def through(tv, links, shell=None):
    """Pages on the home network open in our own window, if it is installed. Others open in the TV's browser."""
    shell = SHELL in tv.packages("-e") if shell is None else shell
    inside = r"https?://(10\.\d+|172\.(1[6-9]|2\d|3[01])|192\.168)\.\d+\.\d+[:/]"
    return [{**{k: v for k, v in l.items() if l.get("app") != SHELL or k != "app"}, **({"app": SHELL} if shell and re.match(inside, l["url"] + "/") else {})} for l in links]


def window(tv, on):
    links = value(sent(tv), "links")
    if links:
        choose(tv, links=through(tv, links, on))


def in_front(tv):
    return APP in tv.shell("dumpsys activity activities | grep -E 'mResumedActivity|mFocusedApp|topResumedActivity'")


def switch(tv, wait=1):
    """Make TVFlow's Home the TV's Home, or put everything back and say why not."""
    old = home(tv)
    if old == APP:
        return []
    if APP not in tv.packages("-e"):
        raise tvclean.Trouble("TVFlow's Home is not installed on the TV.")
    tv.shell(f"am start -W -n {APP}/.Main")
    time.sleep(wait)
    if not in_front(tv):
        raise tvclean.Trouble("TVFlow's Home did not start, so the old one was left alone.")
    done = []
    tv.shell(f"cmd package set-home-activity --user 0 {APP}/.Main")
    steps = [p for p in (*STOCK, SETUP) if p in tv.on]  # Google's setup app also answers Home when Google's Home is off.
    for p in steps:
        if home(tv) == APP:
            break
        if p == SETUP and not safe_without_setup(tv):
            break
        tvclean.note(tv, p)
        tv.shell(f"pm disable-user --user 0 {p}")
        done.append(p)
        tv.shell(f"cmd package set-home-activity --user 0 {APP}/.Main")
    if home(tv) != APP:
        tv.off |= set(done)
        tvclean.undo(tv, done)
        raise tvclean.Trouble(f"The TV would not hand over the Home button from {old}, so everything was put back.")
    return done


def safe_without_setup(tv):
    """A Wi-Fi network saved during setup is deleted with the setup app, and the TV drops off the network."""
    owners = re.findall(r"cname=(\S+)", tv.shell("dumpsys wifi | grep -o 'cname=[^ ]*'"))
    return bool(owners) and not any(SETUP in o for o in owners)


def back(tv):
    """Give Home back to the TV's own launcher, then take TVFlow's off."""
    ours = [p for p in (*STOCK, SETUP) if p in tv.ours()]
    done, kept = tvclean.undo(tv, ours) if ours else ([], {})
    if kept or not (tv.packages("-e") & set(STOCK) or tvclean.others(tv, APP)):
        raise tvclean.Trouble("The TV's own Home did not come back on, so TVFlow's was left in place.")
    tv.shell(f"pm uninstall --user 0 {APP}")
    tv.shell("settings delete global tvflow_home")
    tv.shell("input keyevent KEYCODE_HOME")
    return done
