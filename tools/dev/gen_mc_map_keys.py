#!/usr/bin/env python3
"""Writes loader/src/main/resources/legacyconnector/forward/1.20.1/mc-map-keys.tsv.gz: the key type of every Map field of the Minecraft 1.21.1 + NeoForge
classes (from the field's generic signature). A legacy mixin's @Shadow of such a field carries the 1.20.1 key type in its own signature; where the two differ
(LivingEntity.activeEffects: MobEffect -> Holder<MobEffect>, ModelBakery.topLevelModels: ResourceLocation -> ModelResourceLocation) the mixin reads the field
through a view keyed the old way (Mixin1201.wrapShadowMapViews, the converter is chosen by the pair of key types).

One line per field: owner TAB name TAB key type signature (as in the Signature attribute: Lnet/minecraft/core/Holder<Lnet/minecraft/world/effect/MobEffect;>;).

usage: gen_mc_map_keys.py <merged.jar> [out.tsv.gz]
"""
import gzip, struct, sys, zipfile

PREFIXES = ("net/minecraft/", "net/neoforged/neoforge/", "com/mojang/blaze3d/", "com/mojang/math/")
MAP_DESCS = ("Ljava/util/Map;",)


def parse(data):
    pos = 8
    n = struct.unpack_from(">H", data, pos)[0]; pos += 2
    utf = {}; cls = {}
    i = 1
    while i < n:
        t = data[pos]
        if t == 1:
            ln = struct.unpack_from(">H", data, pos + 1)[0]
            utf[i] = data[pos + 3:pos + 3 + ln].decode("utf-8", "replace"); pos += 3 + ln
        elif t == 7: cls[i] = struct.unpack_from(">H", data, pos + 1)[0]; pos += 3
        elif t in (3, 4, 9, 10, 11, 12, 17, 18): pos += 5
        elif t in (5, 6): pos += 9; i += 1
        elif t in (8, 16, 19, 20): pos += 3
        elif t == 15: pos += 4
        else: raise ValueError(t)
        i += 1
    pos += 6
    this = struct.unpack_from(">H", data, pos - 4)[0]
    nif = struct.unpack_from(">H", data, pos)[0]; pos += 2 + 2 * nif
    count = struct.unpack_from(">H", data, pos)[0]; pos += 2
    fields = []
    for _ in range(count):
        _, name, desc, nattr = struct.unpack_from(">HHHH", data, pos); pos += 8
        sig = None
        for _ in range(nattr):
            aname, ln = struct.unpack_from(">HI", data, pos)
            if utf.get(aname) == "Signature": sig = utf[struct.unpack_from(">H", data, pos + 6)[0]]
            pos += 6 + ln
        fields.append((utf[name], utf[desc], sig))
    return utf[cls[this]], fields


def first_type_argument(sig):
    """The first type argument of Ljava/util/Map<K;V;>;, as a signature."""
    lt = sig.find("<")
    if lt < 0: return None
    depth, start = 0, lt + 1
    for k in range(start, len(sig)):
        c = sig[k]
        if c == "<": depth += 1
        elif c == ">":
            if depth == 0: return None
            depth -= 1
        elif c == ";" and depth == 0:
            return sig[start:k + 1]
    return None


def main():
    src = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else "loader/src/main/resources/legacyconnector/forward/1.20.1/mc-map-keys.tsv.gz"
    lines = []
    with zipfile.ZipFile(src) as z:
        for nm in z.namelist():
            if not nm.endswith(".class") or not nm.startswith(PREFIXES): continue
            try: owner, fields = parse(z.read(nm))
            except Exception: continue
            for name, desc, sig in fields:
                if desc not in MAP_DESCS or not sig: continue
                key = first_type_argument(sig)
                if key: lines.append(owner + "\t" + name + "\t" + key)
    lines.sort()
    with gzip.open(out, "wt", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print(len(lines), "map fields ->", out)


if __name__ == "__main__":
    main()
