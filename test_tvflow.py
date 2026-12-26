import http.client
import json
import re
import sys
import shutil
import tempfile
import threading
import unittest
from pathlib import Path

import server
import tvclean
import tvhome

JSON = {"Content-Type": "application/json"}


class Base(unittest.TestCase):
    template = "checklist"

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        server.STATE = Path(self.tmp.name, "state")
        server.APP = Path(self.tmp.name, "app").resolve()
        shutil.copytree(server.ROOT / "templates" / self.template, server.APP)
        server.LIVE.update(screen=None, note="", scroll=0, view={})
        self.webs = [server.Server(("127.0.0.1", 0), kind) for kind in (server.Local, server.Handler)]
        self.local, self.home = [w.server_address[1] for w in self.webs]
        for w in self.webs:
            threading.Thread(target=w.serve_forever, args=(.02,), daemon=True).start()

    def tearDown(self):
        for w in self.webs:
            w.shutdown(); w.server_close()
        self.tmp.cleanup()

    def ask(self, port, method, path, body=None, headers=None):
        c = http.client.HTTPConnection("127.0.0.1", port, timeout=5)
        c.request(method, path, json.dumps(body) if body is not None else None, headers or {})
        r = c.getresponse(); text = r.read().decode(errors="replace"); c.close()
        return r.status, text, r

    def phone(self):
        r = self.ask(self.home, "GET", "/phone?key=" + server.key())[2]
        self.assertEqual((r.status, r.getheader("Location")), (303, "/phone"))
        return {"Cookie": r.getheader("Set-Cookie").split(";")[0], **JSON}

    def facts(self):
        return json.loads((server.APP / "data.json").read_text())


class HomeSide(Base):
    def test_needs_the_key(self):
        for path in ("/tv", "/phone", "/api/data", "/api/live", "/tvflow.js", "/app/screens.js"):
            self.assertEqual(self.ask(self.home, "GET", path)[0], 401, path)
        self.assertEqual(self.ask(self.home, "GET", "/tv?key=wrong")[0], 403)
        for path in ("/api/live", "/api/do"):
            self.assertEqual(self.ask(self.home, "POST", path, {"screen": "Jobs"}, JSON)[0], 403)
        self.assertEqual((server.STATE / "home_key").stat().st_mode & 0o777, 0o600)

    def test_refuses_other_sites(self):
        me = self.phone()
        self.assertEqual(self.ask(self.home, "GET", "/tv", headers={**me, "Host": "evil.example"})[0], 403)
        self.assertEqual(self.ask(self.home, "POST", "/api/live", {"scroll": 1}, {**me, "Origin": "http://evil.example"})[0], 403)
        self.assertEqual(self.ask(self.local, "GET", "/tv", headers={"Host": "evil.example"})[0], 403)
        self.assertEqual(self.ask(self.local, "POST", "/api/live", {"scroll": 1}, {"Content-Type": "text/plain"})[0], 403)

    def test_steers_but_cannot_write_notes(self):
        me = self.phone()
        self.assertEqual(self.ask(self.home, "POST", "/api/live", {"screen": "Jobs", "note": "hi"}, me)[0], 200)
        live = json.loads(self.ask(self.home, "GET", "/api/live", headers=me)[1])
        self.assertEqual((live["screen"], live["note"]), ("Jobs", ""))
        self.ask(self.local, "POST", "/api/live", {"note": "hi"}, JSON)
        self.assertEqual(server.LIVE["note"], "hi")

    def test_never_serves_private_files(self):
        me = self.phone()
        (server.APP / ".secret.js").write_text("x")
        for path in ("/app/data.json", "/app/actions.py", "/app/../state/home_key", "/app/%2e%2e/state/home_key", "/server.py", "/state/home_key", "/", "/app/", "/app/none.js"):
            self.assertEqual(self.ask(self.home, "GET", path, headers=me)[0], 404, path)
        self.assertEqual(self.ask(self.home, "GET", "/app/screens.js", headers=me)[0], 200)

    def test_only_the_tv_page_can_be_framed(self):
        me = self.phone()
        self.assertIn("frame-ancestors 'self'", self.ask(self.home, "GET", "/tv", headers=me)[2].getheader("Content-Security-Policy"))
        self.assertIn("frame-ancestors 'none'", self.ask(self.home, "GET", "/phone", headers=me)[2].getheader("Content-Security-Policy"))


