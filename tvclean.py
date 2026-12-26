"""Turn off tracking and unwanted apps on an Android TV. Nothing is uninstalled, and undo brings it back.

Every rule about what must stay on lives here, not in the skills, and has no override.
"""
import hashlib
import json
import re
import time

import server

NAME = r"[A-Za-z_]\w*(?:\.\w+)+"
# Without these a TV may not start, or may lose its picture, sound, network or remote.
CORE = re.compile(r"""android | android\.ext\..* | com\.android\.(systemui|shell|phone|settings|tv\.settings|bluetooth|keychain|se|vending|location\.fused|providers\..*)
    | com\.(google\.)?android\.(permissioncontroller|packageinstaller|modulemetadata|ext\..*|sdksandbox|networkstack.*|webview|gms|gsf)
    | com\.google\.android\.(overlay\..*|tungsten\.setupwraith|tv\.remote\.service)
    | com\.mediatek\..* | mediatek\..* | com\.cltv\.mal | com\.droidlogic\..* | com\.realtek\.(?!leanbacklauncher).*
    | com\.sony\.dtv\.(tvinput\..*|tvx|tvapi|braviasync.*|sonysystemservice|sonyvendorservice|imeproxy|settings.*|systemupdate|update|networksettings)
    | com\.amazon\.(tcomm|device\.software\.ota.*|tv\.launcher|tv\.settings.*)""", re.X)
HINT = re.compile(r"(^|[._])(acr|samba|alphonso|inscape|anoki|analytics?|telemetry|tracker|adservices?|advert|usagestats?|bugreport\w*|logreport|datareporter|statistic)([._]|$)", re.I)
HOME = "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
INPUTS = "cmd package query-activities --brief -a android.intent.action.VIEW -t vnd.android.cursor.item/channel"
SETTINGS = "cmd package query-activities --brief -a android.settings.SETTINGS"
SERVICES = "pm query-services --components -a android.media.tv.TvInputService"
IN_USE = {"default_input_method": "the keyboard", "screensaver_components": "the screensaver", "enabled_accessibility_services": "an accessibility service"}


class Trouble(Exception):
    pass


def known():
    """{group: (what it means, {package: what it is})} from clean/packages.txt."""
    groups = {}
    for line in (server.ROOT / "clean" / "packages.txt").read_text().splitlines():
        if line.startswith("["):
            name, about = line[1:].split("] ", 1)
            groups[name] = (about, {})
        elif line and not line.startswith("#"):
            package, about = line.split(" | ", 1)
            groups[name][1][package] = about
    return groups


class TV:
    """`shell` runs one command on the TV and gives back what it printed."""

    def __init__(self, shell):
        self.shell = shell
        self.on, self.off = self.packages("-e"), self.packages("-d")
        if "android" not in self.on:
            raise Trouble("The TV did not list its apps, so nothing was done. Is it an Android TV, with debugging allowed?")
        serial = shell("getprop ro.serialno").strip() or shell("getprop ro.build.fingerprint").strip()
        self.record = server.STATE / "clean" / (hashlib.sha256(serial.encode()).hexdigest()[:12] + ".json")

    def packages(self, *flags):
        return set(re.findall(rf"^package:({NAME}|android)\s*$", self.shell(" ".join(["pm list packages --user 0", *flags])), re.M))

    def ours(self):
        """What TVFlow turned off on this TV, and when."""
        try:
            return json.loads(self.record.read_text())
        except FileNotFoundError:
            return {}

    def in_use(self):
        """{package: why it must stay}, asked of this very TV."""
        asked = {why: self.shell(q) for why, q in (("the Home screen", HOME), ("HDMI and live TV", INPUTS), ("Settings", SETTINGS))}
        found = {why: re.findall(rf"^\s*({NAME})/", text, re.M) for why, text in asked.items()}
        if not found["the Home screen"] or not found["Settings"]:
            raise Trouble("The TV did not say which apps run Home and Settings, so it is not safe to turn anything off.")
        found["a TV input"] = re.findall(rf"^\s*({NAME})/", self.shell(SERVICES), re.M)
        for key, why in IN_USE.items():
            found[why] = re.findall(rf"({NAME})/", self.shell(f"settings get secure {key}"))
        found["web pages inside apps"] = re.findall(rf"Current WebView package[^:]*: \(({NAME})", self.shell("dumpsys webviewupdate"))
        return {package: why for why, names in found.items() for package in names}

    def why_not(self, package, used):
        if not re.fullmatch(NAME, package):
            return "that is not an app's package name"
        if CORE.fullmatch(package):
            return "the TV needs it to work"
        if package in used:
            return f"it runs {used[package]}"
        about = self.shell(f"dumpsys package {package}")
        if f"Package [{package}]" not in about:
            return "the TV would not describe it"
        if "android.permission.TV_INPUT_HARDWARE" in about:
            return "it may run the HDMI ports"


