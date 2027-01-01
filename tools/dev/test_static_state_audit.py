"""python -m unittest tools/dev/test_static_state_audit.py: which clears count for a static collection whose entries hold a world."""
import os, sys, tempfile, unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import static_state_audit as audit

SOURCE = """package made;

public class Made {
    private record Waiting(World world, long at) {}

    private static final java.util.concurrent.ConcurrentHashMap<java.util.UUID, Waiting> WAITING = new java.util.concurrent.ConcurrentHashMap<>();

%s
    static void joined(java.util.UUID id) {
        WAITING.remove(id);
    }

    static void expire(long now) {
        WAITING.values().removeIf(w -> now - w.at > 100);
    }
}
"""


def lifecycle(extra, entry="World world"):
    with tempfile.TemporaryDirectory() as tmp:
        base = os.path.join(tmp, "src", "main", "java")
        os.makedirs(os.path.join(base, "made"))
        with open(os.path.join(base, "made", "Made.java"), "w", encoding="utf-8") as f:
            f.write((SOURCE % extra).replace("World world", entry))
        out = os.path.join(tmp, "out.tsv")
        with mock.patch.multiple(audit, ROOT=tmp, SRC_DIRS=[base], REVIEWED=os.path.join(tmp, "none.tsv")), mock.patch.object(sys, "argv", ["audit", "--out", out]), \
                mock.patch("builtins.print"):
            audit.main()
        with open(out, encoding="utf-8") as f:
            return {r.split("\t")[1]: r.split("\t")[4] for r in f.read().splitlines()[1:]}.get("WAITING")


class Consumed(unittest.TestCase):
    def test_entries_that_only_leave_one_by_one(self):
        self.assertEqual("consumed", lifecycle(""))

    def test_a_reset_at_the_end_of_the_world(self):
        self.assertEqual("cleared", lifecycle("    static {\n        WorldStateReset.onServerStopped(WAITING::clear);\n    }\n"))
        self.assertEqual("cleared", lifecycle("    static {\n        LevelReleases.onLevelUnload(l -> WAITING.values().removeIf(w -> w.world == l));\n    }\n"))

    def test_entries_that_hold_no_world(self):
        self.assertNotEqual("consumed", lifecycle("", "String name"))


LOCAL = """package made;

public class Made {
    private record Step(World world, int x) {}

    private static final %s WAITING = new %s;

%s}
"""

SET = "    static void enter(World w) {\n        WAITING.set(new Step(w, 1));\n    }\n"
SCOPED = ("    static void run(World w, Runnable body) {\n        Step before = WAITING.get();\n        WAITING.set(new Step(w, 1));\n        try {\n            body.run();\n"
          "        } finally {\n            if (before == null) WAITING.remove(); else WAITING.set(before);\n        }\n    }\n")


def local(body, typ="ThreadLocal<Step>", made="ThreadLocal<>()", reviewed=None):
    with tempfile.TemporaryDirectory() as tmp:
        base = os.path.join(tmp, "src", "main", "java")
        os.makedirs(os.path.join(base, "made"))
        with open(os.path.join(base, "made", "Made.java"), "w", encoding="utf-8") as f:
            f.write(LOCAL % (typ, made, body))
        hand = os.path.join(tmp, "hand.tsv")
        with open(hand, "w", encoding="utf-8") as f:
            f.write("Made\tWAITING\t%s\tlooked at\n" % reviewed if reviewed else "")
        out = os.path.join(tmp, "out.tsv")
        with mock.patch.multiple(audit, ROOT=tmp, SRC_DIRS=[base], REVIEWED=hand), mock.patch.object(sys, "argv", ["audit", "--out", out]), mock.patch("builtins.print"):
            audit.main()
        with open(out, encoding="utf-8") as f:
            return {r.split("\t")[1]: r.split("\t")[4] for r in f.read().splitlines()[1:]}.get("WAITING")


