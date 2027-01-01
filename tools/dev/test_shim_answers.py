"""python tools/dev/test_shim_answers.py: the list of cleared findings is readable and says why."""
import os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import shim_answers

LIST = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'shim-answers-cleared.tsv')


class Cleared(unittest.TestCase):
    def read(self, text):
        with tempfile.TemporaryDirectory() as d:
            f = os.path.join(d, 'list.tsv')
            with open(f, 'w', encoding='utf-8') as o: o.write(text)
            return shim_answers.cleared(f, '1.7.10')

    def test_one_version_at_a_time(self):
        self.assertEqual({'World.tick': 'the game ticks'}, self.read('# note\n\n1.7.10\tWorld.tick\tthe game ticks\n1.12.2\tWorld.flush\tthe game saves\n'))

    def test_a_line_needs_a_reason(self):
        for bad in ('1.7.10\tWorld.tick\n', '1.7.10\tWorld.tick\t \n', '1.8\tWorld.tick\tx\n', '1.7.10\ttick\tx\n'):
            with self.assertRaises(SystemExit): self.read(bad)

    def test_the_list_in_the_repository(self):
        lines = [l.split('\t')[:2] for l in open(LIST, encoding='utf-8') if l.strip() and l[0] != '#']
        self.assertEqual(len(lines), len({tuple(l) for l in lines}), 'a method is listed twice')
        self.assertEqual(len(lines), sum(len(shim_answers.cleared(LIST, v)) for v in ('1.7.10', '1.12.2')))


if __name__ == '__main__': unittest.main()
