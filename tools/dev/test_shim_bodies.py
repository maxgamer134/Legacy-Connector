"""python tools/dev/test_shim_bodies.py: the listing, the source of a shim method and the list of reviewed members."""
import os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import shim_bodies

SOURCE = '''public class World {
    public long getSeed() {
        String brace = "}"; // }
        return 0;
    }

    public void play(String name, java.util.Map<String, Integer> volumes) {
        play(name);
    }

    public void play(String name) {
    }

    public abstract int height();
}
'''


class Listing(unittest.TestCase):
    def test_calls_constants_and_jump_targets(self):
        pool = [None, (10, 2, 3), (7, 4), (12, 5, 6), 'a', 'b', '(I)V']
        code = bytes([0x2a, 0x99, 0, 8, 0x10, 10, 0xb6, 0, 1, 0xb1])
        self.assertEqual(['  p0', '  if==0 L9', '  10', '  a.b()', 'L9:', '  return'], shim_bodies.listing(code, pool))

    def test_several_to_a_line(self):
        self.assertEqual(['  p0; return', 'L2:; p1'], shim_bodies.join(['  p0', '  return', 'L2:', '  p1']))


class Source(unittest.TestCase):
    def test_overloads_by_parameter_count(self):
        one = shim_bodies.source_methods(SOURCE, ['play'], 1)
        self.assertEqual(1, len(one))
        self.assertIn('play(String name) {', one[0])
        self.assertIn('play(name);', shim_bodies.source_methods(SOURCE, ['play'], 2)[0])

    def test_a_brace_in_a_string_does_not_end_the_body(self):
        self.assertTrue(shim_bodies.source_methods(SOURCE, ['getSeed'], 0)[0].rstrip().endswith('return 0;\n    }'))

    def test_without_a_body(self):
        self.assertEqual(['    public abstract int height();'], shim_bodies.source_methods(SOURCE, ['height'], 0))


    def test_an_annotation_on_the_same_line(self):
        for mark in ('@Override public', '@SideOnly(Side.CLIENT) @Override public'):
            text = 'class A {\n    %s int size(){return 3;}\n}\n' % mark
            self.assertEqual(['    %s int size(){return 3;}' % mark], shim_bodies.source_methods(text, ['size'], 0))


class Fake(shim_bodies.Game):
    """The class tree of a game without its jar: {class: superclass}"""
    def __init__(self, supers):
        self.classes = {c: (type('C', (), {'srg_super': s}), {}) for c, s in supers.items()}


class Versions(unittest.TestCase):
    def test_a_member_that_moved_to_the_superclass_or_with_its_class(self):
        game = Fake({'n/entity/EntityLiving': 'n/entity/EntityLivingBase', 'n/entity/EntityLivingBase': 'n/entity/Entity', 'n/entity/Entity': 'java/lang/Object'})
        self.assertEqual('n/entity/EntityLivingBase', shim_bodies.heir(game, 'n/src/EntityLiving', {'n/entity/EntityLivingBase': [], 'n/entity/Entity': []}))
        self.assertEqual('n/entity/EntityLiving', shim_bodies.heir(game, 'n/src/EntityLiving', {'n/entity/EntityLivingBase': [], 'n/entity/EntityLiving': []}))
        self.assertIsNone(shim_bodies.heir(game, 'n/src/EntityLiving', {'n/world/World': []}))

    def test_what_only_one_body_does(self):
        old, new = ['p0', 'if==0 L9', 'heal()', 'heal()', 'L9:', 'return'], ['p0', 'heal()', 'get isRemote', 'return']
        self.assertEqual(['heal()'], shim_bodies.only(old, new))
        self.assertEqual(['get isRemote'], shim_bodies.only(new, old))

    def test_forward_rows_by_name_or_id(self):
        self.assertTrue(any('1.4.7/member-manual.tsv' in r for r in shim_bodies.forward_rows('func_72809_s', 'isBlockNormalCube')))
        self.assertEqual([], shim_bodies.forward_rows('func_0_x', 'noSuchMember'))

    def test_the_shim_of_each_version(self):
        self.assertIn('class World', shim_bodies.shim_source('b1.7.3', 'net/minecraft/world/World'))
        self.assertIn('class World', shim_bodies.shim_source('1.12.2', 'net/minecraft/world/World'))


class Reviewed(unittest.TestCase):
    def read(self, text):
        with tempfile.TemporaryDirectory() as d:
            f = os.path.join(d, 'list.tsv')
            with open(f, 'w', encoding='utf-8') as o: o.write(text)
            return shim_bodies.reviewed(f, '1.7.10')

    def test_one_version_at_a_time(self):
        self.assertEqual({'World.getSeed/0': ('fixed', 'x')}, self.read('# note\n1.7.10\tWorld.getSeed/0\tfixed\tx\n1.12.2\tWorld.getSeed/0\tok\ty\n'))

    def test_a_line_needs_all_four(self):
        for bad in ('1.7.10\tWorld.getSeed/0\tok\n', '1.7.10\tWorld.getSeed\tok\tx\n', '1.7.10\tWorld.getSeed/0\tfine\tx\n'):
            with self.assertRaises(SystemExit): self.read(bad)

    def test_the_list_in_the_repository(self):
        lines = [tuple(l.split('\t')[:2]) for l in open(shim_bodies.REVIEWED, encoding='utf-8') if l.strip() and l[0] != '#']
        self.assertEqual(len(lines), len(set(lines)), 'a member is listed twice')
        self.assertEqual(len(lines), sum(len(shim_bodies.reviewed(shim_bodies.REVIEWED, v)) for v in shim_bodies.VERSIONS))


if __name__ == '__main__': unittest.main()
