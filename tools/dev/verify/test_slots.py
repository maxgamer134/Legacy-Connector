import os
import pathlib
import shutil
import subprocess
import tempfile
import unittest

HERE = pathlib.Path(__file__).resolve().parent


def bash():
    # on Windows a plain "bash" may be WSL's
    git = shutil.which("git")
    if os.name == "nt" and git:
        for up in pathlib.Path(git).resolve().parents:
            if (up / "bin" / "bash.exe").exists():
                return str(up / "bin" / "bash.exe")
    return shutil.which("bash")


@unittest.skipUnless(bash(), "no bash")
class SlotTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp().replace("\\", "/")
        self.slot = self.dir + "/slot"

    def tearDown(self):
        shutil.rmtree(self.dir)

    def run_sh(self, script):
        env = dict(os.environ, VERIFY_SLOTS=self.slot)
        p = subprocess.run([bash(), "-c", 'cd "$1" && . ./slots.sh\n' + script, "x", str(HERE).replace("\\", "/")], capture_output=True, text=True, env=env, timeout=60)
        return p.stdout.strip()

    DEAD = "sleep 0 & dead=$!; wait $dead; mkdir $SLOTS; "

    def test_a_slot_is_taken_named_and_given_back(self):
        self.assertEqual("held gone", self.run_sh('take_slot; grep -q "^verify.sh pid ${BASHPID:-$$} " $SLOTS/owner && printf "held "; drop_slot; [ -e $SLOTS ] || echo gone'))

    def test_a_dead_owners_slot_is_taken_over(self):
        self.assertEqual("mine", self.run_sh(self.DEAD + 'echo "verify.sh pid $dead $SLOT_TABLE in /x" > $SLOTS/owner; take_slot; grep -q "pid ${BASHPID:-$$} " $SLOTS/owner && echo mine'))
        self.assertEqual(["slot"], os.listdir(self.dir))

    def kept(self, owner):
        return self.run_sh(self.DEAD + owner + ' reclaim_slot $SLOTS && echo taken || echo kept; ls -d $SLOTS >/dev/null && echo there').split()

    def test_other_slots_are_kept(self):
        for owner in ('echo "verify.sh pid $$ $SLOT_TABLE in /x" > $SLOTS/owner;',         # alive
                      'echo "verify.sh pid $dead pid:[1] in /x" > $SLOTS/owner;',          # a container's
                      'echo "corpus_run_1201 pid $dead in /x" > $SLOTS/owner;',            # another tool's
                      ': > $SLOTS/owner;', ''):                                             # just taken, made by hand
            with self.subTest(owner):
                self.assertEqual(["kept", "there"], self.kept(owner))
                shutil.rmtree(self.slot)


if __name__ == "__main__":
    unittest.main()
