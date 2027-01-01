#!/usr/bin/env python3
"""Writes src/main/resources/legacyconnector/v<version>/field-order.txt: the declared fields of every vanilla class in
declaration order (MCP names). The shim classes declare their fields in another order; FML's index-based reflection
(ReflectionHelper/ObfuscationReflectionHelper with a field index: Aether swaps EntityRenderer field #7, the item renderer) and,
in a table marked `# forge-order`, Class.getDeclaredFields itself (ReflectionCompat; SpeedsterHeroes reads
EntityLivingBase.getDeclaredFields()[49], isJumping) answer in this order.
One line per class: `net/minecraft/Class field0:K field1:Ks ...` (K the field's descriptor kind, s a static field).

With build/devtools/mcp/forge<V>-universal.jar present (tools/fetch_devtools.sh) the order is that of Forge's patched classes, the
classes the mods ran on: the vanilla client classes with Forge's binary class patches applied in memory (binpatches.pack.lzma:
LZMA, then pack200, then one GDiff per class; pack200 left the JDK in 14, so JDK 8's unpack200 is used: --jdk8 <home>,
$JAVA8_HOME or the Gradle toolchain folder). Only names and their order are written, nothing of the game's or Forge's code.

1.5.2 and 1.4.7 (mods of those versions, 1.2.5 ones too through the 1.2.5 -> 1.4.7 rename, count the fields of their own classes: 1.6
rewrote some, StringTranslate lost the translateTable RedPower reads as field 1): Forge's universal zip of those versions holds its patched
classes whole (build/devtools/mcp/forge147-universal.zip, forge152-universal.zip), laid over build/devtools/mojang/client-<version>.jar; the
names come from the loader's legacy/<version>/notch.txt (C and F lines: notch name to the MCP class and the SRG field id), the classes are
keyed by their 1.7.10 shim names through the forward layer's flat names and class renames.

1.2.5 (1.2.5 mods count the fields of 1.2.5's classes, which 1.3 to 1.4.7 rewrote: InventoryPlayer, RenderEngine, RenderGlobal,
EntityLiving, Minecraft's static instance as field 1...): Forge 1.2.5's client zip (build/devtools/mcp/forge125-client.zip, patched classes
whole) laid over build/devtools/mojang/client-1.2.5.jar, the classes and fields named through the loader's 1.2.5 -> 1.4.7 join table
(loader/build/generated/mappings125/.../notch-to-147.tsv: ./gradlew :loader:genMappings125 -Pmappings125) and then as 1.4.7's. A field
1.4.7 no longer has keeps the name mcc125$<owner>$<name> (a stand-in of its kind).

usage: tools/gen_field_order.py [1.2.5|1.4.7|1.5.2|1.6.4|1.7.10|1.12.2] [--jdk8 <home>]   (needs build/devtools/mcp/client<V>.jar or
       build/devtools/mojang/client-<version>.jar, srg<V>.zip, and mcp_stable-12-1.7.10.zip / mcp_stable-39-1.12.zip or the
       loader's generated fields.csv (./gradlew :loader:processResources): tools/fetch_devtools.sh)"""
import csv, glob, io, lzma, os, struct, subprocess, sys, tempfile, zipfile

args = [a for a in sys.argv[1:]]
jdk8 = None
if "--jdk8" in args:
    i = args.index("--jdk8")
    jdk8 = args[i + 1]
    del args[i:i + 2]
version = args[0] if args else "1.7.10"
# 1.6.4 takes its field names from 1.7.10's MCP list: the SRG ids carry over, and 1.6.4 mods run on the 1.7.10 shim. A field 1.7.10 has no
# name for keeps 1.6.4's (the facades of 1.6.4 and older mods' classes declare those: the static Block.stone, which 1.7 moved to Blocks)
V = {"1.2.5": ("125", "mcp_stable-12-1.7.10.zip"), "1.4.7": ("147", "mcp_stable-12-1.7.10.zip"), "1.5.2": ("152", "mcp_stable-12-1.7.10.zip"),
     "1.6.4": ("164", "mcp_stable-12-1.7.10.zip"), "1.7.10": ("1710", "mcp_stable-12-1.7.10.zip"),
     "1.12.2": ("1122", "mcp_stable-39-1.12.zip")}[version]

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
mcp = os.path.join(root, "build", "devtools", "mcp")
out = os.path.join(root, "src", "main", "resources", "legacyconnector", "v" + version.replace(".", "_"), "field-order.txt")