class Live(Base):
    def test_screens_views_and_scrolling(self):
        server.change(screen="Jobs", view={"who": "Ada"}); server.change(scroll=2)
        self.assertEqual((server.LIVE["view"], server.LIVE["scroll"]), ({"who": "Ada"}, 2))
        server.change(scroll=-3); self.assertEqual(server.LIVE["scroll"], 0)
        server.change(screen="Jobs"); self.assertEqual(server.LIVE["view"], {})
        for bad in ({"screen": "Nope"}, {"view": []}, {"view": {"a": {"b": 1}}}, {"view": {"a": "x" * 2000}}):
            self.assertRaises(ValueError, server.change, **bad)

    def test_waiting_page_wakes_at_once(self):
        got = []
        t = threading.Thread(target=lambda: got.append(server.wait_for_change(str(server.LIVE["version"]), 5)))
        t.start(); server.change(scroll=1); t.join(2)
        self.assertEqual(got[0]["scroll"], server.LIVE["scroll"])

    def test_saved_files_are_noticed(self):
        server.look(); build, facts = server.LIVE["build"], server.LIVE["data"]
        (server.APP / "data.json").write_text('{"jobs": [], "people": []}'); server.look()
        self.assertEqual(server.LIVE["build"], build); self.assertNotEqual(server.LIVE["data"], facts)
        (server.APP / "style.css").write_text("a{}"); server.look()
        self.assertNotEqual(server.LIVE["build"], build)

    def test_public_py_fails_closed(self):
        (server.APP / "public.py").write_text("def public(d): return {'n': len(d['jobs'])}")
        self.assertEqual(json.loads(self.ask(self.local, "GET", "/api/data")[1]), {"n": 4})
        (server.APP / "public.py").write_text("def public(d): return d['PRIVATE']")
        err, server.traceback.print_exc = server.traceback.print_exc, lambda **k: None
        try:
            status, text, _ = self.ask(self.local, "GET", "/api/data")
        finally:
            server.traceback.print_exc = err
        self.assertEqual(status, 500); self.assertNotIn("PRIVATE", text); self.assertNotIn("Ada", text)


class Actions(Base):
    def test_tick_and_undo(self):
        me = self.phone()
        self.assertEqual(self.ask(self.home, "POST", "/api/do", {"name": "tick", "args": {"job": 1}}, me)[0], 200)
        self.assertTrue(self.facts()["jobs"][1]["done"])
        self.assertTrue(server.undo()); self.assertFalse(self.facts()["jobs"][1]["done"]); self.assertFalse(server.undo())

    def test_bad_actions_change_nothing(self):
        me, before = self.phone(), self.facts()
        for body in ({"name": "tick", "args": {"job": 99}}, {"name": "tick", "args": {"job": -1}}, {"name": "tick", "args": {"other": 1}}, {"name": "tick", "args": [1]}, {"name": "__init__"}, {}):
            self.assertEqual(self.ask(self.home, "POST", "/api/do", body, me)[0], 400, body)
        self.assertEqual(self.facts(), before)

    def test_many_at_once_lose_nothing(self):
        shutil.copy(server.ROOT / "templates/scoreboard/data.json", server.APP); shutil.copy(server.ROOT / "templates/scoreboard/actions.py", server.APP)
        each = [threading.Thread(target=server.act, args=("score", {"team": 0, "by": 1})) for _ in range(20)]
        [t.start() for t in each]; [t.join() for t in each]
        self.assertEqual(self.facts()["teams"][0]["score"], 20)

    def test_apps_without_actions_have_none(self):
        (server.APP / "actions.py").unlink()
        self.assertRaises(ValueError, server.act, "tick", {"job": 1})


class Templates(unittest.TestCase):
    def test_every_template_is_complete(self):
        for t in (server.ROOT / "templates").iterdir():
            if t.name == "home":  # An Android app. The Home tests cover it.
                continue
            code = (t / "screens.js").read_text()
            json.loads((t / "data.json").read_text())
            self.assertTrue((t / "style.css").exists(), t.name)
            server.APP = t
            self.assertTrue(server.screens(), t.name)
            self.assertIn("join: true", code, t.name)
            used = set(re.findall(r"c\.act\('(\w+)'", code))
            self.assertEqual(used, set(server.runpy.run_path(str(t / "actions.py"))["ACTIONS"]) if used else set(), t.name)


