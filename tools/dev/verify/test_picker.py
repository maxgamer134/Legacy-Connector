import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import picker


def roots_for(base, spec):
    """spec: [(folder, [file names])] -> ordered roots like the picker builds them"""
    out = []
    for folder, names in spec:
        d = os.path.join(base, folder)
        os.makedirs(d, exist_ok=True)
        for n in names:
            open(os.path.join(d, n), "w").close()
        out.append((d, picker.listing(d)))
    return out


class PickerTest(unittest.TestCase):
    def test_version_folder_beats_earlier_unlabelled_folder(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("test-mods-issues/1", ["ThermalExpansion-3.0.0.jar"]), ("1.12.2 test mods", ["ThermalExpansion-1.12.2-5.5.7.1.jar"])])
            st, path, _ = picker.pick("1.12.2", "ThermalExpansion", roots)
            self.assertEqual(st, "ok")
            self.assertTrue(path.endswith("ThermalExpansion-1.12.2-5.5.7.1.jar"), path)

    def test_other_version_jar_is_never_picked(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("test-mods-147", ["ThermalExpansion-3.0.0.jar"])])
            st, path, note = picker.pick("1.12.2", "ThermalExpansion", roots)
            self.assertEqual(st, "missing")
            self.assertIn("other Minecraft versions", note)

    def test_file_name_token_labels_a_jar(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("misc", ["Foo-1.4.7-2.0.jar", "Foo-1.12.2-2.0.jar"])])
            st, path, _ = picker.pick("1.12.2", "Foo", roots)
            self.assertTrue(path.endswith("Foo-1.12.2-2.0.jar"), path)

    def test_unlabelled_competing_names_are_a_setup_error(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("misc", ["Foo-a.jar", "Foo-b.jar"])])
            self.assertEqual(picker.pick("1.12.2", "Foo", roots)[0], "setup")

    def test_line_without_version_matching_two_versions_is_setup(self):
        with tempfile.TemporaryDirectory() as t:
            lib = os.path.join(t, "lib")
            os.makedirs(lib)
            for n in ("Foo-1.12.2.jar", "Foo-1.7.10.jar"):
                open(os.path.join(lib, n), "w").close()
            self.assertEqual(picker.pick("lib", "Foo", [], lib)[0], "setup")

    def test_wildcard_and_brackets(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("test-mods-152", ["Twilight Forest - MC 1.5.2.jar", "x[1].jar"])])
            self.assertEqual(picker.pick("1.5.2", "Twilight*1.5.2", roots)[0], "ok")
            self.assertEqual(picker.pick("1.5.2", "x[1]", roots)[0], "ok")

    def test_mod_version_token_loses_to_the_version_folder_named_in_the_jar(self):
        self.assertEqual(picker.infer("Y:/r/1.12.2 test mods/Baubles-1.12-1.5.2.jar"), "1.12.2")
        self.assertEqual(picker.infer("Y:/r/test-mods-152/Thing-1.5.2.jar"), "1.5.2")
        self.assertEqual(picker.infer("Y:/r/1.12.2 test mods/Old-1.5.2.jar"), "1.5.2")

    def test_mod_version_token_loses_to_mcmod_info_and_an_earlier_minecraft_version(self):
        # an unlabelled folder: the Minecraft major.minor written first wins over the mod's own version (1.5.2)
        self.assertEqual(picker.infer("Y:/r/corpus/Baubles-1.12-1.5.2.jar"), "1.12.2")
        self.assertEqual(picker.infer("Y:/r/corpus/Thaumcraft-1.7.10-4.2.3.5.jar"), "1.7.10")
        self.assertEqual(picker.infer("Y:/r/corpus/Thing-1.5.2.jar"), "1.5.2")
        self.assertEqual(picker.infer("Y:/r/corpus/Thing-1.7-1.5.2.jar"), "1.5.2")  # 1.7 names two hosted versions: no answer
        import zipfile
        with tempfile.TemporaryDirectory() as t:
            jar = os.path.join(t, "Odd-1.5.2.jar")
            with zipfile.ZipFile(jar, "w") as z:
                z.writestr("mcmod.info", '[{"modid": "odd", "mcversion": "1.12"}]')
            self.assertEqual(picker.infer(jar), "1.12.2")
            jar2 = os.path.join(t, "Odd2-1.5.2.jar")
            with zipfile.ZipFile(jar2, "w") as z:
                z.writestr("mcmod.info", '[{"modid": "odd", "mcversion": "${mcversion}"}]')
            self.assertEqual(picker.infer(jar2), "1.5.2")
            st, path, _ = picker.pick("1.12.2", "Odd", [(t, picker.listing(t))])
            self.assertEqual((st, os.path.basename(path)), ("ok", "Odd-1.5.2.jar"))
            # a stale mcmod.info of the same Minecraft line does not move the name's version (1.7.2 left in a 1.7.10 build)
            stale = os.path.join(t, "Stale-1.7.10-1.1.jar")
            with zipfile.ZipFile(stale, "w") as z:
                z.writestr("mcmod.info", '[{"modid": "stale", "mcversion": "1.7.2"}]')
            self.assertEqual(picker.infer(stale), "1.7.10")
            # a version folder that agrees with the name wins over an mcmod.info of another line
            os.makedirs(os.path.join(t, "1.5.2"))
            agreed = os.path.join(t, "1.5.2", "Items 1.5.2.28.jar")
            with zipfile.ZipFile(agreed, "w") as z:
                z.writestr("mcmod.info", '[{"modid": "items", "mcversion": "1.4.7"}]')
            self.assertEqual(picker.infer(agreed), "1.5.2")
            # a mod's own version that reads as a hosted Minecraft version (1.20.1) loses to mcmod.info and the folder
            os.makedirs(os.path.join(t, "1.6.4"))
            tf = os.path.join(t, "1.6.4", "forest-1.20.1.jar")
            with zipfile.ZipFile(tf, "w") as z:
                z.writestr("mcmod.info", '[{"modid": "forest", "mcversion": "1.6.4"}]')
            self.assertEqual(picker.infer(tf), "1.6.4")

    def test_a_suite_line_keeps_a_jar_name_with_spaces(self):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "s.txt")
            with open(path, "w", encoding="utf-8") as f:
                f.write("# comment\n1.12.2 Botania r1.10-363.jar\n1.12.2 Baubles-1.12-1.5.2.jar\n")
            self.assertEqual(list(picker.parse_suite(path)), [("1.12.2", "Botania r1.10-363.jar"), ("1.12.2", "Baubles-1.12-1.5.2.jar")])

    def test_1165_pack_folder_labels_its_jars(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("test-mods-1165/atm6", ["Patchouli-1.16.4-53.3.jar"]), ("test-mods-1201", ["Patchouli-1.20.1-84.jar"])])
            st, path, _ = picker.pick("1.16.5", "Patchouli", roots)
            self.assertEqual(st, "ok")
            self.assertTrue(path.endswith("atm6/Patchouli-1.16.4-53.3.jar"), path)

    def test_modern_jar_in_unlabelled_folder_is_not_picked_for_a_legacy_line(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("pack", ["cbcmodernwarfare-0.0.6v+mc.1.21.1-neoforge.jar", "day_counter_v1.2_1.17.1_[FORGE].jar"])])
            self.assertEqual(picker.pick("1.5.2", "bcmod", roots)[0], "missing")
            self.assertEqual(picker.pick("1.6.4", "Counter", roots)[0], "missing")
            roots = roots_for(t, [("pack2", ["Botania r1.10-361.jar", "Foo-mc1.21-2.0.jar"])])
            self.assertEqual(picker.pick("1.12.2", "Botania", roots)[0], "ok")  # a two-part mod version is no Minecraft version
            self.assertEqual(picker.pick("1.12.2", "Foo", roots)[0], "missing")
            roots = roots_for(t, [("1.12.2", ["Bar-1.14.2.jar"])])
            self.assertEqual(picker.pick("1.12.2", "Bar", roots)[0], "ok")  # a version folder still wins
            self.assertEqual(picker.pick("lib", "cbcmodernwarfare", roots_for(t, [("pack", [])]), os.path.join(t, "pack"))[0], "ok")

    def test_a_jar_name_pins_that_exact_file(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("a", ["CodeChickenCore-1.7.10-1.0.7.47-universal.jar"]), ("b", ["CodeChickenCore-1.7.10-1.0.7.48-universal.jar"])])
            st, path, _ = picker.pick("1.7.10", "CodeChickenCore-1.7.10-1.0.7.48-universal.jar", roots)
            self.assertEqual(st, "ok")
            self.assertTrue(path.endswith("CodeChickenCore-1.7.10-1.0.7.48-universal.jar"), path)

    def test_a_pinned_jar_absent_with_another_build_present_is_setup(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("a", ["CodeChickenLib-1.7.10-1.1.3.140-universal.jar"])])
            st, _, note = picker.pick("1.7.10", "CodeChickenLib-1.7.10-1.1.3.138-universal.jar", roots)
            self.assertEqual(st, "setup")
            self.assertIn("CodeChickenLib-1.7.10-1.1.3.140-universal.jar", note)

    def test_another_minecraft_versions_build_is_not_drift(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("a", ["journeymap-1.7.10-5.1.4p2-unlimited.jar"])])
            st, _, _ = picker.pick("1.12.2", "journeymap-1.12.2-5.5.5b7.jar", roots)
            self.assertEqual(st, "missing")

    def test_a_pinned_jar_with_nothing_like_it_is_missing(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("a", ["Other-1.0.jar"])])
            st, _, _ = picker.pick("1.7.10", "Traincraft-4.4.1_021.jar", roots)
            self.assertEqual(st, "missing")

    def test_a_match_at_the_start_of_the_name_wins(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("1.12.2", ["ActuallyBaubles-1.12-1.1.jar", "Baubles-1.12-1.5.2.jar"])])
            st, path, note = picker.pick("1.12.2", "Baubles-1.12", roots)
            self.assertEqual((st, os.path.basename(path)), ("ok", "Baubles-1.12-1.5.2.jar"))
            self.assertIn("passed over", note)
            self.assertIn("ActuallyBaubles", note)

    def test_an_inside_match_stays_the_fallback(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("1.12.2", ["ActuallyBaubles-1.12-1.1.jar"])])
            st, path, _ = picker.pick("1.12.2", "Baubles-1.12", roots)
            self.assertEqual((st, os.path.basename(path)), ("ok", "ActuallyBaubles-1.12-1.1.jar"))

    def test_a_leading_tag_or_minecraft_version_still_counts_as_the_start(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("1.7.10", ["AddonForThaumcraft.jar", "[1.7.10] Thaumcraft-4.jar"])])
            st, path, _ = picker.pick("1.7.10", "Thaumcraft", roots)
            self.assertEqual(os.path.basename(path), "[1.7.10] Thaumcraft-4.jar")

    def test_the_version_still_comes_before_the_start_of_the_name(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("misc", ["Baubles-a.jar"]), ("1.12.2", ["ActuallyBaubles-1.1.jar"])])
            st, path, _ = picker.pick("1.12.2", "Baubles", roots)
            self.assertEqual(os.path.basename(path), "ActuallyBaubles-1.1.jar")

    def test_beta_173_is_not_confused_with_a_mod_version(self):
        self.assertIsNone(picker.infer("mowziesmobs-1.7.3.jar"))
        self.assertEqual(picker.infer("Y:/r/test-mods-b173/Aether_1.7.3_v1.01.zip"), "b1.7.3")

    def test_a_full_file_name_beats_a_mod_version_that_reads_as_a_minecraft_one(self):
        with tempfile.TemporaryDirectory() as t:
            roots = roots_for(t, [("pack", ["Botania-1.13.7-GTNH-pre.jar"])])
            self.assertEqual(picker.pick("1.7.10", "Botania-1.13.7-GTNH-pre.jar", roots)[0], "ok")
            self.assertEqual(picker.pick("1.7.10", "Botania", roots)[0], "missing")


if __name__ == "__main__":
    unittest.main()