def first(*paths):
    return next((p for p in paths if os.path.exists(p)), paths[0])


classes, fields_srg = {}, {}
OLD = version in ("1.2.5", "1.4.7", "1.5.2")  # names from the loader's notch table, Forge's classes whole in its universal zip
NAMES_OF = "1.4.7" if version == "1.2.5" else version  # 1.2.5 names its classes and fields through 1.4.7's
legacy_res = os.path.join(root, "loader", "src", "main", "resources", "legacyconnector")
if OLD:
    with open(os.path.join(legacy_res, "legacy", NAMES_OF, "notch.txt"), encoding="utf-8") as f:
        for line in f:
            p = line.split()
            if len(p) >= 3 and p[0] == "C":
                classes[p[1]] = p[2]
            elif len(p) >= 4 and p[0] == "F":
                fields_srg[(p[1], p[2])] = p[3]
    if version == "1.2.5":
        # the 1.2.5 -> 1.4.7 join table: C c <1.2.5> <1.4.7>, F c <owner> <name> <desc> <1.4.7 owner> <1.4.7 name> <desc>
        join = os.path.join(root, "loader", "build", "generated", "mappings125", "legacyconnector", "mappings", "1.2.5", "notch-to-147.tsv")
        c147, f147 = classes, fields_srg
        classes, fields_srg = {}, {}
        with open(join, encoding="utf-8") as f:
            for line in f:
                p = line.rstrip("\n").split("\t")
                if p[0] == "C" and p[1] == "c" and p[3] in c147:
                    classes[p[2]] = c147[p[3]]
                elif p[0] == "F" and p[1] == "c" and len(p) >= 7 and (p[5], p[6]) in f147:
                    fields_srg[(p[2], p[3])] = f147[(p[5], p[6])]
else:
    with zipfile.ZipFile(os.path.join(mcp, "srg" + V[0] + ".zip")) as z:
        if version in ("1.6.4", "1.7.10"):
            for line in z.read("joined.srg").decode().splitlines():
                p = line.split()
                if p[0] == "CL:":
                    classes[p[1]] = p[2]
                elif p[0] == "FD:":
                    obf_owner, obf_name = p[1].rsplit("/", 1)
                    fields_srg[(obf_owner, obf_name)] = p[2].rsplit("/", 1)[1]
        else:  # tsrg: "obf deobf" class lines, then tab-indented "obf srg" fields and "obf desc srg" methods
            owner = None
            for line in z.read("config/joined.tsrg").decode().splitlines():
                p = line.split()
                if not line.startswith("	"):
                    owner = p[0]
                    classes[p[0]] = p[1]
                elif len(p) == 2:
                    fields_srg[(owner, p[0])] = p[1]
mcp_zip = os.path.join(mcp, V[1])
if os.path.exists(mcp_zip):
    with zipfile.ZipFile(mcp_zip) as z:
        fields_csv = z.read("fields.csv").decode()
else:
    fields_csv = open(os.path.join(root, "loader", "build", "generated", "mappings", "legacyconnector", "mappings",
                                   "1.7.10" if version in ("1.2.5", "1.4.7", "1.5.2", "1.6.4") else version,
                                   "fields.csv"), encoding="utf-8").read()
names = {r["searge"]: r["name"] for r in csv.DictReader(io.StringIO(fields_csv))}
if OLD or version == "1.6.4":
    # a field 1.7.10 no longer has keeps the name of its own version (StringTranslate.translateTable): the loader's
    # legacy/<version>/fields.txt, "srg owner name descriptor static"; 1.7.10's name wins, the shim declares those
    with open(os.path.join(legacy_res, "legacy", NAMES_OF, "fields.txt"), encoding="utf-8") as f:
        for line in f:
            p = line.split()
            if len(p) >= 3 and p[0].startswith("field_"):
                names.setdefault(p[0], p[2])


def u2(b, p):
    return struct.unpack(">H", b[p:p + 2])[0]


def u4(b, p):
    return struct.unpack(">I", b[p:p + 4])[0]