def scan(tv):
    """Only reads. Never changes the TV."""
    groups, here = known(), tv.on | tv.off
    listed = {p for _, apps in groups.values() for p in apps}
    result = {"groups": {}, "notes": []}
    for name, (about, apps) in groups.items():
        result["groups"][name] = {"about": about, "on": {p: a for p, a in apps.items() if p in tv.on}, "off": {p: a for p, a in apps.items() if p in tv.off}}
    result["look"] = sorted(p for p in tv.on - listed if HINT.search(p) and not CORE.fullmatch(p))
    result["hidden"] = sorted({p for p in re.findall(rf"({NAME})/[\w.$]*(?:samba\.(?:tv|ssm)|sambatv|alphonso|inscape|anoki|\bacr\b)", tv.shell("dumpsys package r"), re.I) if p in tv.on - listed})
    result["back"] = sorted(set(tv.ours()) & tv.on)
    result["outside"] = sorted(p for p, by in re.findall(rf"^package:({NAME})\s+installer=(\S+)", tv.shell("pm list packages -3 -i --user 0"), re.M)
                               if by not in ("com.android.vending", "com.amazon.venezia") and p in here)
    notes = result["notes"]
    if "test-keys" in tv.shell("getprop ro.build.tags"):
        notes.append("Its system is signed with public test keys, which is common on cheap boxes that ship with malware. Turning apps off cannot fix that.")
    if tv.shell("getprop ro.adb.secure").strip() == "0":
        notes.append("Anyone on the network can control it without being asked. Turn network debugging off when you finish.")
    proxy = tv.shell("settings get global http_proxy").strip()
    if proxy not in ("", "null", ":0"):
        notes.append("Its web traffic goes through a proxy. If nobody set that up on purpose, remove it in the network settings.")
    helpers = {p for key in ("enabled_accessibility_services", "enabled_notification_listeners") for p in re.findall(rf"({NAME})/", tv.shell(f"settings get secure {key}"))}
    for p in sorted(helpers & set(result["outside"])):
        notes.append(f"{p} was not installed from a store and can read the screen or notifications.")
    return result


def note(tv, package):
    """Written down before the change, so undo works even if the connection drops right after."""
    server.write(tv.record, json.dumps({**tv.ours(), package: time.strftime("%Y-%m-%d")}, indent=2))


def others(tv, but):
    """Apps besides `but` that can be Home. Setup and Settings answer too, but only as a fallback."""
    return set(re.findall(rf"^\s*({NAME})/", tv.shell(HOME), re.M)) - {but, "com.google.android.tungsten.setupwraith", "com.android.tv.settings", "com.android.settings"}


def turn_off(tv, wanted):
    """`wanted` holds group names and package names. Gives back (turned off, {kept on: why})."""
    groups, packages = known(), []
    for word in wanted:
        if word == "ask":
            raise Trouble("Those are useful to some homes. Name each one to turn off.")
        packages += [p for p in groups[word][1] if p in tv.on] if word in groups else [word]
    kept, done, used = {}, [], tv.in_use()
    for p in dict.fromkeys(packages):
        why = "it is already off" if p in tv.off else "it is not on this TV" if p not in tv.on else tv.why_not(p, used)
        if why:
            kept[p] = why
            continue
        note(tv, p)
        tv.shell(f"pm disable-user --user 0 {p}")
        done.append(p)
    still = tv.packages("-e") if done else set()
    if done and "android" not in still:
        raise Trouble("The TV stopped answering, so the result is unknown. Run: tvflow clean scan")
    for p in [p for p in done if p in still]:
        done.remove(p)
        kept[p] = "the TV refused"
        server.write(tv.record, json.dumps({k: v for k, v in tv.ours().items() if k != p}, indent=2))
    return done, kept


def undo(tv, wanted=()):
    """Turn back on only what TVFlow turned off. Gives back (on again, {still off: why})."""
    ours = tv.ours()
    packages = list(wanted) or list(ours)
    kept = {p: "TVFlow did not turn it off" for p in packages if p not in ours}
    tried = [p for p in packages if p in ours]
    for p in tried:
        if p in tv.off:
            tv.shell(f"pm enable --user 0 {p}")
    off = tv.packages("-d") if tried else set()
    if tried and "android" not in tv.packages("-e"):
        raise Trouble("The TV stopped answering. Run the same command again.")
    done = [p for p in tried if p not in off]
    kept.update({p: "the TV refused" for p in tried if p in off})
    server.write(tv.record, json.dumps({p: d for p, d in ours.items() if p not in done}, indent=2))
    return done, kept


def report(found):
    lines = []
    for name, group in found["groups"].items():
        lines.append(f"\n{name}: {group['about']}")
        lines += [f"  ON   {p}  ({a})" for p, a in group["on"].items()] + [f"  off  {p}  ({a})" for p, a in group["off"].items()]
        if not group["on"] and not group["off"]:
            lines.append("  none")
    for key, title in (("back", "TVFlow turned these off, but they are on again (often after an update):"),
                       ("hidden", "Screen recognition also seems to live inside these. Look before touching them:"),
                       ("look", "Not in TVFlow's list, but the name suggests tracking. Look before touching them:"),
                       ("outside", "Not installed from an app store. Fine if someone here installed them:"),
                       ("notes", "Worth knowing:")):
        if found[key]:
            lines += ["\n" + title] + ["  " + x for x in found[key]]
    return "\n".join(lines).strip()
