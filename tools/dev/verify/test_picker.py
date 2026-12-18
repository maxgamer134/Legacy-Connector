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

    def test_beta_173_is_not_confused_with_a_mod_version(self):
        self.assertIsNone(picker.infer("mowziesmobs-1.7.3.jar"))
        self.assertEqual(picker.infer("Y:/r/test-mods-b173/Aether_1.7.3_v1.01.zip"), "b1.7.3")


if __name__ == "__main__":
    unittest.main()