def field_names(data):
    """(name, descriptor, access) of the fields of a class file, in declaration order."""
    pos, pool = 10, [None]
    count = struct.unpack(">H", data[8:10])[0]
    i = 1
    while i < count:
        tag = data[pos]
        if tag == 1:
            n = struct.unpack(">H", data[pos + 1:pos + 3])[0]
            pool.append(data[pos + 3:pos + 3 + n].decode("utf-8", "replace"))
            pos += 3 + n
        else:
            pool.append(None)
            pos += {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 18: 5}[tag]
            if tag in (5, 6):
                pool.append(None)
                i += 1
        i += 1
    pos += 6
    pos += 2 + 2 * struct.unpack(">H", data[pos:pos + 2])[0]   # interfaces
    out = []
    pos += 2
    for _ in range(struct.unpack(">H", data[pos - 2:pos])[0]):
        access, name_index, desc_index = struct.unpack(">HHH", data[pos:pos + 6])
        out.append((pool[name_index], pool[desc_index], access))
        pos += 8
        for _ in range(struct.unpack(">H", data[pos - 2:pos])[0]):
            pos += 6 + struct.unpack(">I", data[pos + 2:pos + 6])[0]
    return out


def gdiff(source, patch):
    """Applies a GDiff (version 4) patch, the format of Forge's binary class patches."""
    if patch[:5] != b"\xd1\xff\xd1\xff\x04":
        raise ValueError("not a GDiff patch")
    res, p = io.BytesIO(), 5
    while True:
        op = patch[p]
        p += 1
        if op == 0:
            return res.getvalue()
        if op <= 246:
            res.write(patch[p:p + op]); p += op
        elif op == 247:
            n = u2(patch, p); p += 2; res.write(patch[p:p + n]); p += n
        elif op == 248:
            n = u4(patch, p); p += 4; res.write(patch[p:p + n]); p += n
        else:
            if op == 249: off, n, p = u2(patch, p), patch[p + 2], p + 3
            elif op == 250: off, n, p = u2(patch, p), u2(patch, p + 2), p + 4
            elif op == 251: off, n, p = u2(patch, p), u4(patch, p + 2), p + 6
            elif op == 252: off, n, p = u4(patch, p), patch[p + 4], p + 5
            elif op == 253: off, n, p = u4(patch, p), u2(patch, p + 4), p + 6
            elif op == 254: off, n, p = u4(patch, p), u4(patch, p + 4), p + 8
            else: off, n, p = struct.unpack(">q", patch[p:p + 8])[0], u4(patch, p + 8), p + 12
            res.write(source[off:off + n])


def read_utf(b, p):
    n = u2(b, p)
    return b[p + 2:p + 2 + n].decode("utf-8"), p + 2 + n


def forge_patches(universal):
    """{obfuscated class name: GDiff bytes} of Forge's client-side class patches (classes Forge adds whole are not game classes)."""
    if not jdk_unpack200():
        sys.exit("Forge's patches need JDK 8's unpack200: pass --jdk8 <home> or set JAVA8_HOME")
    raw = lzma.decompress(zipfile.ZipFile(universal).read("binpatches.pack.lzma"), format=lzma.FORMAT_ALONE)
    patches = {}
    with tempfile.TemporaryDirectory() as tmp:
        pack, jar = os.path.join(tmp, "p.pack"), os.path.join(tmp, "p.jar")
        with open(pack, "wb") as f:
            f.write(raw)
        subprocess.run([jdk_unpack200(), pack, jar], check=True)
        with zipfile.ZipFile(jar) as z:
            for entry in z.namelist():
                if not entry.startswith("binpatch/client/") or not entry.endswith(".binpatch"):
                    continue
                b = z.read(entry)
                _, p = read_utf(b, 0)          # deobfuscated name
                source, p = read_utf(b, p)     # obfuscated name the patch applies to
                _, p = read_utf(b, p)          # target name
                exists = b[p] != 0
                p += 1
                if exists:
                    p += 4                     # checksum of the unpatched class
                n = u4(b, p)
                if exists:
                    patches[source.replace(".", "/")] = b[p + 4:p + 4 + n]
    return patches


def jdk_unpack200():
    home = jdk8 or os.environ.get("JAVA8_HOME")
    homes = [home] if home else sorted(glob.glob(os.path.join(os.path.expanduser("~"), ".gradle", "jdks", "*-8-*")))
    for h in homes:
        for exe in ("unpack200.exe", "unpack200"):
            path = os.path.join(h, "bin", exe)
            if os.path.exists(path):
                return path
    return None


