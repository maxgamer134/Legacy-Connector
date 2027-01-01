"""python -m unittest test_world_compare (in tools/dev/verify): what two worlds of one seed are said to differ in."""
import json
import os
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ci_suite  # noqa: E402
import suite_jars  # noqa: E402
import world_compare  # noqa: E402

AREA = "area\ta:b\t300,300\t10\n"
ONE = AREA + "chunk\ta:b\t1,1\tminecraft:stone=5 mod:brick=3\nchunk\ta:b\t1,2\tminecraft:stone=9\nstart\ta:b\t1,1\tmod:tower\t0,0,0,5,5,5\ndone\n"
TWO = AREA + "chunk\ta:b\t1,1\tminecraft:stone=8\nchunk\ta:b\t1,2\tminecraft:stone=9\nstart\ta:b\t1,2\tmod:tower\t0,0,0,5,5,5\ndone\n"
LOG = "[x] [LegacyConnector/]: populate order: dimension 4 number %d chunk %s\n"


def compare(*files, logs=(), require_villages=False):
    with tempfile.TemporaryDirectory() as d:
        for n, text in enumerate(files, 1):
            if text is not None:
                with open(os.path.join(d, "%d.txt" % n), "w") as f:
                    f.write(text)
        return world_compare.compare(d, 2, logs, require_villages=require_villages)


class Compare(unittest.TestCase):
    def test_the_same_world(self):
        self.assertEqual(([], ["a:b: 0 of 2 chunks hold other blocks", "a:b: 1 structure starts, the same"]), compare(ONE, ONE))

    def test_a_difference_is_said_and_no_problem(self):
        problems, lines = compare(ONE, TWO)
        self.assertEqual([], problems)
        self.assertEqual(["a:b: 1 of 2 chunks hold other blocks: 1,1", "a:b: blocks mod:brick 3 -> 0 (1 chunks), minecraft:stone 14 -> 17 (1 chunks)", "a:b: chunks with blocks of mods in one world only: 1,1",
                          "a:b: 1 structure starts; other: mod:tower at 1,1, mod:tower at 1,2"], lines)

    def test_a_missing_or_shorter_fingerprint_is_a_problem(self):
        for other in (None, "", ONE.replace("done\n", ""), "done\n", ONE.replace("300,300", "9,9"), ONE.replace("chunk\ta:b\t1,2\tminecraft:stone=9\n", "")):
            self.assertEqual(1, len(compare(ONE, other)[0]), other)

    def test_the_order_counts_in_the_area_of_the_fingerprint(self):
        order = lambda *chunks: "".join(LOG % (n, c) for n, c in enumerate(chunks, 1))
        spawn, other = order("-3,-3", "-3,-2", "1,1", "1,2"), order("-3,-2", "-3,-3", "1,1", "1,2")
        self.assertIn("dimension 4: 2 and 2 chunks, 0 in one run only; 1 pairs of touching chunks, 0 swapped", compare(ONE, ONE, logs=(spawn, other))[1][-1])
        self.assertIn("1 pairs of touching chunks, 1 swapped", compare(ONE, ONE, logs=(spawn, order("1,2", "1,1")))[1][-1])
        self.assertIn("2 and 1 chunks, 1 in one run only; 0 pairs", compare(ONE, ONE, logs=(spawn, order("1,1")))[1][-1])

    def test_a_village(self):
        house = "piece\ta:b\t1,1\tminecraft:village_plains\tSingle[mod:house] NONE\t%d,60,0,9,70,9\ndone\n"
        a, b = ONE.replace("done\n", house % 0), ONE.replace("done\n", house % 1)
        self.assertEqual("a:b: 1 village buildings and streets, the same", compare(a, a)[1][-1])
        self.assertEqual("a:b: 1 village buildings and streets; other: Single[mod:house] NONE at 0,60,0,9,70,9, Single[mod:house] NONE at 1,60,0,9,70,9", compare(a, b)[1][-1])
        self.assertEqual([], compare(a, b)[0])

    def test_required_legacy_village_rejects_missing_or_different_buildings(self):
        world = ONE.replace("a:b", "minecraft:overworld")
        house = "piece\tminecraft:overworld\t1,1\tminecraft:village_plains\tLegacyVillage1122[handler in plains] NONE\t0,60,0,9,70,9\ndone\n"
        street = house.replace("LegacyVillage1122[handler in plains]", "Single[minecraft:village/plains/streets/straight_01]")
        a = world.replace("done\n", house)
        self.assertEqual([], compare(a, a, require_villages=True)[0])
        self.assertIn("village buildings and streets differ", compare(a, a.replace("0,60,0", "1,60,0"), require_villages=True)[0][0])
        for other in (world, world.replace("done\n", street), a.replace("minecraft:village_plains", "mod:tower")):
            self.assertEqual(2, len(compare(other, other, require_villages=True)[0]))
        self.assertIn("launch 2: no legacy", compare(a, world, require_villages=True)[0][0])

    def test_the_order(self):
        a, b = LOG % (1, "0,0") + LOG % (2, "0,1") + LOG % (3, "0,2"), LOG % (1, "0,0") + LOG % (2, "0,2") + LOG % (3, "0,1")
        self.assertIn("dimension 4: the same, 3 chunks", compare(ONE, ONE, logs=(a, a))[1][-1])
        self.assertIn("dimension 4: 3 and 3 chunks, 0 in one run only; 2 pairs of touching chunks, 1 swapped", compare(ONE, ONE, logs=(a, b))[1][-1])   # 0,0 and 0,2 do not touch
        self.assertEqual("chunks populated more than once: launch 1, dimension 4, 0,0", compare(ONE, ONE, logs=("populate audit: dimension 4 chunk 0,0 populated 2 times\n", ""))[1][-1])


