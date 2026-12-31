"""Assembles the player file of an original 1.16.5 or 1.20.1 server from what that server saved itself (original_world.py, `player file` in a spec).

No player can join those servers from here, so this file is NOT written by the original game. Its stacks are: they are the bytes the server wrote for a
chest, moved unchanged. In both versions the bytecode of the chest (ContainerHelper.saveAllItems), of the player's Inventory.save and of
PlayerEnderChestContainer.createTag does the same for a stack: a new compound, "Slot" as a byte, then ItemStack.save into it. Only the slot differs:
armour is 100 to 103, the second hand 150, which is -106 as a byte. The other keys are the ones Entity.saveWithoutId (with Forge's CanUpdate and
ForgeData), LivingEntity, Player and ServerPlayer write, in their order and types, with a new player's values.

What mods keep about a player is assembled the same way, as the bytecode of Forge and of the mod writes it:
- "capabilities" in the plan: ForgeCaps, a compound with the mod's value under the capability's name (CapabilityDispatcher.serializeNBT). Here the value is
  one stack (ItemStack.save into a new compound, no slot). Without it there is no ForgeCaps: Forge writes it only when a mod gives players a capability.
- "beside": a compressed file of the mod's own beside the player's, with an ItemStackHandler ("Size", and "Items" with "Slot" as an int).
"""
import gzip
import io
import os
import struct

BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTES, STRING, LIST, COMPOUND, INTS, LONGS = range(1, 13)
NUMBERS = {BYTE: ">b", SHORT: ">h", INT: ">i", LONG: ">q", FLOAT: ">f", DOUBLE: ">d"}
ARRAYS = {BYTES: "b", INTS: "i", LONGS: "q"}


def read(data):
    """The root compound with every value's type: {name: (type, value)}, a list as (its elements' type, [values])."""
    stream = io.BytesIO(data)

    def number(fmt):
        return struct.unpack(fmt, stream.read(struct.calcsize(fmt)))[0]

    def payload(kind):
        if kind in NUMBERS:
            return number(NUMBERS[kind])
        if kind in ARRAYS:
            return [number(">" + ARRAYS[kind]) for _ in range(number(">i"))]
        if kind == STRING:
            return stream.read(number(">H"))  # the bytes as they are: Java's own form of UTF-8
        if kind == LIST:
            of = number(">b")
            return of, [payload(of) for _ in range(number(">i"))]
        if kind != COMPOUND:
            raise ValueError("NBT tag %d" % kind)
        out = {}
        while True:
            of = number(">b")
            if not of:
                return out
            name = stream.read(number(">H")).decode("utf-8", "surrogateescape")
            out[name] = (of, payload(of))

    kind = number(">b")
    stream.read(number(">H"))
    return payload(kind)


def write(root):
    out = io.BytesIO()

    def text(value):
        raw = value if isinstance(value, bytes) else value.encode("utf-8", "surrogateescape")
        out.write(struct.pack(">H", len(raw)) + raw)

    def payload(kind, value):
        if kind in NUMBERS:
            out.write(struct.pack(NUMBERS[kind], value))
        elif kind in ARRAYS:
            out.write(struct.pack(">i%d%s" % (len(value), ARRAYS[kind]), len(value), *value))
        elif kind == STRING:
            text(value)
        elif kind == LIST:
            of, values = value
            out.write(struct.pack(">bi", of, len(values)))
            for v in values:
                payload(of, v)
        else:
            for name, (of, v) in value.items():
                out.write(struct.pack(">b", of))
                text(name)
                payload(of, v)
            out.write(b"\0")

    out.write(struct.pack(">b", COMPOUND))
    text("")
    payload(COMPOUND, root)
    return out.getvalue()


def moved(stacks, places):
    """[chest slot, new slot] of each stack: the stack as the server wrote it, with the new slot."""
    return LIST, (COMPOUND, [dict(stack_in(stacks, old), Slot=(BYTE, new)) for old, new in places])


def stack_in(stacks, slot):
    stack = next((s for s in stacks if s["Slot"][1] == slot), None)
    if stack is None:
        raise SystemExit("original_world: the original server saved no stack in slot %d of the chest" % slot)
    return stack


def capabilities(stacks, plan):
    """ForgeCaps: {capability: chest slot} of the stack it holds."""
    return {name: (COMPOUND, {k: v for k, v in stack_in(stacks, slot).items() if k != "Slot"}) for name, slot in plan.items()}


def beside(stacks, plan):
    """The compound of a mod's own file: its storage, numbers, switches and notes."""
    items = [dict({"Slot": (INT, new)}, **{k: v for k, v in stack_in(stacks, old).items() if k != "Slot"}) for old, new in plan["slots"]]
    out = {plan["inventory"]: (COMPOUND, {"Items": (LIST, (COMPOUND, items)), "Size": (INT, plan["size"])})}
    out.update({k: (INT, v) for k, v in plan["ints"].items()})
    out.update({k: (BYTE, v) for k, v in plan["flags"].items()})
    out["tasks"] = LIST, (COMPOUND, [{"index": (INT, i), "todo": (STRING, text)} for i, text in enumerate(plan["tasks"])])
    return out