universal = os.path.join(mcp, "forge" + V[0] + ("-client.zip" if version == "1.2.5" else "-universal.zip" if OLD else "-universal.jar"))
whole = {}  # 1.5.2/1.4.7: Forge's patched game classes as they are in its universal zip (notch name -> class file)
if OLD and os.path.exists(universal):
    with zipfile.ZipFile(universal) as z:
        for entry in z.namelist():
            if entry.endswith(".class") and entry[:-6] in classes:
                whole[entry[:-6]] = z.read(entry)
    patches = {}
else:
    patches = forge_patches(universal) if os.path.exists(universal) else None
if patches is None:
    print("no", universal, "- writing vanilla order (tools/fetch_devtools.sh fetches Forge)")

# 1.6.4's classes are keyed by the 1.7.10 shim class they run on: the forward layer's class renames (Icon -> IIcon, ...)
# (1.5.2 and 1.4.7: the tables of LegacyVersion.forwardTableIds, later wins; 1.4.7's flat net/minecraft/src names first become 1.5.2's)
renames, flat = {}, {}


def read_tsv(path, into):
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            for line in f:
                p = line.rstrip("\n").split("\t")
                if len(p) >= 2 and not line.startswith("#"):
                    into[p[0]] = p[1].strip()


for table in {"1.6.4": ["1.6.4"], "1.5.2": ["1.6.4", "1.5.2"], "1.4.7": ["1.6.4", "1.5.2", "1.4.7"]}.get(NAMES_OF, []):
    read_tsv(os.path.join(legacy_res, "forward", table, "class-renames.tsv"), renames)
if NAMES_OF == "1.4.7":
    read_tsv(os.path.join(legacy_res, "forward", "1.4.7", "flat-names.tsv"), flat)


def renamed(name):
    if name.startswith("net/minecraft/src/"):
        outer, _, inner = name.partition("$")
        if outer in flat:
            name = flat[outer] + ("$" + inner if inner else "")
    if name in renames:
        return renames[name]
    outer, _, inner = name.partition("$")
    return renames[outer] + "$" + inner if inner and outer in renames else name


lines = []
with zipfile.ZipFile(first(os.path.join(mcp, "client" + V[0] + ".jar"),
                           os.path.join(root, "build", "devtools", "mojang", "client-" + version + ".jar"))) as z:
    for entry in z.namelist():
        if not entry.endswith(".class"):
            continue
        obf = entry[:-6]
        deobf = classes.get(obf, obf)
        if not deobf.startswith("net/minecraft/"):
            continue
        data = whole.get(obf) or z.read(entry)
        if patches and obf in patches:
            data = gdiff(data, patches[obf])
        # name:K, K the type's first descriptor letter ('[' as L), with s appended for a static field: the shim stands in for a field it
        # lacks with a field of that kind (LegacyFieldOrder)
        def field_name(f):
            srg = fields_srg.get((obf, f))
            if srg is None and version == "1.2.5" and len(f) <= 3:  # longer: a field Forge added, never obfuscated
                return "mcc125$%s$%s" % (deobf.rsplit("/", 1)[-1], f)  # gone by 1.4.7: a stand-in of its kind keeps the slot
            return names.get(srg or f, srg or f)
        order = ["%s:%s%s" % (field_name(f), "L" if d[0] == "[" else d[0], "s" if a & 0x0008 else "") for f, d, a in field_names(data)]
        # 1.2.5 had four player controllers where one is left; a mod that counts the fields of the one for servers must find that one's
        if renamed(deobf).endswith("/PlayerControllerMP") and not deobf.endswith("/PlayerControllerMP"):
            continue
        if order:
            lines.append(renamed(deobf) + " " + " ".join(order))
os.makedirs(os.path.dirname(out), exist_ok=True)
with open(out, "w", newline="\n") as f:
    if patches is not None:
        f.write("# forge-order: Forge %s's patched classes (tools/gen_field_order.py)\n" % version)
    f.write("\n".join(sorted(lines)) + "\n")
print(f"{len(lines)} classes -> {out}" + (f" ({len(whole) if OLD else len(patches)} Forge {'classes' if OLD else 'patches'})"
                                         if patches is not None else ""))