class Control(unittest.TestCase):
    """What the game does without mods is taken off."""
    KNOWN = {"a:b": {"chunks": 2, "differ": 1, "blocks": ["minecraft:stone"]}}

    def lines(self, one, two, known):
        with tempfile.TemporaryDirectory() as d:
            for n, text in enumerate((one, two), 1):
                with open(os.path.join(d, "%d.txt" % n), "w") as f:
                    f.write(text)
            return world_compare.compare(d, 2, (), known)[1]

    def test_only_what_goes_beyond(self):
        lines = self.lines(ONE, TWO, self.KNOWN)
        self.assertEqual(["a:b: 1 of 2 chunks hold other blocks, without mods 1 of 2: no more than the game's own",
                          "a:b: 1 chunks differ in blocks that never do without mods: 1,1", "a:b: blocks mod:brick 3 -> 0 (1 chunks)"], lines[:3])
        lines = self.lines(ONE, ONE.replace("minecraft:stone=5", "minecraft:stone=6"), self.KNOWN)
        self.assertIn("0 chunks differ in blocks that never do", lines[1])
        self.assertFalse([l for l in lines if ": blocks " in l])

    def test_more_chunks_than_without_mods(self):
        self.assertIn("MORE than", self.lines(ONE, TWO, {"a:b": {"chunks": 100, "differ": 40, "blocks": ["minecraft:stone"]}})[0])

    def test_a_dimension_the_control_does_not_know_is_listed_whole(self):
        self.assertEqual(self.lines(ONE, TWO, None), self.lines(ONE, TWO, {"c:d": self.KNOWN["a:b"]}))

    def test_recorded_from_a_folder_and_from_metrics(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.object(world_compare, "CONTROL", os.path.join(d, "control.json")):
            self.assertIsNone(world_compare.control())
            folder = os.path.join(d, "f")
            os.mkdir(folder)
            for n, text in enumerate((ONE, TWO), 1):
                with open(os.path.join(folder, "%d.txt" % n), "w") as f:
                    f.write(text)
            expected = {"a:b": {"chunks": 2, "differ": 1, "blocks": ["minecraft:stone", "mod:brick"]}}
            world_compare.record(folder)
            self.assertEqual(expected, world_compare.control())
            metrics = os.path.join(d, "metrics.json")
            with open(metrics, "w") as f:
                json.dump({"world": expected}, f)
            os.remove(world_compare.CONTROL)
            world_compare.record(metrics)
            self.assertEqual(expected, world_compare.control())


class Suites(unittest.TestCase):
    def test_a_suite_without_mods_says_so(self):
        for name in suite_jars.known():
            text = ci_suite.read(os.path.join(suite_jars.SUITES, name + ".txt"))
            doc = suite_jars.manifest(name)
            self.assertEqual(ci_suite.headers(text, "no-mods") == ["yes"], not doc["jars"] and not doc["missing"], name)

    def test_a_suite_with_new_worlds_starts_twice_and_writes_them_down(self):
        found = 0
        for name in os.listdir(suite_jars.SUITES):
            text = ci_suite.read(os.path.join(suite_jars.SUITES, name))
            if ci_suite.headers(text, "fresh-world"):
                found += 1
                self.assertEqual((["yes"], ["2"]), (ci_suite.headers(text, "fresh-world"), ci_suite.headers(text, "launches")), name)
                self.assertIn("WORLD FINGERPRINT DONE", ci_suite.script_run(text)[0])
        self.assertGreaterEqual(found, 3)


if __name__ == "__main__":
    unittest.main()
