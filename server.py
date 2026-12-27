"""TVFlow's server: one page for the TV, one for the phone, kept in step.

It listens twice. The local side (127.0.0.1) is for you and your tools and can do
everything. The home side (your network address) is for the TV and phones: a device
needs the household key once, from the QR code. It can then look, steer, and run the
actions that your app lists in actions.py. Nothing else.
"""
import contextlib
import fcntl
import hmac
import json
import mimetypes
import os
import re
import runpy
import secrets
import socket
import sys
import threading
import time
import traceback
import zlib
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

ROOT = Path(__file__).resolve().parent
WEB = ROOT / "web"
STATE = Path(os.environ.get("TVFLOW_STATE", ROOT / "state")).resolve()
PORT = int(os.environ.get("TVFLOW_PORT", "8780"))
HOME_PORT = int(os.environ.get("TVFLOW_HOME_PORT", "8790"))
PAGES = {"/tv": "tv.html", "/phone": "phone.html"}
CODE = {"tvflow.js", "tv.js", "phone.js", "qr.js", "base.css"}
SHARED = {".js", ".css", ".png", ".jpg", ".jpeg", ".webp", ".svg", ".gif", ".woff2", ".mp3"}  # App files a browser may load. Never .json or .py.



def config():
    try:
        return json.loads((STATE / "config.json").read_text())
    except FileNotFoundError:
        return {}


APP = Path(os.environ.get("TVFLOW_APP") or ROOT / "apps" / config().get("app", "demo")).resolve()
CHANGED = threading.Condition()
LIVE = {"screen": None, "note": "", "scroll": 0, "view": {}, "version": int(time.time() * 1000), "data": 0, "build": 0}  # The version never repeats after a restart.
PHONE_SEEN = [0.0]


def address():
    """This computer's address on the home network. Nothing is actually sent."""
    if os.environ.get("TVFLOW_IP"):
        return os.environ["TVFLOW_IP"]
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.connect(("192.0.2.1", 9))
        return s.getsockname()[0]


def key():
    path = STATE / "home_key"
    if not path.exists():
        STATE.mkdir(mode=0o700, parents=True, exist_ok=True)
        try:
            with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "w") as f:
                f.write(secrets.token_urlsafe(16))
        except FileExistsError:
            pass
    return path.read_text().strip()


def link(page):
    return f"http://{address()}:{HOME_PORT}/{page}?key={key()}"


def data():
    """What the screens get. app/public.py can trim it; if that fails, nothing is sent."""
    raw = json.loads((APP / "data.json").read_text())
    trim = APP / "public.py"
    return runpy.run_path(str(trim))["public"](raw) if trim.exists() else raw


def write(path, text):
    """Swap the file in one step, so nobody reads half of it."""
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    new = path.with_name(path.name + ".new")
    new.write_text(text)
    os.replace(new, path)


