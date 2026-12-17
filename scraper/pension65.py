"""Monitor de la ficha del MIDIS. Python 3.11+, sin dependencias."""
import argparse
import difflib
import hashlib
import json
from datetime import datetime, timezone
from html.parser import HTMLParser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from tempfile import NamedTemporaryFile
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parent
BASE = ROOT.parent / "app/src/main/assets/pension65.json"
STATE = ROOT / "state"
PENDING = STATE / "pending.json"
PUBLIC = STATE / "pension65.json"


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def published():
    return read(PUBLIC if PUBLIC.exists() else BASE)


def save(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile("w", encoding="utf-8", dir=path.parent, delete=False) as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
    Path(f.name).replace(path)


class Blocks(HTMLParser):
    def __init__(self):
        super().__init__()
        self.lines = []
        self.parts = []
        self.hidden = 0

    def flush(self):
        line = " ".join("".join(self.parts).split()).lstrip("• ").strip()
        if line:
            self.lines.append(line)
        self.parts.clear()

    def handle_starttag(self, tag, attrs):
        if tag in ("script", "style", "noscript", "template"):
            self.hidden += 1
        elif tag in ("p", "li", "br", "div", "h1", "h2", "h3", "h4", "section"):
            self.flush()

    def handle_endtag(self, tag):
        if tag in ("script", "style", "noscript", "template"):
            self.hidden = max(0, self.hidden - 1)
        else:
            self.handle_starttag(tag, [])

    def handle_data(self, data):
        if not self.hidden:
            self.parts.append(data)


def extract(html):
    parser = Blocks()
    parser.feed(html)
    parser.close()
    parser.flush()
    keys = [s.casefold().rstrip(":") for s in parser.lines]
    try:
        start = keys.index("requisitos para la afiliación") + 1
        end = keys.index("canales de atención", start)
    except ValueError as exc:
        raise ValueError("No se reconoció la sección del MIDIS. Revisar el HTML.") from exc
    items = [s.strip() for line in parser.lines[start:end] for s in line.split("•") if s.strip()]
    validate(items)
    return items


def validate(items):
    if not isinstance(items, list) or not 2 <= len(items) <= 20 or not all(
        isinstance(s, str) and 1 <= len(s.strip()) <= 800 for s in items
    ):
        raise ValueError("Contenido inesperado. Revisar la ficha manualmente.")


def digest(data):
    return hashlib.sha256(json.dumps(data, sort_keys=True).encode()).hexdigest()[:16]


def fetch():
    source = read(BASE)["source"]
    if source != "https://www.gob.pe/114811-programa-nacional-de-asistencia-solidaria-pension-65":
        raise ValueError("Fuente distinta de la ficha oficial de Pensión 65")
    req = Request(source, headers={"User-Agent": "KuskaGo/1.0 (revision de requisitos)"})
    with urlopen(req, timeout=20) as res:
        if res.url.split("?", 1)[0].rstrip("/") not in (source, "https://www.gob.pe/114811") or res.headers.get_content_type() != "text/html":
            raise ValueError("Origen o formato inesperado")
        data = res.read(4_000_001)
        if len(data) > 4_000_000:
            raise ValueError("Página demasiado grande")
    return extract(data.decode("utf-8"))


def check():
    compare(fetch())


def compare(items):
    validate(items)
    current = published()
    if current.get("original", current["requirements"]) == items:
        PENDING.unlink(missing_ok=True)
        print("Sin cambios")
        return
    candidate = dict(id="pension65", version=current["version"] + 1, source=current["source"],
                     captured=datetime.now(timezone.utc).isoformat(), original=items, requirements=items)
    if PENDING.exists():
        previous = read(PENDING)
        if previous["version"] == candidate["version"] and previous["original"] == items:
            print("Ya hay una propuesta para esta captura. Se conservan tus correcciones.")
            return
    save(PENDING, candidate)
    print("\n".join(difflib.unified_diff(current.get("original", current["requirements"]), items,
                                        "Anterior", "MIDIS", lineterm="")))
    print("Pendiente de revisión:", PENDING, digest(candidate))


def approve(token):
    candidate = read(PENDING)
    if token != digest(candidate) or candidate["version"] != published()["version"] + 1:
        raise ValueError("Revisa de nuevo la propuesta y su identificador")
    if candidate["id"] != "pension65" or candidate["source"] != read(BASE)["source"]:
        raise ValueError("Identidad de la propuesta incorrecta")
    validate(candidate["original"])
    validate(candidate["requirements"])
    save(PUBLIC, candidate)
    PENDING.unlink(missing_ok=True)
    print("Publicada versión", candidate["version"])


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/pension65.json":
            self.send_error(404)
            return
        doc = published()
        doc.pop("original", None)
        body = json.dumps(doc, ensure_ascii=False).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    cli = argparse.ArgumentParser()
    cli.add_argument("action", choices=["check", "review", "approve", "serve"])
    cli.add_argument("token", nargs="?")
    args = cli.parse_args()
    try:
        if args.action == "check":
            check()
        elif args.action == "review":
            doc = read(PENDING)
            print(json.dumps(doc, ensure_ascii=False, indent=2), digest(doc))
        elif args.action == "approve":
            approve(args.token)
        else:
            with ThreadingHTTPServer(("127.0.0.1", 8765), Handler) as server:
                print("http://127.0.0.1:8765/pension65.json", flush=True)
                server.serve_forever()
    except (OSError, ValueError, KeyError) as exc:
        cli.exit(1, f"Error de {args.action}: {exc}\n")
