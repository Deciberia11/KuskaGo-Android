import json
from email.message import Message
from io import BytesIO
import tempfile
import threading
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError
from urllib.request import urlopen

import pension65 as p


class MonitorTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        folder = Path(tmp.name)
        config = patch.multiple(p, PUBLIC=folder / "pension65.json", PENDING=folder / "pending.json")
        config.start()
        self.addCleanup(config.stop)
        self.items = ["Requisito A", "Requisito B"]

    def test_extract(self):
        html = """<script>ignorar</script><h2>Requisitos para la afiliación</h2>
        <p>• Requisito <strong>A</strong><br>• Requisito B</p><h2>Canales de atención</h2>"""
        self.assertEqual(p.extract(html), self.items)

    def test_fail_closed(self):
        for html in ["", "<h2>Requisitos para la afiliación</h2><p>Sin datos</p>",
                     "<h2>Requisitos para la afiliación</h2><h2>Canales de atención</h2>"]:
            with self.assertRaises(ValueError):
                p.extract(html)
        with patch.object(p, "urlopen", side_effect=TimeoutError), self.assertRaises(TimeoutError):
            p.check()
        self.assertFalse(p.PUBLIC.exists())

    def test_reverted(self):
        p.compare(self.items)
        p.compare(p.published()["requirements"])
        self.assertFalse(p.PENDING.exists())

    def test_check_with_simulated_page_and_reviewed_summary(self):
        def page():
            response = BytesIO("""<h2>Requisitos para la afiliación</h2>
            <ul><li>Requisito A</li><li>Requisito B</li></ul>
            <h2>Canales de atención</h2>""".encode())
            response.headers = Message()
            response.headers["Content-Type"] = "text/html; charset=utf-8"
            response.url = p.read(p.BASE)["source"]
            return response

        with patch.object(p, "urlopen", side_effect=[page(), page()]):
            p.check()
            candidate = p.read(p.PENDING)
            token = p.digest(candidate)
            candidate["requirements"][0] = "Resumen de A"
            p.save(p.PENDING, candidate)
            with self.assertRaises(ValueError):
                p.approve(token)
            p.approve(p.digest(candidate))
            p.check()
            self.assertFalse(p.PENDING.exists())
            self.assertEqual(p.published()["requirements"][0], "Resumen de A")

    def test_review_and_http(self):
        with p.ThreadingHTTPServer(("127.0.0.1", 0), p.Handler) as server:
            threading.Thread(target=server.serve_forever, daemon=True).start()
            root = f"http://127.0.0.1:{server.server_port}/"
            def get():
                with urlopen(root + "pension65.json", timeout=3) as r:
                    return json.load(r)
            try:
                base = get()
                p.compare(self.items)
                with self.assertRaises(ValueError):
                    p.approve("incorrecto")
                self.assertEqual(base, get())
                with self.assertRaises(HTTPError) as error:
                    urlopen(root + "pending.json", timeout=3)
                self.assertEqual(error.exception.code, 404)
                error.exception.close()
                p.approve(p.digest(p.read(p.PENDING)))
                self.assertEqual(get()["requirements"], self.items)
                self.assertEqual(get()["version"], base["version"] + 1)
                p.compare(self.items)
                self.assertFalse(p.PENDING.exists())
            finally:
                server.shutdown()
