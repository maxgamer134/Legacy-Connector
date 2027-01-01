#!/usr/bin/env python3
"""Tests for launch-pack.py: --control stops when the Legacy Connector jar cannot take commands. Run: python3 tools/dev/test_launch_pack.py"""
import importlib.util, tempfile, unittest, zipfile
from pathlib import Path

spec = importlib.util.spec_from_file_location("launch_pack", Path(__file__).with_name("launch-pack.py"))
lp = importlib.util.module_from_spec(spec)
spec.loader.exec_module(lp)

CONTROL = lp.SCENARIO + "control"
IN_JAR = "META-INF/legacyconnector/runtime/" + lp.CLIENT  # where bundleJar puts the runtime's classes


class ControlProblem(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.dir.cleanup)

    def jar(self, name, *entries):
        path = Path(self.dir.name) / name
        with zipfile.ZipFile(path, "w") as z:
            for e in entries:
                z.writestr(e, b"")
        return path

    def release(self):
        return self.jar("layer.jar", IN_JAR + "WorldScreenshotTest.class")

    def test_release_jar_is_refused(self):
        self.assertIn("no RemoteControl", lp.control_problem([CONTROL], [self.jar("other.jar", "a/B.class"), self.release()]))

    def test_jar_with_the_class_is_taken(self):
        jar = self.jar("dev.jar", IN_JAR + "WorldScreenshotTest.class", IN_JAR + "RemoteControl.class")
        self.assertIsNone(lp.control_problem([CONTROL], [jar]))

    def test_no_layer_at_all(self):
        self.assertIn("no Legacy Connector jar", lp.control_problem([CONTROL], [self.jar("other.jar", "a/B.class")]))

    def test_the_last_scenario_counts(self):
        self.assertIsNone(lp.control_problem([CONTROL, lp.SCENARIO + "commands"], [self.release()]))
        self.assertIsNotNone(lp.control_problem([lp.SCENARIO + "commands", CONTROL], [self.release()]))

    def test_a_normal_start_needs_nothing(self):
        self.assertIsNone(lp.control_problem(["-Xmx4g"], []))

    def test_a_broken_jar_is_passed_over(self):
        broken = Path(self.dir.name) / "broken.jar"
        broken.write_bytes(b"no zip")
        self.assertIn("no RemoteControl", lp.control_problem([CONTROL], [broken, self.release()]))


if __name__ == "__main__":
    unittest.main()
