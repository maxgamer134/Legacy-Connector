#!/usr/bin/env python3
import pathlib, shutil, struct, subprocess, tempfile, unittest, zipfile, os

import renamed_overrides as ro


def game():
    return ro.Game(
        {"mc/Boat": ["mc/Entity"], "mc/Entity": ["java/lang/Object"]},
        {"mc/Boat": {"getVariant()I", "seal()V"}, "mc/Entity": {"moved()V", "oldStays()V", "kept()V"}},
        {("mc/Boat", "seal()V")})


class Candidates(unittest.TestCase):
    def of(self, renames, covered=None):
        return [c[:4] for c in ro.candidates(renames, covered or {}, game())]

    def test_a_rename_without_a_bridge_is_listed(self):
        self.assertEqual([("mc/Boat", "getBoatType", "()I", "getVariant")], self.of([("mc/Boat", "getBoatType", "()I", "getVariant", "t")]))

    def test_a_row_of_any_descriptor_takes_the_new_method_s(self):
        self.assertEqual([("mc/Boat", "move", "()V", "moved")], self.of([("mc/Boat", "move", "*", "moved", "t")]))

    def test_a_bridge_of_the_owner_or_a_super_type_covers_it(self):
        row = [("mc/Boat", "move", "()V", "moved", "t")]
        self.assertEqual([], self.of(row, {"move": [("mc/Entity", "()V")]}))
        self.assertEqual([], self.of(row, {"move": [("mc/Boat", "()V")]}))
        self.assertEqual(1, len(self.of(row, {"move": [("mc/Other", "()V")]})))

    def test_what_no_mod_can_override_or_still_has_its_old_name_is_not_listed(self):
        self.assertEqual([], self.of([("mc/Boat", "close", "()V", "seal", "t"),      # final, static or private
                                      ("mc/Boat", "oldStays", "()V", "kept", "t"),   # the old name is still a method
                                      ("mc/Boat", "gone", "()V", "nowhere", "t")])) # no 1.21.1 method of the new name

    def test_rows_are_read_from_the_tables_under_the_host_names(self):
        with tempfile.TemporaryDirectory() as d:
            stage = pathlib.Path(d) / "1.19.2"
            stage.mkdir()
            (stage / "mc-classes.tsv").write_text("mc/OldBoat\tmc/Boat\n", encoding="utf-8")
            (stage / "mc-calls.tsv").write_text("mc/OldBoat\tgetBoatType\t()I\t=\tgetVariant\nmc/OldBoat\tswap\t()I\t=\tother\t()J\n"
                                                "mc/OldBoat\thelped\t()I\tHelper\thelped\n", encoding="utf-8")
            (stage / "mc-bridges.tsv").write_text("mc/OldBoat\tmove\t()V\tmoved\t()V\t-\t-\t-\n", encoding="utf-8")
            renames, covered = ro.tables(pathlib.Path(d), ("1.19.2",))
            self.assertEqual([("mc/Boat", "getBoatType", "()I", "getVariant", "1.19.2/mc-calls.tsv")], renames)
            self.assertEqual({"move": [("mc/Boat", "()V")]}, dict(covered))

    def test_the_shipped_bridges_cover_what_mods_override(self):
        g = ro.Game.load()
        if not g.methods:
            self.skipTest("no index")
        listed = {(c[0].rsplit("/", 1)[-1], c[1]) for c in ro.candidates(*ro.tables(), g)}
        for row in (("Boat", "getBoatType"), ("Boat", "setType"), ("Explosion", "getSourceMob"), ("Entity", "wasKilled"),
                    ("AbstractHorse", "isArmor"), ("Entity", "setOnGroundWithKnownMovement")):
            self.assertNotIn(row, listed)


def javac():
    home = os.environ.get("JAVA_HOME")
    for c in ([str(pathlib.Path(home) / "bin" / "javac")] if home else []) + ["javac"]:
        found = shutil.which(c)
        if found:
            return found
    return None


@unittest.skipUnless(javac(), "no javac")
class Jars(unittest.TestCase):
    def test_only_a_class_that_declares_the_old_name_below_the_owner_counts(self):
        sources = {"mc/Boat.java": "package mc; public class Boat {}",
                   "mod/Old.java": "package mod; public class Old extends mc.Boat { public int getBoatType() { return 0; } }",
                   "mod/Both.java": "package mod; public class Both extends mc.Boat { public int getBoatType() { return 0; } public int getVariant() { return 0; } }",
                   "mod/Own.java": "package mod; public class Own { public int getBoatType() { return 0; } }"}
        with tempfile.TemporaryDirectory() as d:
            root = pathlib.Path(d)
            for name, text in sources.items():
                (root / "src" / name).parent.mkdir(parents=True, exist_ok=True)
                (root / "src" / name).write_text(text, encoding="utf-8")
            subprocess.run([javac(), "-d", str(root / "out"), "-proc:none", *[str(root / "src" / n) for n in sources]], check=True,
                           stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
            jar = root / "mod.jar"
            with zipfile.ZipFile(jar, "w") as z:
                for f in (root / "out" / "mod").glob("*.class"):
                    z.write(f, "mod/" + f.name)
            found = ro.candidates([("mc/Boat", "getBoatType", "()I", "getVariant", "t")], {}, game())
            self.assertEqual({ro.key(found[0]): ["mod.jar: Old"]}, dict(ro.overriding(found, [jar], game(), None)))


if __name__ == "__main__":
    unittest.main()