def flags(*names, on=()):
    return {name: (BYTE, int(name in on)) for name in names}


def player(stacks, plan, data_version):
    """The player's compound; `stacks` are the chest's as read() gives them."""
    old = data_version < 3000  # 1.16.5; the few keys that differ from 1.20.1
    recipes = ["is%s%s" % (book, what) for book in ("", "Furnace", "BlastingFurnace", "Smoker") for what in ("GuiOpen", "FilteringCraftable")]
    modifier = {"Amount": (DOUBLE, 4.0), "Operation": (INT, 0), "UUID": (INTS, [253635900, 1264207480, -1698898192, 305419896]), "Name": (STRING, "A bonus")}
    out = {
        # Entity.saveWithoutId
        "Pos": (LIST, (DOUBLE, plan["pos"])), "Motion": (LIST, (DOUBLE, [0.0, 0.0, 0.0])), "Rotation": (LIST, (FLOAT, [180.0, 20.0])),
        "FallDistance": (FLOAT, 0.0), "Fire": (SHORT, -20), "Air": (SHORT, 300), "OnGround": (BYTE, 1), "Invulnerable": (BYTE, 0), "PortalCooldown": (INT, 0),
        "UUID": (INTS, [1, 2, 3, 4]),  # the scene puts its own player's here and names the file after it
        "CanUpdate": (BYTE, 1), "ForgeData": (COMPOUND, {"lc_own": (INT, 3)}),
        **({"ForgeCaps": (COMPOUND, capabilities(stacks, plan["capabilities"]))} if "capabilities" in plan else {}),
        # LivingEntity
        "Health": (FLOAT, 20.0), "HurtTime": (SHORT, 0), "HurtByTimestamp": (INT, 0), "DeathTime": (SHORT, 0), "AbsorptionAmount": (FLOAT, 0.0),
        "Attributes": (LIST, (COMPOUND, [
            {"Name": (STRING, "minecraft:generic.max_health"), "Base": (DOUBLE, 20.0), "Modifiers": (LIST, (COMPOUND, [modifier]))},
            {"Name": (STRING, "minecraft:generic.movement_speed"), "Base": (DOUBLE, 0.10000000149011612)}])),
        "FallFlying": (BYTE, 0), "Brain": (COMPOUND, {"memories": (COMPOUND, {})}),
        # Player
        "DataVersion": (INT, data_version), "Inventory": moved(stacks, plan["inventory"]), "SelectedItemSlot": (INT, 0), "SleepTimer": (SHORT, 0),
        "XpP": (FLOAT, 0.0), "XpLevel": (INT, 7), "XpTotal": (INT, 0), "XpSeed": (INT, 0), "Score": (INT, 0),
        "foodLevel": (INT, 20), "foodTickTimer": (INT, 0), "foodSaturationLevel": (FLOAT, 5.0), "foodExhaustionLevel": (FLOAT, 0.0),
        "abilities": (COMPOUND, dict(flags("invulnerable", "flying", "mayfly", "instabuild", "mayBuild", on=("invulnerable", "mayfly", "instabuild", "mayBuild")),
                                     flySpeed=(FLOAT, 0.05), walkSpeed=(FLOAT, 0.1))),
        "EnderItems": moved(stacks, plan["ender"]),
        # ServerPlayer
        "playerGameType": (INT, 1), "seenCredits": (BYTE, 0),
        "recipeBook": (COMPOUND, dict(flags(*recipes), recipes=(LIST, (0, [])), toBeDisplayed=(LIST, (0, [])))),
        "Dimension": (STRING, "minecraft:overworld"),
    }
    if old:
        out["previousPlayerGameType"] = (INT, -1)  # 1.20.1 writes it only when there is one
    return out


def assemble(chunk, plan, path):
    """`chunk`: the bytes of the chunk with the chest, as the original server saved them; `path`: the player file to write (a mod's own file goes beside it).
    Returns the player's keys."""
    root = read(chunk)
    level = root["Level"][1] if "Level" in root else root
    tiles = (level.get("TileEntities") or level["block_entities"])[1][1]
    place = tuple(plan["chest"])
    chest = next((t for t in tiles if tuple(t[k][1] for k in "xyz") == place), None)
    if chest is None:
        raise SystemExit("original_world: the original server saved no chest at %s,%s,%s" % place)
    stacks = chest["Items"][1][1]
    made = player(stacks, plan, root["DataVersion"][1])
    with gzip.open(path, "wb") as f:
        f.write(write(made))
    if "beside" in plan:
        name, end = os.path.splitext(path)
        with gzip.open(name + plan["beside"]["suffix"] + end, "wb") as f:
            f.write(write(beside(stacks, plan["beside"])))
    return sorted(made)
