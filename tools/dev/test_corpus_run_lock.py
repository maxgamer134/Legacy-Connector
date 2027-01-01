import os
import pathlib
import subprocess
import sys
import tempfile
import unittest

import corpus_run_1201 as cr


def dead_pid():
    p = subprocess.Popen([sys.executable, "-c", "pass"])
    p.wait()
    return p.pid


class LockTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.mkdtemp()
        self.slot = os.path.join(self.dir, "legacyconnector-server.lock")

    def tearDown(self):
        cr.HELD[:] = []
        for root, dirs, files in os.walk(self.dir, topdown=False):
            for f in files:
                os.remove(os.path.join(root, f))
            for d in dirs:
                os.rmdir(os.path.join(root, d))
        os.rmdir(self.dir)

    def hold(self, text):
        os.mkdir(self.slot)
        if text is not None:
            pathlib.Path(self.slot, "owner").write_text(text, encoding="utf-8")

    def test_dead_owner_is_reclaimed(self):
        self.hold("corpus_run_1201 pid %d in /x\n" % dead_pid())
        self.assertTrue(cr.stale_lock(self.slot))

    def test_live_owner_is_kept(self):
        self.hold("corpus_run_1201 pid %d in /x\n" % os.getpid())
        self.assertFalse(cr.stale_lock(self.slot))
        self.assertTrue(os.path.isdir(self.slot))

    def test_slot_without_owner_or_of_another_tool_is_kept(self):
        self.hold(None)
        self.assertFalse(cr.stale_lock(self.slot))
        pathlib.Path(self.slot, "owner").write_text("verify.sh pid %d\n" % dead_pid(), encoding="utf-8")
        self.assertFalse(cr.stale_lock(self.slot))
        self.assertTrue(os.path.isdir(self.slot))

    def test_take_lock_reclaims_a_dead_slot(self):
        self.hold("corpus_run_1201 pid %d in /x\n" % dead_pid())
        old = cr.LOCKS
        cr.LOCKS = [self.slot]
        try:
            self.assertEqual(self.slot, cr.take_lock())
            self.assertIn("pid %d " % os.getpid(), pathlib.Path(self.slot, "owner").read_text(encoding="utf-8"))
        finally:
            cr.LOCKS = old
            cr.release_lock()

    def test_a_process_that_ended_has_no_start(self):
        self.assertIsNotNone(cr._process_started(os.getpid()))
        self.assertIsNone(cr._process_started(dead_pid()))


if __name__ == "__main__":
    unittest.main()