@contextlib.contextmanager
def editing():
    """Change data.json safely, even if a phone and the command line do it at once. Keeps the last 20 versions."""
    STATE.mkdir(mode=0o700, parents=True, exist_ok=True)
    with open(STATE / "lock", "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        before = (APP / "data.json").read_text()
        facts = json.loads(before)
        yield facts
        after = json.dumps(facts, indent=2, ensure_ascii=False) + "\n"
        if json.loads(before) != facts:
            old = STATE / "undo" / APP.name
            write(old / f"{time.time_ns()}.json", before)
            for extra in sorted(old.glob("*.json"))[:-20]:
                extra.unlink()
            write(APP / "data.json", after)


def undo():
    """Put back the data from before the last change."""
    with open(STATE / "lock", "w") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        saved = sorted((STATE / "undo" / APP.name).glob("*.json"))
        if not saved:
            return False
        write(APP / "data.json", saved[-1].read_text())
        saved[-1].unlink()
        return True


def act(name, args):
    """Run one of the app's own actions, such as ticking an item. Apps without actions.py have none."""
    path = APP / "actions.py"
    actions = runpy.run_path(str(path))["ACTIONS"] if path.exists() else {}
    if name not in actions or not isinstance(args, dict):
        raise ValueError("There is no action with that name.")
    with editing() as facts:
        actions[name](facts, **args)
    look()


def screens():
    """Screen names in order, read from the app's own code."""
    text = (APP / "screens.js").read_text()
    return [a or b for a, b in re.findall(r"""^\s*screen\(\s*(?:'([^']+)'|"([^"]+)")""", text, re.M)]


def clean_view(view):
    """A view is a small flat object that says what is open on a screen."""
    if not isinstance(view, dict) or len(json.dumps(view)) > 1000:
        raise ValueError("A view must be a small object.")
    for v in view.values():
        if not (v is None or isinstance(v, (str, int, float, bool)) or isinstance(v, list) and all(isinstance(x, (str, int, float)) for x in v)):
            raise ValueError("A view holds text, numbers, true or false, and lists of them.")
    return view


def change(screen=None, note=None, scroll=None, scroll_to=None, view=None):
    """Change what is showing and wake every page that is waiting."""
    if screen is not None and screen not in screens():
        raise ValueError("There is no screen with that name.")
    view = clean_view(view) if view is not None else None
    with CHANGED:
        if screen is not None:
            LIVE.update(screen=screen, scroll=0, view={})
        if note is not None:
            LIVE["note"] = str(note)[:400]
        if view is not None:
            LIVE.update(view=view)
        if scroll is not None:
            LIVE["scroll"] = max(0, LIVE["scroll"] + max(-3, min(3, int(scroll))))
        if scroll_to is not None:
            LIVE["scroll"] = max(0, min(500, int(scroll_to)))
        LIVE["version"] += 1
        CHANGED.notify_all()
        return dict(LIVE)


def wait_for_change(after, seconds=20):
    with CHANGED:
        CHANGED.wait_for(lambda: str(LIVE["version"]) != after, timeout=seconds)
        return dict(LIVE)


def stamp(paths):
    """A number that changes when any of these files does."""
    seen = []
    for p in sorted(paths):
        try:
            seen.append((str(p), p.stat().st_mtime_ns))
        except OSError:
            pass  # An editor may be replacing it right now.
    return zlib.crc32(repr(seen).encode())


def look():
    """Notice saved files. Code reloads the pages; data only redraws them."""
    build = stamp([p for p in WEB.iterdir()] + [p for p in APP.rglob("*") if p.suffix in SHARED])
    facts = stamp([APP / "data.json", APP / "public.py"])
    with CHANGED:
        if (LIVE["build"], LIVE["data"]) != (build, facts):
            LIVE.update(build=build, data=facts, version=LIVE["version"] + 1)
            CHANGED.notify_all()


def watch():
    while True:
        try:
            look()
        except OSError:
            pass
        time.sleep(.5)


class Handler(BaseHTTPRequestHandler):
    timeout = 60
    local = False

    def log_message(self, *args):
        pass

    def reply(self, status, body, kind="application/json"):
        out = body if isinstance(body, bytes) else json.dumps(body).encode()
        inside = "'self'" if urlsplit(self.path).path == "/tv" else "'none'"  # The phone page shows a small copy of the TV page.
        self.send_response(status)
        self.send_header("Content-Type", kind + ("; charset=utf-8" if kind.startswith("text/") or kind.endswith("json") else ""))
        self.send_header("Content-Length", str(len(out)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Content-Security-Policy", f"default-src 'self'; img-src 'self' data: https://i.ytimg.com; frame-src https://www.youtube-nocookie.com; frame-ancestors {inside}")
        self.end_headers()
        self.wfile.write(out)

    def allowed(self):
        """Refuse other websites that try to reach this server through your browser."""
        host, port = self.server.server_address[:2]
        names = {f"{host}:{port}"} | ({f"localhost:{port}"} if self.local else set())
        origin = self.headers.get("Origin")
        return self.headers.get("Host") in names and (origin is None or origin in {"http://" + n for n in names})

    def known(self):
        if self.local:
            return True
        try:
            cookie = SimpleCookie(self.headers.get("Cookie", "")).get("tvflow")
        except Exception:
            return False
        return bool(cookie) and hmac.compare_digest(cookie.value.encode(), key().encode())

    def do_GET(self):
        if not self.allowed():
            return self.reply(403, {"error": "Not allowed."})
        url = urlsplit(self.path)
        query = {k: v[0] for k, v in parse_qs(url.query).items()}
        if url.path in PAGES and "key" in query and not self.local:
            if not hmac.compare_digest(query["key"].encode(), key().encode()):
                return self.reply(403, {"error": "That code is out of date. Scan the one on the TV."})
            self.send_response(303)  # Drop the key from the address bar and history.
            self.send_header("Set-Cookie", f"tvflow={key()}; Path=/; HttpOnly; SameSite=Lax; Max-Age=31536000")
            self.send_header("Referrer-Policy", "no-referrer")
            self.send_header("Location", url.path)
            self.send_header("Content-Length", "0")
            return self.end_headers()
        if not self.known():
            return self.reply(401, b"<!doctype html><meta name=viewport content='width=device-width'><title>TVFlow</title><h1>Scan the code on the TV to use this device.</h1>", "text/html")
        if url.path == "/" and self.local:
            return self.reply(200, (WEB / "tv.html").read_bytes(), "text/html")
        if url.path in PAGES:
            return self.reply(200, (WEB / PAGES[url.path]).read_bytes(), "text/html")
        if url.path[1:] in CODE:
            return self.file(WEB / url.path[1:])
        if url.path.startswith("/app/"):
            path = (APP / url.path[5:]).resolve()
            if path.is_relative_to(APP) and path.suffix in SHARED and path.is_file():
                return self.file(path)
        if url.path == "/api/data":
            try:
                return self.reply(200, data())
            except Exception:  # Details go to the log, never to the page.
                traceback.print_exc(file=sys.stderr)
                return self.reply(500, {"error": "The data could not be read. See the server's log."})
        if url.path == "/api/live":
            if query.get("from") == "phone":
                fresh, PHONE_SEEN[0] = time.time() - PHONE_SEEN[0] > 40, time.time()
                if fresh:
                    change()  # Lets the TV put the QR code away.
            live = wait_for_change(query["after"]) if "after" in query else dict(LIVE)
            live["phone"] = time.time() - PHONE_SEEN[0] < 40
            if query.get("from") == "tv":
                try:
                    live["join"] = link("phone")
                except OSError:
                    live["join"] = None
            return self.reply(200, live)
        self.reply(404, {"error": "Not found."})

    def file(self, path):
        self.reply(200, path.read_bytes(), mimetypes.guess_type(path.name)[0] or "application/octet-stream")

    def do_POST(self):
        if not self.allowed() or not self.known() or self.headers.get("Content-Type", "").split(";")[0] != "application/json":
            return self.reply(403, {"error": "Not allowed."})
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if self.path not in ("/api/live", "/api/do") or not 0 < size <= 4000:
                return self.reply(404, {"error": "Not found."})
            body = json.loads(self.rfile.read(size))
            if not isinstance(body, dict):
                raise ValueError("Send an object.")
            if self.path == "/api/do":
                act(body.get("name"), body.get("args") or {})
                return self.reply(200, {"ok": True})
            steer = {k: body[k] for k in ("screen", "scroll", "scroll_to", "view") + (("note",) if self.local else ()) if k in body}
            self.reply(200, change(**steer))
        except (ValueError, TypeError) as e:
            self.reply(400, {"error": str(e)})
        except Exception:
            traceback.print_exc(file=sys.stderr)
            self.reply(500, {"error": "That did not work. See the server's log."})


class Local(Handler):
    local = True


class Server(ThreadingHTTPServer):
    daemon_threads = True

    def handle_error(self, request, client_address):
        if not isinstance(sys.exc_info()[1], (ConnectionError, TimeoutError)):  # A page closing early is normal.
            super().handle_error(request, client_address)


def main():
    os.umask(0o077)
    if not (APP / "screens.js").exists():
        sys.exit(f"There is no app in {APP}. Make one with: ./tvflow new NAME")
    key()
    look()
    LIVE["screen"] = LIVE["screen"] or next(iter(screens()), None)
    threading.Thread(target=watch, daemon=True).start()
    local = Server(("127.0.0.1", PORT), Local)
    try:
        home = Server((address(), HOME_PORT), Handler)
        threading.Thread(target=home.serve_forever, daemon=True).start()
        print(f"TV and phone pages: http://{home.server_address[0]}:{HOME_PORT}", flush=True)
    except OSError as e:
        print("The TV and phone pages are off, because the network is not ready:", e, flush=True)
    print(f"On this computer: http://127.0.0.1:{PORT}/tv", flush=True)
    try:
        local.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
