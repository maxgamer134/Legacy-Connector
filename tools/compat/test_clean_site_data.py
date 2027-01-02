#!/usr/bin/env python3
"""run: python tools/compat/test_clean_site_data.py"""
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import clean_site_data as c  # noqa: E402


def run(mc, source=None, mods=(), **counts):
    r = {"mc": mc, "version": "v", "date": "d", "counts": counts, "mods": [[n, "1", k, ""] for n, k in mods]}
    if source:
        r["source"] = source
    return r


class Clean(unittest.TestCase):
    def test_runs(self):
        h = {"runs": [run("1.20.1", "atm9"), run("1.20.1"), run("1.2.5"), run("1.2.5", "mcarchive"), run("1.3.1"),
                      run("1.20.1", "modrinth", [("A", "links"), ("B", "native"), ("C", "obsolete"), ("D", "engine")], links=1, native=1, obsolete=1, engine=1)]}
        gone = c.clean_runs(h)
        self.assertEqual([("1.2.5", "mcarchive"), ("1.3.1", None), ("1.20.1", "modrinth")], [(r["mc"], r.get("source")) for r in h["runs"]])
        self.assertEqual({"links": 1, "engine": 1}, h["runs"][-1]["counts"])
        self.assertEqual(["A", "D"], [m[0] for m in h["runs"][-1]["mods"]])
        self.assertEqual((1, 2, 2), (gone["atm9 runs"], gone["local runs"], gone["rows"]))
        self.assertFalse(c.clean_runs(h))

    def test_mods(self):
        e = lambda mc, source, date, status="loads": {"mc": mc, "source": source, "date": date, "status": status}
        stay = [e("1.20.1", "probe", "2026-12-09"), e("1.20.1", "client", "2026-11-01"), e("1.7.10", "probe", "2026-11-01")]
        stay += [e("1.16.5", "probe", "2027-01-01", "native"), e("1.20.1", "probe", "2026-11-23", "native")]
        d = {"mods": stay + [e("1.20.1", "probe", "2026-12-08")]}
        self.assertEqual({"1.20.1 pack entries": 1}, dict(c.clean_mods(d)))
        self.assertEqual(stay, d["mods"])


if __name__ == "__main__":
    unittest.main()
