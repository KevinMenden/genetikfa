#!/usr/bin/env python3
"""Tests für Knowledge/: python3 -m unittest discover -s Knowledge/scripts"""
import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_context  # noqa: E402
import check_knowledge  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent


class KnowledgeTests(unittest.TestCase):
    def test_consistency(self):
        errors, _ = check_knowledge.check()
        self.assertEqual(errors, [])

    def test_context_cases(self):
        cases = json.loads((ROOT / "context-cases.json").read_text(encoding="utf-8"))["cases"]
        topics, diseases = build_context.load()
        for c in cases:
            with self.subTest(query=c["query"]):
                hits = [t["id"] for t in build_context.match_topics(c["query"], topics)]
                self.assertEqual(hits, c["topics"])
                dis = build_context.match_diseases(c["query"], build_context.match_topics(c["query"], topics), diseases)
                self.assertEqual(dis[0]["orpha"] if dis else None, c["firstOrpha"])
                ctx = build_context.build_context(c["query"])
                if c.get("noContext"):
                    self.assertIsNone(ctx)
                elif ctx is not None:
                    self.assertLessEqual(len(ctx), build_context.MAX_CONTEXT_CHARS + 20)

    def test_every_note_reachable_by_its_keywords(self):
        topics, _ = build_context.load()
        for t in topics["topics"]:
            if not t.get("note"):
                continue
            with self.subTest(topic=t["id"]):
                hits = build_context.match_topics(" ".join(t["keywords"][:2]), topics)
                self.assertIn(t["id"], [h["id"] for h in hits])


if __name__ == "__main__":
    unittest.main()
