"""python -m unittest test_original_world (in tools/dev/verify): the downloads of the original server, without a network."""
import os
import sys
import gzip
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import original_player_file  # noqa: E402
import original_world  # noqa: E402


class Downloads(unittest.TestCase):
    def test_a_download_that_comes_on_the_third_try(self):
        action = mock.Mock(side_effect=[OSError("refused"), OSError("refused"), "there"])
        with mock.patch.object(original_world.time, "sleep") as sleep:
            self.assertEqual("there", original_world.retry("Forge", action))
        self.assertEqual(2, sleep.call_count)

    def test_three_failures_say_what_could_not_be_downloaded(self):
        with mock.patch.object(original_world.time, "sleep"), self.assertRaises(original_world.Unavailable) as raised:
            original_world.retry("Forge 1.20.1", mock.Mock(side_effect=OSError("refused")))
        self.assertIn("original server could not be downloaded: Forge 1.20.1", str(raised.exception))

    def test_the_cache_key_holds_the_versions_and_the_installers(self):
        with mock.patch.object(original_world, "fetch", return_value=b"aaaa"):
            key, prefix = original_world.cache_key(["forge1122nbt", "forge1122data"])
        with mock.patch.object(original_world, "fetch", return_value=b"bbbb"):
            other, _ = original_world.cache_key(["forge1122data"])
        self.assertEqual("original-server-1.12.2-14.23.5.2860-", prefix)
        self.assertTrue(key.startswith(prefix))
        self.assertNotEqual(key, other)

    def test_without_the_hashes_what_was_saved_before_is_restored(self):
        with mock.patch.object(original_world, "fetch", side_effect=OSError("refused")), mock.patch.object(original_world.time, "sleep"):
            key, prefix = original_world.cache_key(["forge1201"])
        self.assertEqual(prefix + "unknown", key)



class PlayerFile(unittest.TestCase):
    """The player file put together from the stacks the original server saved in a chest."""

    @staticmethod
    def chunk(modern):
        f = original_player_file
        stack = {"Slot": (f.BYTE, 2), "id": (f.STRING, "mod:thing"), "Count": (f.BYTE, 64), "tag": (f.COMPOUND, {"lc": (f.INT, 4)}),
                 "ForgeCaps": (f.COMPOUND, {"Parent": (f.COMPOUND, {"list": (f.LIST, (0, [])), "many": (f.LONGS, [1, -2]), "few": (f.BYTES, [-1])})})}
        chest = {"x": (f.INT, 1), "y": (f.INT, 100), "z": (f.INT, 1), "Items": (f.LIST, (f.COMPOUND, [stack]))}
        tiles = (f.LIST, (f.COMPOUND, [chest]))
        root = {"DataVersion": (f.INT, 3465), "block_entities": tiles} if modern else {"DataVersion": (f.INT, 2586), "Level": (f.COMPOUND, {"TileEntities": tiles})}
        return stack, f.write(root)

    def test_the_stacks_stay_as_they_were_saved(self):
        f = original_player_file
        plan = {"chest": [1, 100, 1], "inventory": [[2, 18], [2, 100], [2, -106]], "ender": [[2, 0]], "pos": [8.5, 100.0, 6.5]}
        for modern in (False, True):
            stack, chunk = self.chunk(modern)
            self.assertEqual(f.write(f.read(chunk)), chunk)
            with tempfile.TemporaryDirectory() as d:
                path = os.path.join(d, "player.dat")
                f.assemble(chunk, plan, path)
                with gzip.open(path) as file:
                    data = file.read()
            made = f.read(data)
            for key, slots in (("Inventory", [18, 100, -106]), ("EnderItems", [0])):
                found = made[key][1][1]
                self.assertEqual([s["Slot"][1] for s in found], slots)
                for s in found:
                    self.assertEqual(f.write(dict(s, Slot=(f.BYTE, 2))), f.write(f.read(f.write(stack))))
            self.assertEqual("previousPlayerGameType" in made, not modern)
            self.assertEqual(original_world.read_nbt(data)["abilities"]["mayBuild"], 1)  # the tool's other reader reads it too

    def test_what_mods_keep_about_a_player(self):
        f = original_player_file
        plan = {"chest": [1, 100, 1], "inventory": [], "ender": [], "pos": [0.0, 0.0, 0.0], "capabilities": {"mod:worn": 2},
                "beside": {"suffix": "_mod", "inventory": "inv", "size": 45, "slots": [[2, 30]], "ints": {"ticks": 0}, "flags": {"seen": 1}, "tasks": ["a note"]}}
        for modern in (False, True):
            stack, chunk = self.chunk(modern)
            own = {k: v for k, v in stack.items() if k != "Slot"}
            with tempfile.TemporaryDirectory() as d:
                f.assemble(chunk, plan, os.path.join(d, "player.dat"))
                with gzip.open(os.path.join(d, "player.dat")) as file:
                    made = f.read(file.read())
                with gzip.open(os.path.join(d, "player_mod.dat")) as file:
                    beside = file.read()
            saved = f.read(f.write(own))
            self.assertEqual(made["ForgeCaps"], (f.COMPOUND, {"mod:worn": (f.COMPOUND, saved)}))
            read = f.read(beside)
            self.assertEqual(read["inv"][1]["Size"], (f.INT, 45))
            self.assertEqual(read["inv"][1]["Items"], (f.LIST, (f.COMPOUND, [dict(saved, Slot=(f.INT, 30))])))
            read = original_world.read_nbt(beside)
            self.assertEqual((read["ticks"], read["seen"], read["tasks"]), (0, 1, [{"index": 0, "todo": "a note"}]))

    def test_a_stack_that_was_not_saved_is_an_error(self):
        _, chunk = self.chunk(True)
        with self.assertRaises(SystemExit):
            original_player_file.assemble(chunk, {"chest": [1, 100, 1], "inventory": [[3, 0]], "ender": [], "pos": [0.0, 0.0, 0.0]}, "unused")


if __name__ == "__main__":
    unittest.main()