class FakeTV:
    """Answers like an Android TV, and remembers what was turned off."""
    HOME, SETUP = "com.google.android.apps.tv.launcherx", tvhome.SETUP

    def __init__(self, wifi="android.uid.system:1000"):
        self.on = {"android", "tv.samba.ssm", "com.sony.dtv.promos", "com.netflix.ninja", "com.android.systemui", "com.example.hdmi", "com.example.keys", "com.android.tv.settings", self.HOME, self.SETUP}
        self.off, self.stuck, self.wifi, self.said, self.front, self.settings = {"com.google.android.feedback"}, set(), wifi, [], "", {}

    def homes(self):
        return [p for p in (self.HOME, self.SETUP, tvhome.APP) if p in self.on]

    def shell(self, line):
        self.said.append(line)
        word = line.split()
        if line.startswith("pm list packages"):
            return "".join(f"package:{p}\n" for p in sorted(self.off if "-d" in word else self.on if "-e" in word else self.on | self.off))
        if line.startswith(("pm disable-user", "pm enable")):
            there, to = (self.on, self.off) if "disable-user" in line else (self.off, self.on)
            if word[-1] in there and word[-1] not in self.stuck:
                there.remove(word[-1]); to.add(word[-1])
        elif line.startswith("pm uninstall"):
            self.on.discard(word[-1])
        elif line == tvhome.RESOLVE:
            return f"priority=0\n{self.homes()[0]}/.Home\n" if self.homes() else ""
        elif line == tvclean.HOME:
            return "".join(f"    {p}/.Home\n" for p in self.homes())
        elif line == tvclean.SETTINGS:
            return "    com.android.tv.settings/.Main\n"
        elif line == "settings get secure default_input_method":
            return "com.example.keys/.Keyboard\n"
        elif line.startswith("settings put global tvflow_home"):
            self.settings = json.loads(tvhome.shlex.split(line)[-1])
        elif line == "settings get global tvflow_home":
            return json.dumps(self.settings) if self.settings else "null"
        elif line.startswith("dumpsys package ") and word[-1] in self.on:
            return f"Package [{word[-1]}]" + (" android.permission.TV_INPUT_HARDWARE" if "hdmi" in line else "")
        elif line.startswith("am start"):
            self.front = tvhome.APP
        elif line.startswith("dumpsys activity"):
            return self.front
        elif line.startswith("dumpsys wifi"):
            return f"cname={self.wifi}\n"
        elif line.startswith("cmd package query-activities"):
            return "    com.netflix.ninja/.Main\n"
        elif "serialno" in line:
            return "FAKE1\n"
        return ""


