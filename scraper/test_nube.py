import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import nube
import revision_github as github
import pension65 as p


class NubeTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.current = p.read(nube.CATALOG)
        root = Path(folder.name)
        env = patch.dict(os.environ, {"CF_PAGES": "1", "CF_PAGES_BRANCH": "main"})
        config = patch.multiple(nube, CATALOG=root / "catalogo.json",
                                PROPOSAL=root / "pending.json", OUTPUT=root / "sitio")
        for setting in (env, config):
            setting.start()
            self.addCleanup(setting.stop)
        p.save(nube.CATALOG, self.current)
        self.items = self.current["original"] + ["Nuevo requisito simulado"]
        self.output = nube.OUTPUT / "pension65.json"

    def test_review_before_publication(self):
        nube.build()
        previous = self.output.read_bytes()
        with patch.object(p, "fetch", return_value=self.items):
            self.assertTrue(nube.propose())
        nube.build()
        self.assertEqual(previous, self.output.read_bytes())
        candidate = p.read(nube.PROPOSAL)
        candidate["requirements"][-1] = "Texto revisado"
        p.save(nube.CATALOG, candidate)
        nube.build()
        data = p.read(self.output)
        self.assertEqual(set(data), {"id", "version", "source", "requirements"})
        self.assertEqual(data["version"], self.current["version"] + 1)
        self.assertEqual(data["requirements"][-1], "Texto revisado")
        with patch.object(p, "fetch", return_value=self.items):
            self.assertFalse(nube.propose())
        self.assertFalse(nube.PROPOSAL.exists())

    def test_timeout_and_unexpected_response(self):
        nube.build()
        previous = self.output.read_bytes()
        for failure in [TimeoutError(), ValueError("HTML desconocido")]:
            with patch.object(p, "fetch", side_effect=failure), self.assertRaises(type(failure)):
                nube.propose()
        self.assertEqual(previous, self.output.read_bytes())
        self.assertFalse(nube.PROPOSAL.exists())

    def test_invalid_catalog(self):
        for update in [dict(id="otro"), dict(version=0), dict(source="https://example.org"),
                       dict(requirements=[]), dict(original=["incompleto"])]:
            with self.assertRaises(ValueError):
                nube.public_data(dict(self.current, **update))

    def test_no_preview_or_extra_files(self):
        with patch.dict(os.environ, {"CF_PAGES_BRANCH": "propuesta"}), self.assertRaises(ValueError):
            nube.build()
        nube.OUTPUT.mkdir()
        (nube.OUTPUT / "pending.json").touch()
        with self.assertRaises(ValueError):
            nube.build()

    def test_local_summary_survives_repeat(self):
        with patch.multiple(p, PUBLIC=self.output, PENDING=nube.PROPOSAL):
            p.compare(self.items)
            doc = p.read(p.PENDING)
            doc["requirements"][0] = "Edición manual"
            p.save(p.PENDING, doc)
            p.compare(self.items)
            self.assertEqual(p.read(p.PENDING), doc)

    def test_local_invocation_cannot_push(self):
        with patch.dict(os.environ, {"GITHUB_ACTIONS": "false"}), patch.object(github, "run") as run:
            with self.assertRaises(RuntimeError):
                github.review()
            run.assert_not_called()

    @patch.dict(os.environ, {"GITHUB_ACTIONS": "true", "GITHUB_REF": "refs/heads/main",
                             "GITHUB_RUN_ID": "42", "GITHUB_RUN_ATTEMPT": "1"})
    def test_github_branch_and_manual_review(self):
        with patch.object(github, "run", return_value="[]") as run:
            self.assertIn("Sin cambios", github.review())
            self.assertEqual(run.call_count, 1)
        with patch.object(p, "fetch", return_value=self.items):
            nube.propose()
        with patch.object(github, "run", return_value="[]") as run:
            github.review()
            run.assert_any_call("git", "push", "origin", "HEAD:refs/heads/monitor/pension65-42-1")
            self.assertEqual(run.call_args.args[:3], ("gh", "pr", "create"))
            self.assertFalse(any("merge" in call.args for call in run.call_args_list))
        opened = json.dumps([dict(headRefName="monitor/pension65-42-1",
                                  isCrossRepository=False, url="revision")])
        previous = p.read(nube.PROPOSAL)
        previous["requirements"] = ["Corrección", "Manual"]
        with patch.object(github, "run", side_effect=[opened, "", json.dumps(previous)]) as run:
            self.assertIn("conservan", github.review())
            self.assertEqual(run.call_count, 3)
        with patch.object(github, "run", side_effect=[opened, "", json.dumps(self.current)]):
            with self.assertRaises(ValueError):
                github.review()
        nube.PROPOSAL.unlink()
        with patch.object(github, "run", return_value=opened), self.assertRaises(ValueError):
            github.review()
