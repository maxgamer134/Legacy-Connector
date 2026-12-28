"""Small class-file reader for the host-26 port tools: names, supertypes and members, no code."""
import struct
import zipfile

HOST = ('net/minecraft/', 'net/neoforged/neoforge/', 'com/mojang/blaze3d/', 'com/mojang/math/', 'com/mojang/realmsclient/')


def parse(b):
    n = struct.unpack('>H', b[8:10])[0]
    p, cp, i = 10, [None] * n, 1
    while i < n:
        t = b[p]
        if t == 1:
            size = struct.unpack('>H', b[p + 1:p + 3])[0]
            cp[i] = b[p + 3:p + 3 + size].decode('utf8', 'replace')
            p += 3 + size
        elif t in (7, 8, 16, 19, 20):
            cp[i] = struct.unpack('>H', b[p + 1:p + 3])[0]
            p += 3
        elif t in (5, 6):
            p += 9
            i += 1
        elif t == 15:
            p += 4
        else:
            p += 5
        i += 1
    access, this, sup, count = struct.unpack('>HHHH', b[p:p + 8])
    p += 8
    name = lambda k: cp[cp[k]] if k else None
    interfaces = [name(x) for x in struct.unpack('>%dH' % count, b[p:p + 2 * count])]
    p += 2 * count
    members = []
    for kind in 'fm':
        k = struct.unpack('>H', b[p:p + 2])[0]
        p += 2
        for _ in range(k):
            acc, nm, ds, at = struct.unpack('>HHHH', b[p:p + 8])
            p += 8
            members.append((kind, cp[nm], cp[ds], acc))
            for _ in range(at):
                p += 6 + struct.unpack('>I', b[p + 2:p + 6])[0]
    return dict(name=name(this), access=access, sup=name(sup), interfaces=interfaces, members=members)


def load(jars, prefixes=HOST):
    out = {}
    for jar in jars:
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if n.endswith('.class') and n.startswith(prefixes):
                    c = parse(z.read(n))
                    out[c['name']] = c
    return out
