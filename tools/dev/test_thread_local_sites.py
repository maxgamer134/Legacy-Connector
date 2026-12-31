"""Coverage of ThreadLocalSites.java without game or mod dependencies."""
import csv, io, subprocess, tempfile, unittest
from pathlib import Path

TOOL = Path(__file__).with_name('ThreadLocalSites.java').resolve()


class ThreadLocalSitesTest(unittest.TestCase):
    def test_sites(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / 'Slots.java').write_text('''
import static java.lang.ThreadLocal.withInitial;
class Slots {
    ThreadLocal<World> fromFactory = withInitial(World::new);
    ThreadLocal<Boolean> flag = ThreadLocal.withInitial(() -> false);
    ThreadLocal<Object> left = new ThreadLocal<>(), right = left;
    ThreadLocal raw;
    java.lang.InheritableThreadLocal<Entity> inherited;
    AttributeKey<ThreadLocal<WeakReference<Packet>>> tracker;
    Object hidden = new ThreadLocal<World>();
    Object nested = new Object() { ThreadLocal<Registry> registry; };
    String text = "new ThreadLocal<World>()";
    // ThreadLocal<Server> commented;
    void call(ThreadLocal<Level> slot) {
        var local = new Local();
        store(new ThreadLocal<>());
        ThreadLocal<Resource> alias = source();
        use(ThreadLocal<Resource>::new);
        use(ThreadLocal::withInitial);
    }
}
''', encoding='utf8')
            (root / 'Local.java').write_text('''
class Other { Object unrelated = withInitial(0); }
class Base<T> extends java.lang.ThreadLocal<T> {}
class Local extends Base<Holder> {}
class Uses { Local extra; WorldLocal<Object[]> values; ThreadRegion<View> region; }
''', encoding='utf8')
            result = subprocess.run(['java', str(TOOL), '.'], cwd=root, check=True,
                                    stdout=subprocess.PIPE, encoding='utf8')
        rows = list(csv.DictReader(io.StringIO(result.stdout), delimiter='\t'))
        fields = {r['name']: r['risk'] for r in rows if r['kind'] == 'field'}
        self.assertEqual('scalar', fields.pop('flag'))
        self.assertEqual({'fromFactory', 'left', 'right', 'raw', 'inherited', 'tracker', 'registry', 'extra', 'values', 'region'}, set(fields))
        self.assertEqual({'candidate'}, set(fields.values()))
        self.assertEqual({'slot', 'alias'}, {r['name'] for r in rows if r['kind'] == 'binding'})
        created = [r for r in rows if r['kind'] == 'creation']
        self.assertEqual(8, len(created))
        self.assertEqual(1, sum(r['risk'] == 'scalar' for r in created))
        self.assertIn('Local', {r['name'] for r in created})


if __name__ == '__main__':
    unittest.main()
