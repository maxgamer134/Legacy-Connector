#!/usr/bin/env python3
"""real_forge_delta.py on made-up classes (no game files): what counts as short of the real API and how it is ranked."""
import unittest

import real_forge_delta as d


def cls(super_='java/lang/Object', fields=None, methods=None, ifaces=(), access=1, refs=()):
    return {'access': access, 'super': super_, 'ifaces': list(ifaces), 'fields': fields or {}, 'methods': methods or {}, 'refs': list(refs)}


class Compare(unittest.TestCase):
    def test_short_members(self):
        real = {
            'net/minecraft/A': cls(fields={('name', 'I'): (1, None), ('LIMIT', 'I'): (9, 5), ('x', 'I'): (1, None)},
                                   methods={('a', '()V'): 1, ('b', '(I)V'): 1, ('c', '()V'): 1, ('hidden', '()V'): 2, ('toString', '()Ljava/lang/String;'): 1}),
            'net/minecraft/Gone': cls(),
        }
        layer = {
            'net/minecraft/Base': cls(methods={('a', '()V'): 1}),
            'net/minecraft/A': cls('net/minecraft/Base', fields={('LIMIT', 'I'): (9, 6)},
                                   methods={('b', '()V'): 1, ('c', '()V'): 9, ('mcc$get$x', '()I'): 1, ('mcc$get$name', '(Lnet/minecraft/A;)I'): 9}),
        }
        short = {(s, c, n) for s, c, _, n, _, _ in d.compare(real, layer, '1.7.10')}
        self.assertEqual({('class', 'net/minecraft/Gone', ''), ('signature', 'net/minecraft/A', 'b'), ('static', 'net/minecraft/A', 'c'),
                          ('constant', 'net/minecraft/A', 'LIMIT'), ('static', 'net/minecraft/A', 'x')}, short)

    def test_events_nobody_posts(self):
        root = d.EVENT_ROOTS[1]
        real = {root: cls(), 'net/minecraftforge/E': cls(root), 'net/minecraftforge/E2': cls('net/minecraftforge/E'),
                'net/minecraft/Site': cls(refs=[('M', 'net/minecraftforge/E', '<init>', '()V')]),
                # a subclass's super() is no construction
                'net/minecraftforge/E3': cls('net/minecraftforge/E2', refs=[('M', 'net/minecraftforge/E2', '<init>', '()V')])}
        self.assertEqual([('unposted', 'net/minecraftforge/E', '', '', '', '0 jars subscribe')], d.unposted(real, set(), {}))
        self.assertEqual([], d.unposted(real, {'net/minecraftforge/E'}, {}))

    def test_used_first_and_internals_by_class(self):
        rows = [('member', 'net/minecraft/A', 'M', 'rare', '()V', ''), ('member', 'net/minecraft/A', 'M', 'used', '()V', ''),
                ('class', 'cpw/mods/fml/common/asm/T', '', '', '', '')]
        ranked = d.rank(rows, {('net/minecraft/A', 'used', '()V'): {'m.jar'}}, {})
        self.assertEqual(['used', 'reachable', 'internal'], [r[0] for r in ranked])
        self.assertEqual('used()V', ranked[0][4])
        self.assertEqual({'member': 2, 'used': 1}, d.counts(ranked))


if __name__ == '__main__':
    unittest.main()