class ThreadKeeps(unittest.TestCase):
    def test_dollar_field_name_is_not_lost(self):
        match = audit.FIELD_RE.match('    private static final ThreadLocal<World> lc$world = new ThreadLocal<>();')
        self.assertEqual('lc$world', match[3])
        self.assertTrue(audit.thread_keeps('lc$world', 'ThreadLocal<World>', 'lc$world.set(world);'))

    RESET = "    static {\n        WorldStateReset.onServerStopped(WAITING::remove);\n    }\n"

    def test_a_value_only_its_own_thread_can_clear(self):
        self.assertEqual("thread-keeps", local(SET))
        self.assertEqual("thread-keeps", local(SET + self.RESET), "the hook clears the value of the thread it runs on")

    def test_a_value_taken_back_in_a_finally(self):
        self.assertNotEqual("thread-keeps", local(SCOPED))
        self.assertEqual("thread-keeps", local(SCOPED + SET), "one way in that is not")

    def test_reviewed_as_something_else_does_not_count(self):
        self.assertEqual("thread-keeps", local(SET, reviewed="fixed"))
        self.assertEqual("reviewed-thread", local(SET, reviewed="thread"))

    def test_a_world_local_is_dropped_for_every_thread(self):
        self.assertEqual("world-local", local(SET, "WorldLocal<Step>", "WorldLocal<>()"))


class SingletonFields(unittest.TestCase):
    def test_inventory_includes_non_singleton_nested_and_dollar_fields(self):
        path = os.path.join(audit.ROOT, 'src', 'main', 'java', 'made', 'Outer.java')
        fields = []
        list(audit.singleton_fields({path: '''@Mixin(value = Example.class, priority = 100) class Outer {
    static class Inner {
        @Unique private final ThreadLocal<Object[]> lc$slot = new ThreadLocal<>();
        private static final WorldLocal<World> VIEW = new WorldLocal<>();
        void save() {
            ThreadLocal<String> alias = new ThreadLocal<>();
            lc$slot.remove();
            VIEW.setIfCurrent(0, null);
        }
    }
}'''}, fields))
        self.assertEqual([('made.Outer.Inner', 'lc$slot', 'ThreadLocal<Object[]>', '3', 'remove'),
                          ('made.Outer.Inner', 'VIEW', 'WorldLocal<World>', '4', 'setIfCurrent')], fields)

    def test_a_clear_is_not_an_explicit_lifetime_decision_for_an_instance(self):
        row = ('made.Owner', 'level', 'World', 'level')
        self.assertTrue(audit.needs_review((*row, 'cleared', 'Owner:7 | singleton-owned')))
        self.assertFalse(audit.needs_review((*row, 'reviewed-fixed', 'Owner:7 | singleton-owned')))
        self.assertTrue(audit.needs_review((*row, 'thread-keeps', '')))

    def test_traverses_a_cross_file_root_and_nested_owner_but_not_locals(self):
        root = """package made;
import other.Controller;
class Root {
    static final Controller CLIENT = new Controller();
}
"""
        controller = """package other;
class Controller {
    final State state = new State();
    static class State {
        private World level, previous;
        void run() {
            final World temporary = null;
            /* final World commented = null; */
        }
    }
}
"""
        with tempfile.TemporaryDirectory() as tmp, mock.patch.object(audit, 'ROOT', tmp):
            base = os.path.join(tmp, 'src', 'main', 'java')
            texts = {os.path.join(base, 'made', 'Root.java'): root,
                     os.path.join(base, 'other', 'Controller.java'): controller,
                     os.path.join(base, 'made', 'Controller.java'): 'class Controller {\n World wrong;\n}'}
            found = {(owner, name) for _, _, owner, _, _, name in audit.singleton_fields(texts)}
        self.assertEqual({('other.Controller', 'state'), ('other.Controller.State', 'level'),
                          ('other.Controller.State', 'previous')}, found)


if __name__ == "__main__":
    unittest.main()
