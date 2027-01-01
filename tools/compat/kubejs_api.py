#!/usr/bin/env python3
"""The names scripts can call on KubeJS 2101 (Minecraft 1.21.1), and the names old-scripts.js adds for older scripts: the input of `kubejs_corpus.py answered`.

usage: kubejs_api.py <kubejs 2101 source tree> <minecraft sources jar> <out.json>

Names only, read from source text: a call counts as answered when its name exists on the event's class, the global's class, or (a member of anything else,
whose type a script does not tell) on any public class of KubeJS or Minecraft. It says what is there to call, not that the result is right; the client
scenarios kubejs-native-* check results.
"""
import json
import pathlib
import re
import sys
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
PRELUDE = HERE.parent.parent / "src/main/resources/legacyconnector/kubejs/old-scripts.js"
FIELD = re.compile(r"public [^=;(]*?([\w$]+)\s*[=;]")
RECORD = re.compile(r"record\s+\w+(?:<[^>]*>)?\s*\(([^{]*)\)")
WORDS = {"else", "throw", "*", "//", "/**", "if", "for", "while", "switch", "catch", "return", "new", "super", "this", "synchronized"}
# groups of KubeJS itself in any version: an event of another group belongs to an add-on
CORE = {"StartupEvents", "ServerEvents", "ClientEvents", "ItemEvents", "BlockEvents", "EntityEvents", "PlayerEvents", "LevelEvents", "NetworkEvents", "WorldgenEvents",
        "JEIEvents", "REIEvents", "RecipeViewerEvents", "ForgeEvents", "FabricEvents", "NativeEvents", "KeyBindEvents", "CommonAddedEvents"}

OLD_GLOBALS = {"BlockStatePredicate", "Stats", "FluidAmounts", "Notification", "SoundType", "BlockProperties", "InputItem", "OutputItem", "InputFluid", "DamageSource", "Painter", "NBT", "NBTIO",
               "Color", "Duration", "Direction", "Facing", "AABB", "Blockstate", "Platform", "KMath", "Registry", "RegistryInfo", "UUID", "UUIDUtils", "BlockPos", "ColorWrapper", "LevelBlock"}


def members(text):
    out = set()
    for line in text.splitlines():  # a declaration: at least a type and a name before the bracket
        head = line.partition("(")[0].split() if "(" in line and "=" not in line.partition("(")[0] else ()
        if len(head) > 1 and head[0] not in WORDS and re.fullmatch(r"[\w$]+", head[-1]) and head[-2] not in WORDS:
            out.add(head[-1])
        field = FIELD.match(line.strip()) if line.lstrip().startswith("public") else None
        if field:
            out.add(field.group(1))
    for r in RECORD.findall(text):
        out |= {p.split()[-1] for p in r.split(",") if p.split()}
    out = {n[4:] if n.startswith("kjs$") else n for n in out} - WORDS
    for n in list(out):
        m = re.match(r"(?:get|is|set)([A-Z])(\w*)$", n)
        if m:
            out.add(m.group(1).lower() + m.group(2))
    return out