class Cleaning(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        server.STATE = Path(self.tmp.name)
        self.fake = FakeTV()

    def tv(self):
        return tvclean.TV(self.fake.shell)

    def test_scan_changes_nothing(self):
        found = tvclean.scan(self.tv())
        self.assertIn("tv.samba.ssm", found["groups"]["watching"]["on"])
        self.assertIn("com.google.android.feedback", found["groups"]["tracking"]["off"])
        self.assertFalse([s for s in self.fake.said if re.match(r"pm (disable|enable|uninstall|clear)|settings put", s)])

    def test_off_and_undo_touch_only_ours(self):
        before = set(self.fake.on)
        done, _ = tvclean.turn_off(self.tv(), ["watching", "tracking", "ads"])
        self.assertEqual(set(done), {"tv.samba.ssm", "com.sony.dtv.promos"})
        self.assertEqual(set(tvclean.undo(self.tv())[0]), set(done))
        self.assertEqual(self.fake.on, before)
        self.assertIn("com.google.android.feedback", self.fake.off)  # Off before we came.
        self.assertEqual(self.tv().ours(), {})

    def test_refuses_what_the_tv_needs(self):
        needed = ["com.android.systemui", "com.example.hdmi", "com.example.keys", "com.android.tv.settings", FakeTV.HOME, FakeTV.SETUP]
        done, kept = tvclean.turn_off(self.tv(), [*needed, "com.x; reboot"])
        self.assertEqual((done, len(kept)), ([], 7))
        self.assertFalse([s for s in self.fake.said if "disable-user" in s or "reboot" in s])
        with self.assertRaises(tvclean.Trouble):
            tvclean.turn_off(self.tv(), ["ask"])

    def test_reports_a_refusal(self):
        self.fake.stuck = {"tv.samba.ssm"}
        self.assertEqual(tvclean.turn_off(self.tv(), ["watching"]), ([], {"tv.samba.ssm": "the TV refused"}))
        self.assertEqual(self.tv().ours(), {})

    def test_the_list_never_names_what_must_stay(self):
        for name, (_, apps) in tvclean.known().items():
            self.assertTrue(apps, name)
            for p in apps:
                self.assertRegex(p, f"^{tvclean.NAME}$")
                self.assertIsNone(tvclean.CORE.fullmatch(p), p)


class HomeScreen(Cleaning):
    def test_takes_over_and_gives_back(self):
        before = set(self.fake.on)
        self.fake.on.add(tvhome.APP)
        self.assertEqual(tvhome.switch(self.tv(), 0), [FakeTV.HOME, FakeTV.SETUP])
        self.assertEqual(tvhome.home(self.tv()), tvhome.APP)
        tvhome.back(self.tv())
        self.assertEqual(self.fake.on, before)

    def test_puts_everything_back_when_wifi_would_be_lost(self):
        self.fake = FakeTV(wifi=FakeTV.SETUP)
        self.fake.on.add(tvhome.APP)
        before = set(self.fake.on)
        with self.assertRaises(tvclean.Trouble):
            tvhome.switch(self.tv(), 0)
        self.assertEqual(self.fake.on, before)

    def test_choices(self):
        tvhome.link(self.tv(), "Garden", "http://192.0.2.10:8790/tv")
        tvhome.apps(self.tv(), ["Garden"])
        self.assertEqual(tvhome.value(self.fake.settings, "hide"), ["com.netflix.ninja"])
        for bad in ({"season": "monsoon"}, {"nonsense": "1"}, {"landscape": "x"}, {"event": "traffic"}, {"skip": "soon"}):
            with self.assertRaises(tvclean.Trouble):
                tvhome.choose(self.tv(), **bad)

    def test_the_app_and_the_command_offer_the_same_choices(self):
        code = (server.ROOT / "templates" / "home" / "src" / "tv" / "flow" / "home" / "Main.java").read_text()
        for key, values in tvhome.CHOICES.items():
            if key != "south":
                self.assertEqual(re.findall(r'"([^"]*)"', re.search(rf'\{{"{key}", "[^"]+", (.*?)\}}', code)[1])[::2], values.split(), key)
        show = (server.ROOT / "templates" / "home" / "src" / "tv" / "flow" / "home" / "Show.java").read_text()
        events = re.findall(r'"(\w+)"', re.search(r"ALL = \{(.*?)\}", show)[1])
        self.assertEqual(["auto", *events], tvhome.CHOICES["event"].split())
        for event in events:
            self.assertIn(f'case "{event}": ', show)
        self.assertNotIn("uses-permission", (server.ROOT / "templates" / "home" / "AndroidManifest.xml").read_text())


class Window(unittest.TestCase):
    def test_only_home_pages_use_our_window(self):
        import tvhome
        links = [{"name": "A", "url": "http://192.168.1.4:8790/tv"}, {"name": "B", "url": "https://example.com/tv"}, {"name": "C", "url": "http://10.0.0.2/x", "app": "com.other"}, {"name": "D", "url": "http://192.168.1.4.example.com/"}]
        on = tvhome.through(None, links, True)
        self.assertEqual([l.get("app") for l in on], [tvhome.SHELL, None, tvhome.SHELL, None])
        self.assertEqual([l.get("app") for l in tvhome.through(None, on, False)], [None] * 4)

    def test_a_message_stays_only_words(self):
        import shlex
        from importlib.machinery import SourceFileLoader
        sys.dont_write_bytecode = True
        line = SourceFileLoader("tool", str(server.ROOT / "tvflow")).load_module().say("New: Bob's TV; reboot $(id)\n" + "x" * 300)
        words = shlex.split(line)
        self.assertEqual(words[:2] + words[-2:-1], ["am", "broadcast", "words"])
        self.assertTrue(words[-1].startswith("New: Bob's TV; reboot $(id) xx") and len(words[-1]) == 120)


if __name__ == "__main__":
    unittest.main()
