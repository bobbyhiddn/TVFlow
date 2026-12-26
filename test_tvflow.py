import http.client
import json
import re
import shutil
import tempfile
import threading
import unittest
from pathlib import Path

import server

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
            code = (t / "screens.js").read_text()
            json.loads((t / "data.json").read_text())
            self.assertTrue((t / "style.css").exists(), t.name)
            server.APP = t
            self.assertTrue(server.screens(), t.name)
            self.assertIn("join: true", code, t.name)
            used = set(re.findall(r"c\.act\('(\w+)'", code))
            self.assertEqual(used, set(server.runpy.run_path(str(t / "actions.py"))["ACTIONS"]) if used else set(), t.name)


if __name__ == "__main__":
    unittest.main()