def build(tree, jar):
    files = {p.stem: p.read_text(encoding="utf-8", errors="replace") for p in tree.rglob("*.java")}

    def whole(name, seen=()):
        text = files.get(name)
        if text is None or name in seen:
            return set()
        found = members(text)
        head = text[text.find("{") - 400 if text.find("{") > 400 else 0:text.find("{")]
        for up in re.findall(r"\b([A-Z]\w+)\b", re.sub(r"(?s)^.*?(extends|implements)", "", head) if re.search("extends|implements", head) else ""):
            found |= whole(up, tuple(seen) + (name,))
        return found

    events = {}
    for text in files.values():
        group = re.search(r'EventGroup\.of\("(\w+)"\)', text)
        if group:
            for name, cls in re.findall(r'GROUP\.\w+\("(\w+)",\s*\(\)\s*->\s*([\w.]+?)\.class', text):
                events[group.group(1) + "." + name] = sorted(whole(cls.split(".")[0]))
    plugin = files["BuiltinKubeJSPlugin"]
    bindings = {n: sorted(whole(c)) for n, c in re.findall(r'bindings\.add\("(\w+)",\s*(\w+)\.class\)', plugin)}
    names = {n: None for n in re.findall(r'bindings\.add\("(\w+)"', plugin)}
    anything = set()
    for name in files:
        anything |= members(files[name])
    for schema in tree.parent.parent.rglob("recipe_schema/*.json") if tree.name == "java" else tree.rglob("recipe_schema/*.json"):
        text = schema.read_text(encoding="utf-8")
        anything |= set(re.findall(r'"name":\s*"(\w+)"', text)) | set(re.findall(r'"(\w+)":\s*\{\s*"type"', text))
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if n.endswith(".java") and n.startswith(("net/minecraft/", "com/mojang/")):
                anything |= members(z.read(n).decode("utf-8", "replace"))
    js = PRELUDE.read_text(encoding="utf-8")
    added = set(re.findall(r"\b(\w+): (?:function|between|fluidType|drawn|hidden|remove|f\b|g\b|other|filter|shift|ctrl|alt|more|modify\b|viewer|plain|jei\.|to\(|none|tooltip|worldgen|files|command|loot|armorTiers)", js))
    added |= set(re.findall(r"(?:self|e|p|t|o)\.(\w+) = (?:function|build|modify|when|then)", js)) | set(re.findall(r"both\(o, '(\w+)'", js))
    listed = js[js.index("const old = {"):]
    groups, group, depth = {}, None, 0  # the object `own`: group: { event: ..., event: ... }
    for word in re.findall(r"'[^'\n]*'|\w+(?=:)|[{}()]", js[js.index("const own = {") + 12:js.index("LC.keys(lootEvents)")]):
        if word in "{(":
            depth += 1
        elif word in "})":
            depth -= 1
        elif word[0] != "'" and depth == 1:
            group = word
            groups[group] = []
        elif word[0] != "'" and depth == 2:
            groups[group].append(word)
    groups["ServerEvents"] += re.findall(r"^    (\w+LootTables): ", js, re.M)
    for g, const in (("JEIEvents", "jei"), ("REIEvents", "rei")):
        groups[g] = re.findall(r"\b(\w+):", re.search(r"const %s = \{(.*?)\n  \}" % const, js, re.S).group(1))
    dotted = re.findall(r"'([a-z_.]+)':", listed[:listed.index("const prefixes")]) + [w + s for w in ("world", "level") for s in (".load", ".unload", ".tick", ".explosion.pre", ".explosion.post")]
    return {"events": events, "bindings": bindings, "names": sorted(names), "anything": sorted(anything), "layer": sorted(added), "layer_events": groups, "layer_dotted": dotted,
            "layer_globals": sorted(set(re.findall(r"\bapi\.(\w+) =", js)) | set(re.findall(r"= api\.(\w+) =", js)))}


class Surface:
    def __init__(self, d):
        self.d = d
        self.any, self.added = set(d["anything"]), set(d["layer"])
        self.events, self.bindings, self.names = d["events"], d["bindings"], set(d["names"])
        self.globals = set(d["layer_globals"])

    def _dotted(self, e):
        return e in self.d["layer_dotted"] or e.startswith(("tags.", "server.datapack.tags.", "server.custom_command.", "player.data_from_")) or e.endswith((".tags", ".registry"))

    def addon(self, key):
        """An event of another mod's add-on, or a member of one: for that add-on's 1.21.1 build to answer."""
        if key.startswith("recipe:") or key.startswith("addon:"):
            return not key.startswith(("recipe:minecraft.", "recipe:kubejs."))
        if key[0].isupper() and "#" not in key and key.split(".")[0] not in self.names | self.globals | OLD_GLOBALS:
            return True  # a class another mod's add-on binds
        event = key[3:] if key.startswith("on:") else key.split("#")[0] if "#" in key else None
        if event is None or event == "?":
            return False
        if "." in event and event[0].isupper():
            return event.split(".")[0] not in CORE
        return key.startswith("on:") and not self._dotted(event) and event.split(".")[0] in ("ponder", "morejs", "lootjs", "ftbquests", "create", "entityjs", "almostunified")

    def native(self, key):
        if key.startswith("recipe:"):
            return True
        if key.startswith("on:"):
            return key[3:] in self.events or key[3:].startswith("NativeEvents.")
        if "#" in key:
            event, member = key.split("#", 1)
            return member in self.events[event] if event in self.events else event == "?" and member in self.any
        if key.startswith("."):
            return key[1:] in self.any
        name, _, member = key.partition(".")
        if name in self.bindings and self.bindings[name]:
            return member in self.bindings[name]
        return name in self.names or member in self.any and name not in self.globals

    def layer(self, key):
        if key.startswith("on:"):
            e = key[3:]
            g, _, n = e.partition(".")
            return n in self.d["layer_events"].get(g, ()) or not e[:1].isupper() and self._dotted(e) or e.startswith("ForgeEvents.onEvent")
        if "#" in key:
            event, member = key.split("#", 1)
            return member in self.added or not event[:1].isupper() and self._dotted(event) and member in self.any
        if key.startswith("."):
            return key[1:] in self.added
        name, _, member = key.partition(".")
        return name in self.globals and (member in self.added or member in self.any)


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    pathlib.Path(sys.argv[3]).write_text(json.dumps(build(pathlib.Path(sys.argv[1]), sys.argv[2])), encoding="utf-8")
