// The other item data old mods keep in a stack's tag (name, lore, colour, books, repair cost, unbreakable, attribute modifiers, potion effects,
// heads, fireworks, what a placed block or entity gets, map icons) between a legacy mod's tag and the game: the mod writes it, the game reads and changes it (its own anvil renames), the mod writes
// another key, the server saves and loads, the mod reads and removes it. No mod needed; enchantments have their own script (enchantments-round.js).
//   rm -rf run-subtest/world; LIBS=lib tools/dev/run-server-script.sh item-data-round 200 100   (first run: the round, stacks go in chests)
//   LIBS=lib tools/dev/run-server-script.sh item-data-round 200 100                             (second run, same world: read back, then removed)
// Every line is "OK ..." or "BAD ...".
var S7 = "legacyconnector.v1_7_10.net.minecraft.", S12 = "legacyconnector.v1_12_2.net.minecraft.", X12 = "org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122";
var DC = T("net.minecraft.core.component.DataComponents"), TP = T("net.minecraft.nbt.TagParser");
var AT = {"1.7.10": bp(4, 200, 6), "1.12.2": bp(8, 200, 6)};
var MOD = "{UUIDMost:1L,UUIDLeast:2L,Name:\"Weapon modifier\",Amount:5.0d,Operation:0,AttributeName:\"generic.attackDamage\"}";
// a whole profile: the game looks one with only a name up online
var HEAD = "{SkullOwner:{Id:\"00000000-0000-0001-0000-000000000002\",Name:\"Someone\",Properties:{textures:[{Value:\"e30=\"}]}}}";
var SIGN = "{BlockEntityTag:{Text1:'{\"text\":\"one\"}'}}", SPAWNER = "{BlockEntityTag:{SpawnData:{id:\"minecraft:zombie_pigman\"}}}";
var out = "";
function check(what, got, want) { out += (String(got) === String(want) ? "OK " : "BAD ") + what + ": " + got + (String(got) === String(want) ? "" : ", expected " + want) + "\n"; }
var V = {
  "1.7.10": {
    make: function (item, damage) { return new (T(S7 + "item.ItemStack"))(T(S7 + "init.Items")[item], 1, damage); },
    wrap: function (m) { return T(S7 + "item.ItemStack").mcc$wrap(m); },
    modern: function (l) { return l.mcc$modern(); },
    setTag: function (l, snbt) { l.setTagCompound(new (T(S7 + "nbt.NBTTagCompound"))(TP.parseTag(snbt))); },
    tag: function (l) { var t = l.getTagCompound(); return t === null ? "null" : t.mcc$modern(); },
    flush: function () {},
    damage: function (l) { return l.getItemDamage(); },
    // item, damage, the mod's tag, what the game must hold
    rows: [
      ["diamond_sword", 5, "{Unbreakable:1b,RepairCost:3,AttributeModifiers:[" + MOD + "],display:{Name:\"\u00a7cBlade\",Lore:[\"one\",\"two\"]}}", function (m) {
        return [m.getHoverName().getString(), m.get(DC.LORE).lines().size(), m.get(DC.REPAIR_COST), m.has(DC.UNBREAKABLE), m.get(DC.ATTRIBUTE_MODIFIERS).modifiers().size(), m.getDamageValue()].join(" ");
      }, "\u00a7cBlade 2 3 true 2 5"],
      ["leather_chestplate", 0, "{display:{color:1122867}}", function (m) { return m.get(DC.DYED_COLOR).rgb(); }, "1122867"],
      ["written_book", 0, "{title:\"T\",author:\"A\",pages:[\"p1\",\"p2\"]}", function (m) {
        var b = m.get(DC.WRITTEN_BOOK_CONTENT); return [b.title().raw(), b.author(), b.pages().size(), b.pages().get(1).raw().getString()].join(" ");
      }, "T A 2 p2"],
      ["writable_book", 0, "{pages:[\"q1\"]}", function (m) { return m.get(DC.WRITABLE_BOOK_CONTENT).pages().get(0).raw(); }, "q1"],
      ["potionitem", 0, "{CustomPotionEffects:[{Id:1b,Amplifier:2b,Duration:300,Ambient:0b}]}", function (m) {
        var e = m.get(DC.POTION_CONTENTS).customEffects().get(0); return e.getEffect().unwrapKey().get().location() + " " + e.getAmplifier() + " " + e.getDuration();
      }, "minecraft:speed 2 300"],
      ["skull", 3, HEAD, function (m) { return m.get(DC.PROFILE).name().get(); }, "Someone"],
      ["fireworks", 0, "{Fireworks:{Flight:2b,Explosions:[{Type:1b,Colors:[I;255]}]}}", function (m) {
        var f = m.get(DC.FIREWORKS); return f.flightDuration() + " " + f.explosions().size();
      }, "2 1"]
    ]
  },
  "1.12.2": {
    make: function (item, damage) { return new (T(S12 + "item.ItemStack"))(/^(CHEST|MOB_SPAWNER)$/.test(item) ? T(S12 + "item.Item").getItemFromBlock(T(S12 + "init.Blocks")[item]) : T(S12 + "init.Items")[item], 1, damage); },
    wrap: function (m) { return T(X12).view(m); },
    modern: function (l) { return T(X12).toModern(l); },
    setTag: function (l, snbt) { l.setTagCompound(new (T(S12 + "nbt.NBTTagCompound"))(TP.parseTag(snbt))); },
    tag: function (l) { var t = l.getTagCompound(); return t === null ? "null" : t.mcc$modern(); },
    flush: function (l) { l.mcc$commit(); },
    damage: function (l) { return l.getItemDamage(); },
    rows: [
      ["DIAMOND_SWORD", 5, "{Unbreakable:1b,HideFlags:6,RepairCost:3,AttributeModifiers:[" + MOD + "],display:{Name:\"\u00a7cBlade\",LocName:\"a.b\",Lore:[\"one\",\"two\"]}}", function (m) {
        return [m.getHoverName().getString(), m.get(DC.LORE).lines().size(), m.get(DC.REPAIR_COST), m.get(DC.UNBREAKABLE).showInTooltip(), m.get(DC.ATTRIBUTE_MODIFIERS).modifiers().size(), m.getDamageValue()].join(" ");
      }, "Blade 2 3 false 1 5"],
      ["DIAMOND_PICKAXE", 0, "{CanDestroy:[\"minecraft:stone\"],CanPlaceOn:[\"minecraft:dirt\"]}", function (m) { return m.has(DC.CAN_BREAK) + " " + m.has(DC.CAN_PLACE_ON); }, "true true"],
      ["LEATHER_CHESTPLATE", 0, "{display:{color:1122867}}", function (m) { return m.get(DC.DYED_COLOR).rgb(); }, "1122867"],
      ["WRITABLE_BOOK", 0, "{pages:[\"q1\"]}", function (m) { return m.get(DC.WRITABLE_BOOK_CONTENT).pages().get(0).raw(); }, "q1"],
      ["POTIONITEM", 0, "{Potion:\"minecraft:long_swiftness\",CustomPotionColor:255,CustomPotionEffects:[{Id:19b,Amplifier:1b,Duration:40,Ambient:0b,ShowParticles:1b}]}", function (m) {
        var p = m.get(DC.POTION_CONTENTS); return p.potion().get().unwrapKey().get().location() + " " + p.customColor().get() + " " + p.customEffects().size();
      }, "minecraft:long_swiftness 255 1"],
      ["SKULL", 3, HEAD, function (m) { return m.get(DC.PROFILE).name().get(); }, "Someone"],
      ["FIREWORKS", 0, "{Fireworks:{Flight:2b,Explosions:[{Type:1b,Colors:[I;255]}]}}", function (m) {
        var f = m.get(DC.FIREWORKS); return f.flightDuration() + " " + f.explosions().size();
      }, "2 1"],
      ["CHEST", 0, "{BlockEntityTag:{Items:[{Slot:2b,id:\"minecraft:diamond\",Count:3b,Damage:0s}]}}", function (m) { return m.get(DC.CONTAINER).getStackInSlot(2).toString(); }, "3 minecraft:diamond"],
      ["SHIELD", 0, "{BlockEntityTag:{Base:14,Patterns:[{Pattern:\"cr\",Color:1}]}}", function (m) {
        return m.get(DC.BASE_COLOR) + " " + m.get(DC.BANNER_PATTERNS).layers().get(0).pattern().unwrapKey().get().location() + " " + m.get(DC.BANNER_PATTERNS).layers().get(0).color();
      }, "orange minecraft:cross red"],
      ["CHEST", 0, "{BlockEntityTag:{LootTable:\"minecraft:chests/simple_dungeon\",LootTableSeed:5L}}", function (m) {
        return m.get(DC.CONTAINER_LOOT).lootTable().location() + " " + m.get(DC.CONTAINER_LOOT).seed();
      }, "minecraft:chests/simple_dungeon 5"],
      ["SIGN", 0, SIGN, function (m) { return m.get(DC.BLOCK_ENTITY_DATA).copyTag().getCompound("front_text").getList("messages", 8).getString(0); }, "\"one\""],
      ["MOB_SPAWNER", 0, SPAWNER, function (m) { return m.get(DC.BLOCK_ENTITY_DATA).copyTag().getCompound("SpawnData").getCompound("entity").getString("id"); }, "minecraft:zombified_piglin"],
      ["ARMOR_STAND", 0, "{EntityTag:{Small:1b}}", function (m) { return m.get(DC.ENTITY_DATA).copyTag(); }, "{Small:1b,id:\"minecraft:armor_stand\"}"],
      ["FILLED_MAP", 3, "{Decorations:[{type:8b,id:\"+\",x:10.0d,z:-20.0d,rot:180.0d}],display:{MapColor:5393476}}", function (m) {
        return m.get(DC.MAP_DECORATIONS).decorations().get("+").type().unwrapKey().get().location() + " " + m.get(DC.MAP_COLOR).rgb();
      }, "minecraft:mansion 5393476"]
    ]
  }
};
/** The same data, whatever the order of the keys. */
function same(what, l, v, snbt) { var want = TP.parseTag(snbt), got = v.tag(l); check(what, want.equals(got) ? "same" : got, "same"); }
function rename(sp, stack, name) {
  var menu = new (T("net.minecraft.world.inventory.AnvilMenu"))(1, sp.getInventory());
  menu.getSlot(0).set(stack);
  menu.setItemName(name);
  menu.createResult();
  return menu.getSlot(2).getItem().copy();
}
function round(version) {
  var v = V[version], sp = realPlayer("data" + version.replace(/\./g, "")), level = server.overworld();
  sp.getAbilities().instabuild = true;
  level.setBlockAndUpdate(AT[version], T("net.minecraft.world.level.block.Blocks").CHEST.defaultBlockState());
  var be = level.getBlockEntity(AT[version]);
  v.rows.forEach(function (row, i) {
    var l = v.make(row[0], row[1]), what = version + " " + row[0];
    v.setTag(l, row[2]); v.flush(l);
    var m = v.modern(l).copy();
    check(what + " in the game", row[3](m), row[4]);
    same(what + " read back", v.wrap(m), v, row[2]);
    // another key of the mod changes nothing
    var view = v.wrap(m);
    view.getTagCompound().setInteger("charge", 1); v.flush(view);
    check(what + " after another write", row[3](m), row[4]);
    be.setItem(i, m);
  });
  // the game's anvil renames what the mod named; the mod sees it and its next write keeps it
  var l = v.make(v.rows[0][0], 0); v.setTag(l, "{display:{Name:\"Old\",Lore:[\"mine\"]}}"); v.flush(l);
  var renamed = rename(sp, v.modern(l).copy(), "New"), view = v.wrap(renamed);
  check(version + " the mod reads the anvil's name", view.getDisplayName(), "New");
  view.getTagCompound().setInteger("charge", 1); v.flush(view);
  check(version + " the anvil's name after a write", renamed.getHoverName().getString() + " " + renamed.get(DC.LORE).lines().get(0).getString(), "New mine");
  be.setItem(20, renamed);
  be.setChanged();
}
/** What the items place, an egg that becomes another in the inventory it is in, and a copy of a stack enchanted before there was a world (1.12.2). */
function used() {
  var v = V["1.12.2"], sp = realPlayer("data1122"), level = server.overworld(), inv = sp.getInventory();
  server.getPlayerList().op(sp.getGameProfile()); // the game takes a sign's or spawner's data from operators in creative mode only
  sp.setGameMode(T("net.minecraft.world.level.GameType").CREATIVE);
  [["SIGN", SIGN, function (t) { return t.getCompound("front_text").getList("messages", 8).getString(0); }, "\"one\""],
    ["MOB_SPAWNER", SPAWNER, function (t) { return t.getCompound("SpawnData").getCompound("entity").getString("id"); }, "minecraft:zombified_piglin"]].forEach(function (row, i) {
    var l = v.make(row[0], 0), floor = bp(4 + 2 * i, 199, 9);
    v.setTag(l, row[1]);
    var m = v.modern(l).copy(), Hand = T("net.minecraft.world.InteractionHand").MAIN_HAND, Vec3 = T("net.minecraft.world.phys.Vec3"), Up = T("net.minecraft.core.Direction").UP;
    level.setBlockAndUpdate(floor, T("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState());
    level.removeBlock(floor.above(), false);
    sp.setItemInHand(Hand, m);
    var hit = new (T("net.minecraft.world.phys.BlockHitResult"))(Vec3.atCenterOf(floor), Up, floor, false);
    m.useOn(new (T("net.minecraft.world.item.context.UseOnContext"))(level, sp, Hand, m, hit));
    var be = level.getBlockEntity(floor.above());
    check("1.12.2 placed " + row[0], be === null ? "nothing" : row[2](be.saveWithoutMetadata(server.registryAccess())), row[3]);
  });
  var egg = v.modern(v.make("SPAWN_EGG", 0));
  egg.setCount(5);
  inv.setItem(20, egg);
  var view = v.wrap(inv.getItem(20));
  v.setTag(view, "{EntityTag:{id:\"minecraft:zombie\",NoAI:1b}}"); v.flush(view);
  check("1.12.2 an egg in an inventory", inv.getItem(20) + " " + inv.getItem(20).get(DC.ENTITY_DATA).copyTag(), "5 minecraft:zombie_spawn_egg {NoAI:1b,id:\"minecraft:zombie\"}");
  v.setTag(v.wrap(inv.getItem(20)), "{EntityTag:{id:\"minecraft:pig\"}}"); v.flush(v.wrap(inv.getItem(20)));
  check("1.12.2 and back", inv.getItem(20) + " " + inv.getItem(20).getComponentsPatch().isEmpty(), "5 minecraft:pig_spawn_egg true");
  var wolf = v.modern(v.make("SPAWN_EGG", 0)), wolfView, start = Date.now(); // an owner is upgraded by the game itself
  inv.setItem(21, wolf); wolfView = v.wrap(inv.getItem(21));
  v.setTag(wolfView, "{EntityTag:{id:\"minecraft:wolf\",OwnerUUID:\"00000001-0002-0003-0004-000000000005\"}}"); v.flush(wolfView);
  out += "1. the game's own upgrade took " + (Date.now() - start) + " ms\n";
  check("1.12.2 an owner", inv.getItem(21).get(DC.ENTITY_DATA).copyTag().getIntArray("Owner").length, 4);
  var early = T("org.kylebeep.legacyconnector.core.EnchantmentLists").class.getDeclaredField("waiting"), sword = modernSword();
  early.setAccessible(true); early.setBoolean(null, true);
  check("a copy of a stack enchanted while mods loaded", sword.copy().has(DC.CUSTOM_DATA) + " " + sword.copy().isEnchanted(), "false true");
}
function modernSword() {
  var s = new (T("net.minecraft.world.item.ItemStack"))(T("net.minecraft.world.item.Items").DIAMOND_SWORD);
  s.set(DC.CUSTOM_DATA, T("net.minecraft.world.item.component.CustomData").of(TP.parseTag("{ench:[{id:16s,lvl:3s}]}")));
  return s;
}
function reload(version) {
  var v = V[version], be = server.overworld().getBlockEntity(AT[version]);
  v.rows.forEach(function (row, i) {
    var plain = v.modern(v.make(row[0], row[1])); // first: the old item of a vanilla block is made when it is asked for
    var m = be.getItem(i), what = version + " loaded " + row[0], view = v.wrap(m);
    check(what, row[3](m), row[4]);
    check(what + " damage", v.damage(view), row[1]);
    view.getTagCompound().removeTag("charge"); v.flush(view);
    same(what + " read by the mod", view, v, row[2]);
    view.setTagCompound(null); v.flush(view);
    check(what + " without its tag", T("net.minecraft.world.item.ItemStack").isSameItemSameComponents(m, plain), true);
  });
  check(version + " loaded anvil name", v.wrap(be.getItem(20)).getDisplayName(), "New");
}
if (tick == 1) {
  server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 15 15");
  var again = server.overworld().getBlockState(AT["1.7.10"]).is(T("net.minecraft.world.level.block.Blocks").CHEST);
  out += "PHASE " + (again ? "2 (loaded)" : "1 (round)") + "\n";
  Object.keys(V).forEach(function (version) {
    var ran = P(version, function () { if (again) reload(version); else round(version); });
    out += ran;
  });
  if (!again) { var more = P("used", used); out += more; } // the checks add to out themselves
}
out === "" ? null : out;
