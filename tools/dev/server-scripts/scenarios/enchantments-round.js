// A stack's enchantments between a legacy mod's tag and the game, over a whole round (1.7.10 and 1.12.2 shims, no mod needed): a mod writes an
// enchanted book, an anvil puts it on a sword, an anvil adds Mending (which the old versions up to 1.8 cannot name), a mod writes another key, the
// server saves and loads. The mod's part goes through the shim classes a translated mod calls; the anvil is the game's own menu.
//   rm -rf run-subtest/world; LIBS=lib tools/dev/run-server-script.sh enchantments-round 200 100   (first run: the round, stacks go in chests)
//   LIBS=lib tools/dev/run-server-script.sh enchantments-round 200 100                             (second run, same world: read back and written again)
// Every line is "OK ..." or "BAD ...".
var S7 = "legacyconnector.v1_7_10.net.minecraft.", S12 = "legacyconnector.v1_12_2.net.minecraft.";
var DC = T("net.minecraft.core.component.DataComponents"), IS = T("net.minecraft.world.item.ItemStack");
var AT = {"1.7.10": bp(4, 200, 4), "1.12.2": bp(8, 200, 8)};
var out = "";
function check(what, got, want) { out += (String(got) === String(want) ? "OK " : "BAD ") + what + ": " + got + (String(got) === String(want) ? "" : ", expected " + want) + "\n"; }
function levels(stack, type) {
  var a = [], en = stack.getOrDefault(type, T("net.minecraft.world.item.enchantment.ItemEnchantments").EMPTY);
  for each (var e in en.entrySet()) a.push(e.getKey().unwrapKey().get().location().getPath() + e.getIntValue());
  return a.sort().join(" ");
}
var V = {
  "1.7.10": {
    wrap: function (m) { return T(S7 + "item.ItemStack").mcc$wrap(m); },
    make: function (item) { return new (T(S7 + "item.ItemStack"))(T(S7 + "init.Items")[item], 1, 0); },
    modern: function (l) { return l.mcc$modern(); },
    flush: function () {},
    ench: function (id, lvl) { return new (T(S7 + "enchantment.EnchantmentData"))(id, lvl); },
    book: function (l, data) { T(S7 + "init.Items").enchanted_book.addEnchantment(l, data); },
    stored: function (l) { return T(S7 + "init.Items").enchanted_book.func_92110_g(l); },
    read: function (l) { return T(S7 + "enchantment.EnchantmentHelper").getEnchantments(l); },
    enchant: function (l, id, lvl) { l.addEnchantment(T(S7 + "enchantment.Enchantment").enchantmentsList[id], lvl); },
    item: "diamond_sword", bookItem: "enchanted_book"
  },
  "1.12.2": {
    wrap: function (m) { return T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122").view(m); },
    make: function (item) { return new (T(S12 + "item.ItemStack"))(T(S12 + "init.Items")[item], 1, 0); },
    modern: function (l) { return T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122").toModern(l); },
    flush: function (l) { l.mcc$commit(); },
    ench: function (id, lvl) { return new (T(S12 + "enchantment.EnchantmentData"))(T(S12 + "enchantment.Enchantment").getEnchantmentByID(id), lvl); },
    book: function (l, data) {
      var EH = T(S12 + "enchantment.EnchantmentHelper"), all = EH.getEnchantments(l);
      all.put(data.enchantment, data.enchantmentLevel); EH.setEnchantments(all, l);
    },
    stored: function (l) { return l.getTagCompound().getTagList("StoredEnchantments", 10); },
    read: function (l) {
      var m = new java.util.TreeMap();
      for each (var e in T(S12 + "enchantment.EnchantmentHelper").getEnchantments(l).entrySet()) m.put(T(S12 + "enchantment.Enchantment").getEnchantmentID(e.getKey()), e.getValue());
      return m;
    },
    enchant: function (l, id, lvl) { l.addEnchantment(T(S12 + "enchantment.Enchantment").getEnchantmentByID(id), lvl); },
    item: "DIAMOND_SWORD", bookItem: "ENCHANTED_BOOK"
  }
};
function names(m) { return new java.util.TreeMap(m).toString(); }
/** The game's anvil: the result of left + right, taken by the player. */
function anvil(sp, left, right) {
  var menu = new (T("net.minecraft.world.inventory.AnvilMenu"))(1, sp.getInventory());
  menu.getSlot(0).set(left);
  menu.getSlot(1).set(right);
  menu.createResult();
  return menu.getSlot(2).getItem().copy();
}
function mendingBook() {
  var reg = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT);
  var h = reg.getHolderOrThrow(T("net.minecraft.world.item.enchantment.Enchantments").MENDING);
  return T("net.minecraft.world.item.EnchantedBookItem").createForEnchantment(new (T("net.minecraft.world.item.enchantment.EnchantmentInstance"))(h, 1));
}
function round(version) {
  var v = V[version], sp = realPlayer("round" + version.replace(/\./g, ""));
  sp.getAbilities().instabuild = true;
  var mends = version === "1.7.10" ? "" : ", 70=1"; // 1.12.2 has Mending
  // 1. the mod writes a book: Sharpness 3 and Unbreaking 2
  var book = v.make(v.bookItem);
  v.book(book, v.ench(16, 3)); v.book(book, v.ench(34, 2));
  var modernBook = v.modern(book).copy();
  check(version + " book in the game", levels(modernBook, DC.STORED_ENCHANTMENTS), "sharpness3 unbreaking2");
  // 2. the anvil uses it
  var sword = anvil(sp, v.modern(v.make(v.item)).copy(), modernBook);
  check(version + " sword from the anvil", levels(sword, DC.ENCHANTMENTS), "sharpness3 unbreaking2");
  var view = v.wrap(sword);
  check(version + " the mod reads it", names(v.read(view)), "{16=3, 34=2}");
  var tag = view.getTagCompound();
  tag.setInteger("charge", 1); v.flush(view);
  // 3. the anvil adds Mending, and raises Sharpness with a second mod book
  sword = anvil(sp, sword, mendingBook());
  var second = v.make(v.bookItem); v.book(second, v.ench(16, 3));
  sword = anvil(sp, sword, v.modern(second).copy());
  check(version + " after the second anvil", levels(sword, DC.ENCHANTMENTS), "mending1 sharpness4 unbreaking2");
  // 4. the mod writes another key
  view = v.wrap(sword);
  view.getTagCompound().setInteger("charge", 2); v.flush(view);
  check(version + " after the mod's next write", levels(sword, DC.ENCHANTMENTS), "mending1 sharpness4 unbreaking2");
  check(version + " the mod reads the anvil's levels", names(v.read(view)), "{16=4, 34=2" + mends + "}");
  // a book the game made, written by the mod
  var native = mendingBook();
  native.set(DC.STORED_ENCHANTMENTS, modernBook.get(DC.STORED_ENCHANTMENTS));
  check(version + " the mod reads the game's book", v.stored(v.wrap(native)).tagCount(), 2);
  // a sword the mod enchanted itself: its list was in the tag, and a later write put it back over what the anvil had done
  var own = v.make(v.item);
  v.enchant(own, 16, 3);
  var ownSword = anvil(sp, v.modern(own).copy(), mendingBook());
  check(version + " the mod's own sword after the anvil", levels(ownSword, DC.ENCHANTMENTS), "mending1 sharpness3");
  view = v.wrap(ownSword);
  view.getTagCompound().setInteger("charge", 1); v.flush(view);
  check(version + " the mod's own sword after its next write", levels(ownSword, DC.ENCHANTMENTS), "mending1 sharpness3");
  // 5. into a chest for the restart
  var level = server.overworld(), chest = AT[version];
  level.setBlockAndUpdate(chest, T("net.minecraft.world.level.block.Blocks").CHEST.defaultBlockState());
  var be = level.getBlockEntity(chest);
  be.setItem(0, sword); be.setItem(1, modernBook); be.setChanged();
  out += "OK " + version + " stored\n";
}
function reload(version) {
  var v = V[version], be = server.overworld().getBlockEntity(AT[version]);
  var sword = be.getItem(0), book = be.getItem(1), mends = version === "1.7.10" ? "" : ", 70=1";
  check(version + " loaded sword", levels(sword, DC.ENCHANTMENTS), "mending1 sharpness4 unbreaking2");
  check(version + " loaded book", levels(book, DC.STORED_ENCHANTMENTS), "sharpness3 unbreaking2");
  var view = v.wrap(sword);
  check(version + " the mod reads the loaded sword", names(v.read(view)), "{16=4, 34=2" + mends + "}");
  check(version + " the mod's key", view.getTagCompound().getInteger("charge"), 2);
  view.getTagCompound().setInteger("charge", 3); v.flush(view);
  check(version + " after a write to the loaded sword", levels(sword, DC.ENCHANTMENTS), "mending1 sharpness4 unbreaking2");
  view = v.wrap(sword);
  view.getTagCompound().removeTag("ench"); v.flush(view);
  check(version + " after the mod took the list away", levels(sword, DC.ENCHANTMENTS), version === "1.7.10" ? "mending1" : "");
}
if (tick == 1) {
  server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 15 15");
  var again = server.overworld().getBlockState(AT["1.7.10"]).is(T("net.minecraft.world.level.block.Blocks").CHEST);
  out += "PHASE " + (again ? "2 (loaded)" : "1 (round)") + "\n";
  ["1.7.10", "1.12.2"].forEach(function (version) {
    var ran = P(version, function () { if (again) reload(version); else round(version); }); // before "out +=": the checks append to out themselves
    out += ran;
  });
}
out === "" ? null : out;
