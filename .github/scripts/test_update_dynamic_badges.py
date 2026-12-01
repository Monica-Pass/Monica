import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError
from xml.etree import ElementTree as ET

import update_dynamic_badges as badges


class BadgeUpdateTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.output = Path(temporary.name)
        self.repo = {"stargazers_count": 1296, "open_issues_count": 20}
        self.responses = {
            "": self.repo,
            "/releases/latest": {"tag_name": "V1.0.333"},
            "/releases?per_page=100&page=1": [
                {"draft": False, "assets": [{"download_count": 12345}]},
                {"draft": False, "assets": [{"download_count": 678}]},
                {"draft": True, "assets": [{"download_count": 999999}]},
            ],
        }
        for name in ("stars", "issues", "release", "downloads"):
            (self.output / f"{name}.svg").write_bytes(b"last successful image")
        self.before = self.snapshot()
        self.addCleanup(patch.stopall)
        patch.object(badges, "OUT", self.output).start()

    def snapshot(self):
        return {p.name: p.read_bytes() for p in self.output.iterdir()}

    def test_counts_sizes_and_existing_download_semantics(self):
        with patch.object(badges, "api", side_effect=self.responses.__getitem__):
            badges.main()
        ns = "{http://www.w3.org/2000/svg}"
        expected = {
            "stars.svg": ("Stars : 1296", "30"),
            "issues.svg": ("Issues : 20", "30"),
            "release.svg": ("Release V1.0.333", "24"),
            "downloads.svg": ("Downloads 13k", "24"),
        }
        self.assertEqual(self.snapshot().keys(), expected.keys())
        for name, (title, height) in expected.items():
            root = ET.fromstring((self.output / name).read_bytes())
            self.assertEqual(root.tag, ns + "svg")
            self.assertEqual(root.attrib["height"], height)
            self.assertEqual(root.find(ns + "title").text, title)

    def test_release_pagination_is_counted(self):
        self.responses["/releases?per_page=100&page=1"] = [
            {"draft": False, "assets": [{"download_count": 1}]}
        ] * 100
        self.responses["/releases?per_page=100&page=2"] = [
            {"draft": False, "assets": [{"download_count": 7}]}
        ]
        with patch.object(badges, "api", side_effect=self.responses.__getitem__):
            badges.main()
        self.assertIn("Downloads 107", (self.output / "downloads.svg").read_text())

    def test_api_failure_preserves_all_previous_images(self):
        for failing_path in self.responses:
            for error in (
                TimeoutError("timed out"),
                HTTPError("https://api.github.com", 403, "Forbidden", {}, None),
            ):
                with self.subTest(path=failing_path, error=type(error).__name__):
                    def api(path):
                        if path == failing_path:
                            raise error
                        return self.responses[path]

                    with patch.object(badges, "api", side_effect=api):
                        with self.assertRaises(type(error)):
                            badges.main()
                    self.assertEqual(self.snapshot(), self.before)

    def test_invalid_counts_preserve_all_previous_images(self):
        for field in self.repo:
            for value in (-1, None, "1296", True, 1.5):
                with self.subTest(field=field, value=value):
                    response = dict(self.repo, **{field: value})
                    with patch.object(badges, "api", side_effect=lambda path:
                                      response if path == "" else self.responses[path]):
                        with self.assertRaises(ValueError):
                            badges.main()
                    self.assertEqual(self.snapshot(), self.before)

    def test_missing_count_preserves_all_previous_images(self):
        for field in self.repo:
            response = {k: v for k, v in self.repo.items() if k != field}
            with patch.object(badges, "api", side_effect=lambda path:
                              response if path == "" else self.responses[path]):
                with self.assertRaises(KeyError):
                    badges.main()
            self.assertEqual(self.snapshot(), self.before)

    def test_zero_and_large_counts_remain_complete(self):
        for label in ("Stars", "Issues"):
            widths = []
            for count in (0, 123456789):
                root = ET.fromstring(badges.stats_badge(label, count, "#fff", "#000", ""))
                text = root.find("{http://www.w3.org/2000/svg}text")
                self.assertEqual(text.text, f"{label} : {count}")
                widths.append(float(root.attrib["width"]))
            self.assertGreater(widths[1], widths[0])


if __name__ == "__main__":
    unittest.main()
