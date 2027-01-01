#!/usr/bin/env python3
"""An enum of an old version must be an enum in the layer too: mods put its constants in an EnumSet or EnumMap, switch over them, and call Enum.valueOf,
ordinal, compareTo or getDeclaringClass, which a class with a hand-written values() does not survive ("... not an enum" at EnumSet.noneOf). Constants can
still be added to an enum: LegacyEnums.add (EnumHelper) and LegacyEnums.create (Forge's create). Part of quick_check.py and ./gradlew check; no build.

  python tools/dev/check_former_enums.py                                   the check
  python tools/dev/check_former_enums.py --update <dir with client.txt files and forge universal jars> <host jar> ...
                                                                           writes former-enums.tsv again (needs the versions' files, see below)

It fails for a class that is not an enum although
  shim      the version's own class list (legacy/<version>/hierarchy.txt) says it was one,
  stand-in  tools/dev/former-enums.tsv lists the class as an enum of 1.13.2 to 1.20.1 and the forward tables point it at a class of the layer,
  values    it declares "static X[] values()" and ordinal() itself, as only a class that replaces an enum does.
ALLOWED names the exceptions with the reason. former-enums.tsv holds the enums of those versions that the host game no longer has as an enum under
that name: class, versions. For --update the files are named <version>-client.txt (Mojang's mappings; an enum has a $VALUES field) and
forge-<version>-*.jar."""
import sys; [s.reconfigure(encoding="utf-8", errors="replace") for s in (sys.stdout, sys.stderr) if hasattr(s, "reconfigure")]
import glob, os, re, struct, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = "loader/src/main/resources/legacyconnector/"
LIST = "tools/dev/former-enums.tsv"
SHIMS = {"1.4.7": "v1_7_10", "1.5.2": "v1_7_10", "1.6.4": "v1_7_10", "1.7.10": "v1_7_10", "1.8.9": "v1_12_2", "1.12.2": "v1_12_2", "b1.7.3": "vb1_7_3"}
STAGES = ["1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]
MIGRATE, FORGE = "org/kylebeep/legacyconnector/v1_20_1/migrate/", "legacyconnector/v1_20_1/"
SINGLETON = "an enum only to be a singleton (INSTANCE): mods use its methods, none of the enum's"
ALLOWED = {
    "legacyconnector/v1_20_1/net/minecraftforge/common/PlantType": "an enum in Forge 1.13.2 to 1.15.2 only, a class from Forge 1.16 on; rows give the older mods values, ordinal and name",
    "legacyconnector/v1_20_1/net/minecraftforge/common/capabilities/CapabilityManager": SINGLETON,
    "org/kylebeep/legacyconnector/v1_13_2/client/SettingOption1132": "the option buttons of 1.14 to 1.18 hold an Option1165, so it extends that class",
    "org/kylebeep/legacyconnector/v1_16_5/client/model/obj/OBJLoader1165": SINGLETON,
    "legacyconnector/v1_12_2/net/minecraftforge/fml/common/network/NetworkRegistry": SINGLETON,
    "legacyconnector/v1_12_2/net/minecraftforge/client/model/ModelLoader$DefaultTextureGetter": SINGLETON,
}


def lines(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as f: return [l.rstrip("\r\n") for l in f if l.strip() and l[0] != "#"]


def source_of(name, src="src/main/java"):
    path = os.path.join(ROOT, src, name.split("$")[0] + ".java")
    if not os.path.exists(path): return None
    with open(path, encoding="utf-8") as f: return re.sub(r'/\*.*?\*/|//[^\n]*', "", f.read(), flags=re.S)


def kind(name):
    """enum, class, interface, record, or None when the layer has no such class."""
    text = source_of(name)
    found = text and re.search(r"(?<![\w.@])(enum|class|interface|record)\s+" + re.escape(re.split(r"[/$]", name)[-1]) + r"\b", text)
    return found and found.group(1)


def shims():
    for version, shim in SHIMS.items():
        package = "legacyconnector/%s/" % shim
        for row in lines(RES + "legacy/%s/hierarchy.txt" % version):
            name, parent = row.split(" ")[:2]
            if parent == "java/lang/Enum" and kind(package + name) not in (None, "enum"): yield package + name, "was an enum in " + version


def renames(version):
    table = {}
    for file in ("mc-classes", "forge-classes"):
        path = RES + "forward/%s/%s.tsv" % (version, file)
        if os.path.exists(os.path.join(ROOT, path)):
            for row in lines(path):
                cells = row.split("\t")
                if len(cells) > 1: table[cells[0]] = cells[1]
    return table


def today(name, version, tables):
    """What the forward tables make of a class of that version."""
    for stage in STAGES[STAGES.index(version):]:
        for _ in range(4):
            outer, _, inner = name.partition("$")
            to = tables[stage].get(name) or (tables[stage].get(outer) and inner and tables[stage][outer] + "$" + inner)
            if not to or to == name: break
            name = to
    if "/" not in name: name = MIGRATE + name
    return FORGE + name if name.startswith("net/minecraftforge/") else name


def stand_ins():
    tables = {v: renames(v) for v in STAGES}
    for row in lines(LIST):
        name, versions = row.split("\t")
        for version in versions.split(","):
            to = today(name, version, tables)
            if to.startswith(("legacyconnector/", "org/kylebeep/")) and kind(to) not in (None, "enum"): yield to, "stands in for the enum %s of %s" % (name, version)


def hand_made():
    top = os.path.join(ROOT, "src/main/java")
    for path in glob.glob(top + "/**/*.java", recursive=True):
        with open(path, encoding="utf-8") as f: text = f.read()
        for m in re.finditer(r"static\s+(?:final\s+)?([\w.]+)\[\]\s+values\(\)", text):
            simple = m.group(1).split(".")[-1]
            made = [d for d in re.finditer(r"\bclass\s+(\w+)", text[:m.start()])]
            if made and made[-1].group(1) == simple and re.search(r"\bint\s+ordinal\(\)", text):
                yield os.path.relpath(path, top).replace("\\", "/")[:-5], "class %s has values() and ordinal() of its own" % simple


def check():
    bad = {}
    for found in (shims(), stand_ins(), hand_made()):
        for name, why in found:
            if name not in ALLOWED: bad.setdefault(name, why)
    return ["%s is not an enum: %s" % x for x in sorted(bad.items())]


def supers(data):
    """The class and super class names of a class file."""
    count, at, pool, i = struct.unpack(">H", data[8:10])[0], 10, {}, 1
    while i < count:
        tag = data[at]
        if tag == 1:
            size = struct.unpack(">H", data[at + 1:at + 3])[0]
            pool[i] = data[at + 3:at + 3 + size].decode("utf-8", "replace"); at += 3 + size
        elif tag in (7, 8, 16, 19, 20): pool[i] = struct.unpack(">H", data[at + 1:at + 3])[0]; at += 3
        elif tag == 15: at += 4
        elif tag in (5, 6): at += 9; i += 1
        else: at += 5
        i += 1
    _, this, parent = struct.unpack(">HHH", data[at:at + 6])
    return pool[pool[this]], pool[pool[parent]] if parent else None


def enums_of(jar, prefixes):
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if n.endswith(".class") and n.startswith(prefixes):
                name, parent = supers(z.read(n))
                if parent == "java/lang/Enum": yield name


def update(folder, hosts):
    was = {}
    for path in glob.glob(folder + "/*-client.txt"):
        version, current = os.path.basename(path)[:-len("-client.txt")], None
        with open(path, encoding="utf-8") as f:
            for l in f:
                if l[0] not in "# ": current = l.split(" -> ")[0].replace(".", "/")
                elif "$VALUES -> " in l: was.setdefault(current, set()).add(version)
    for path in glob.glob(folder + "/forge-*.jar"):
        for name in enums_of(path, ("net/minecraftforge/",)): was.setdefault(name, set()).add(os.path.basename(path).split("-")[1])
    now = {n for h in hosts for n in enums_of(h, ("net/minecraft/", "com/mojang/", "net/neoforged/"))}
    with open(os.path.join(ROOT, LIST), "w", encoding="utf-8", newline="\n") as f:
        f.write("# Enums of 1.13.2 to 1.20.1 (Minecraft from 1.14.4 on, and Forge) that the host has not as an enum of that name. Written by check_former_enums.py --update.\n")
        for name in sorted(set(was) - now): f.write("%s\t%s\n" % (name, ",".join(v for v in STAGES if v in was[name])))


if __name__ == "__main__":
    if sys.argv[1:2] == ["--update"]: update(sys.argv[2], sys.argv[3:])
    problems = check()
    for p in problems: print("former enum: " + p)
    if problems: sys.exit("make it an enum (constants are added with LegacyEnums.add or create), or give the reason in ALLOWED of tools/dev/check_former_enums.py")
    print("former enums: ok")
