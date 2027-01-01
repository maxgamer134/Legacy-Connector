"""python -m unittest tools/dev/test_check_runtime_resources.py: what counts as a resource of the runtime before and after processResources."""
import contextlib, io, os, sys, tempfile, unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_runtime_resources as check

GRADLE = """
tasks.named('jar') {
    from(project(':loader').layout.projectDirectory.dir('src/res/other')) { into 'legacyconnector/other' }
}
tasks.named('processResources') {
    // from(project(':loader').layout.projectDirectory.dir('src/res/off')) { into 'legacyconnector/off' }
    from(project(':loader').layout.projectDirectory.dir('src/res/whole')) { into 'legacyconnector/whole' }
    from(project(':loader').layout.projectDirectory.dir('src/res/some')) {
        include 'a.tsv'
        into 'legacyconnector/some'
    }
    from(project(':loader').layout.projectDirectory.dir('src/res/less')) { into 'legacyconnector/less'; exclude 'x.tsv' }
    from(project(':loader').layout.buildDirectory.dir('generated/made'))
    from(project(':loader').layout.buildDirectory.dir('generated/part')) { include 'b.tsv' }
}
"""
LOADER_GRADLE = """
def madeDir = layout.buildDirectory.dir('generated/made')
def made = madeDir.map { it.file('legacyconnector/made/a.tsv') }
def part = layout.buildDirectory.dir('generated/part').map { it.file('legacyconnector/part/a.tsv') }
"""


class T(unittest.TestCase):
    def run_check(self, name, *args, source=True, built=False):
        with tempfile.TemporaryDirectory() as root:
            def write(path, text):
                os.makedirs(os.path.dirname(os.path.join(root, path)), exist_ok=True)
                with open(os.path.join(root, path), "w", encoding="utf-8") as f: f.write(text)
            write("build.gradle", GRADLE)
            write("loader/build.gradle", LOADER_GRADLE)
            write("src/main/java/org/A.java", 'class A { String s = "/legacyconnector/%s"; }' % name)
            if source: write("loader/src/res/" + name, "x")
            if built: write("build/resources/main/legacyconnector/" + name, "x")
            dirs = [os.path.join(root, "build", "resources", "main"), os.path.join(root, "src", "main", "resources")]
            with mock.patch.multiple(check, ROOT=root, RESOURCE_DIRS=dirs, DYNAMIC=[], FORCED=[]), contextlib.redirect_stdout(io.StringIO()):
                return check.main(args)

    def test_gate_wants_the_copied_file(self):
        self.assertEqual(1, self.run_check("whole/new.tsv"))
        self.assertEqual(0, self.run_check("whole/new.tsv", built=True))

    def test_before_the_build_a_whole_folder_counts(self):
        self.assertEqual(0, self.run_check("whole/new.tsv", "--before-build"))
        self.assertEqual(1, self.run_check("whole/new.tsv", "--before-build", source=False))

    def test_a_choice_of_files_or_another_task_does_not_count(self):
        for name in ("some/b.tsv", "less/x.tsv", "off/a.tsv", "other/a.tsv"):
            self.assertEqual(1, self.run_check(name, "--before-build"), name)

    def test_before_the_build_a_file_a_task_makes_counts(self):
        self.assertEqual(0, self.run_check("made/a.tsv", "--before-build", source=False))
        self.assertEqual(1, self.run_check("made/a.tsv", source=False))
        for name in ("made/other.tsv", "part/a.tsv"):
            self.assertEqual(1, self.run_check(name, "--before-build", source=False), name)

    def test_the_real_build_file_is_read(self):
        with open(os.path.join(check.ROOT, "build.gradle"), encoding="utf-8") as f: copies = check.whole_folder_copies(f.read())
        self.assertIn(("loader/src/main/resources/legacyconnector/resource", "legacyconnector/resource"), copies)
        self.assertTrue(all("/forward" not in folder for folder, _ in copies))

    def test_quick_check_asks_for_it(self):
        import quick_check
        self.assertIn("check_runtime_resources.py --before-build", quick_check.SCRIPTS)


if __name__ == "__main__": unittest.main()
