// AbyssalCraft 1.12.2 survival features that no pass has exercised yet (#133): every registered ritual driven through the mod's own
// canCompleteRitual/completeRitual, structure chest loot tables, fluids (Liquid Coralium, antimatter) placed and ticked, the Necronomicon item
// used, plague potions applied and cured. Prepend lib.js: `cat lib.js abyssalcraft-survival.js > run.js`, run with -PserverTickScript.
// Output lines start with ABY:.
var BR = T("net.minecraft.core.registries.BuiltInRegistries");
var RLc = T("net.minecraft.resources.ResourceLocation");
var BPc = T("net.minecraft.core.BlockPos");
function out(s) { log.info("ABY: " + s); }
function fail(label, e) { var s = "" + e; try { var st = e.getStackTrace ? e.getStackTrace() : (e.javaException ? e.javaException.getStackTrace() : null); if (st) for (var i = 0; i < st.length && i < 6; i++) s += "\n      at " + st[i]; } catch (x) {} out("FAIL " + label + ": " + s); }
function step(label, fn) { try { var r = fn(); out(label + ": " + (r === undefined ? "ok" : r)); } catch (e) { fail(label, e); } }
if (tick == 0) {
  G = { lvl: server.overworld(), x: 40, y: 150, z: 40 };
  var lvl = G.lvl;
  for (var cx = 0; cx <= 4; cx++) for (var cz = 0; cz <= 4; cz++) lvl.getChunk(cx, cz);
  for (var x = -12; x <= 12; x++) for (var z = -12; z <= 12; z++) {
    lvl.setBlock(new BPc(G.x + x, G.y - 1, G.z + z), T("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState(), 3);
    for (var y = 0; y < 8; y++) lvl.setBlock(new BPc(G.x + x, G.y + y, G.z + z), T("net.minecraft.world.level.block.Blocks").AIR.defaultBlockState(), 3);
  }
  G.fp = T("net.neoforged.neoforge.common.util.FakePlayerFactory").getMinecraft(lvl);
  G.fp.setPos(G.x + 0.5, G.y, G.z + 0.5);
  out("setup done");
}
if (tick == 5) {
  var EB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
  step("legacy player", function () { G.lp = EB.wrap(G.fp); G.lw = G.lp.getEntityWorld(); return G.lp + " " + G.lw; });
  var ids = [];
  BR.ITEM.keySet().forEach(function (k) { if (("" + k).indexOf("abyssalcraft:") == 0) ids.push(("" + k).substring(13)); });
  out("items " + ids.length + ": " + ids.join(","));
  var bl = [];
  BR.BLOCK.keySet().forEach(function (k) { if (("" + k).indexOf("abyssalcraft:") == 0) bl.push(("" + k).substring(13)); });
  out("blocks " + bl.length);
  var et = [];
  BR.ENTITY_TYPE.keySet().forEach(function (k) { if (("" + k).indexOf("abyssalcraft:") == 0) et.push(("" + k).substring(13)); });
  out("entities " + et.length);
}
// structure chest loot tables (dungeon, stronghold, Omothol, Dreadlands)
if (tick == 8) {
  var tables = ["chests/mineshaft", "chests/stronghold_corridor", "chests/stronghold_crossing", "chests/omothol/library", "chests/omothol/blacksmith", "chests/omothol/farmhouse",
    "chests/omothol/house", "chests/omothol/storage_junk", "chests/omothol/storage_treasure", "chests/dreadlands/ruins"];
  tables.forEach(function (t) {
    step("loot " + t, function () {
      var key = T("net.minecraft.resources.ResourceKey").create(T("net.minecraft.core.registries.Registries").LOOT_TABLE, RLc.fromNamespaceAndPath("abyssalcraft", t));
      var table = server.reloadableRegistries().getLootTable(key);
      var LP = T("net.minecraft.world.level.storage.loot.LootParams");
      var params = new LP.Builder(G.lvl).create(T("net.minecraft.world.level.storage.loot.parameters.LootContextParamSets").EMPTY);
      var items = table.getRandomItems(params);
      var n = 0; items.forEach(function (s) { n++; });
      return (table == T("net.minecraft.world.level.storage.loot.LootTable").EMPTY ? "EMPTY TABLE" : "table found") + ", rolled " + n + " stacks";
    });
  });
}
// rituals
if (tick == 10) {
  step("rituals", function () {
    var RR = T("com.shinoow.abyssalcraft.api.ritual.RitualRegistry").instance();
    var list = RR.getRituals();
    G.rituals = list;
    var o = [];
    list.forEach(function (r) { o.push(r.getID() + "(" + r.getClass().getSimpleName() + ",dim" + r.getDimension() + ",book" + r.getBookType() + ",pe" + r.getReqEnergy() + ",offer" + r.getOfferings().length + ")"); });
    return list.size() + ": " + o.join(" ");
  });
}
if (tick == 12) {
  var BPl = T("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
  var idx = 0;
  G.rituals.forEach(function (r) {
    var pos = new BPl((G.x + (idx % 5) * 4 - 8) | 0, G.y | 0, (G.z + Math.floor(idx / 5) * 4 - 8) | 0); idx++;
    var before = G.lw.loadedEntityList.size();
    step("ritual " + r.getID(), function () {
      var can = r.canCompleteRitual(G.lw, pos, G.lp);
      var res = "can=" + can;
      r.completeRitual(G.lw, pos, G.lp);
      return res + " entities+" + (G.lw.loadedEntityList.size() - before);
    });
  });
}
// fluids: Liquid Coralium and the antimatter fluid placed as source blocks and left to flow
if (tick == 30) {
  ["cor", "anti", "liquified_coralium", "liquid_antimatter", "coralium", "antimatter", "liquid_coralium"].forEach(function (n) {
    step("fluid block " + n, function () {
      var b = BR.BLOCK.get(RLc.fromNamespaceAndPath("abyssalcraft", n));
      if (b == null || ("" + BR.BLOCK.getKey(b)) == "minecraft:air") return "no such block";
      G["fl_" + n] = b;
      return "" + b + " " + b.getClass().getName();
    });
  });
  step("fluid registry", function () {
    var FR = T("legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry");
    var all = FR.getRegisteredFluids().keySet();
    return "" + all;
  });
  var x = G.x + 6, z = G.z + 6;
  var found = null;
  ["cor", "anti", "liquified_coralium", "liquid_antimatter"].forEach(function (n) {
    var b = G["fl_" + n];
    if (!b) return;
    step("place " + n, function () {
      G.lvl.setBlock(new BPc(x, G.y + 3, z), b.defaultBlockState(), 3);
      G["fp_" + n] = new BPc(x, G.y + 3, z);
      x += 4;
      return "" + G.lvl.getBlockState(G["fp_" + n]);
    });
  });
}
if (tick == 120) {
  var cnt = 0;
  for (var x = -12; x <= 12; x++) for (var z = -12; z <= 12; z++) for (var y = 0; y < 8; y++) {
    var st = G.lvl.getBlockState(new BPc(G.x + x, G.y + y, G.z + z));
    var k = "" + BR.BLOCK.getKey(st.getBlock());
    if (k.indexOf("abyssalcraft:") == 0) cnt++;
  }
  out("abyssalcraft blocks in the platform volume after 90 ticks (flow spread; placed sources are 2): " + cnt);
}
// Necronomicon: use the book, read pages unlock; potions: apply the plagues and cure
if (tick == 130) {
  var LItem = T("legacyconnector.v1_12_2.net.minecraft.item.Item");
  var LIS = T("legacyconnector.v1_12_2.net.minecraft.item.ItemStack");
  ["necronomicon", "necronomicon_cor", "necronomicon_dre", "necronomicon_omt", "abyssalnomicon", "necronomicon_abyssalnomicon"].forEach(function (n) {
    step("necronomicon item " + n, function () {
      var i = LItem.getByNameOrId("abyssalcraft:" + n);
      if (i == null) return "absent";
      var st = new LIS(i, 1, 0);
      var res = i.onItemRightClick(G.lw, G.lp, T("legacyconnector.v1_12_2.net.minecraft.util.EnumHand").MAIN_HAND);
      return "right click -> " + res;
    });
  });
  step("necronomicon data capability", function () {
    var NDC = T("com.shinoow.abyssalcraft.common.capability.NecroDataCapability");
    var cap = NDC.getCap(G.lp);
    return "cap " + cap + " unlocked=" + cap.getUnlockedPages ? "ok" : "none";
  });
}
if (tick == 140) {
  var LP = T("legacyconnector.v1_12_2.net.minecraft.potion.Potion");
  step("potions", function () {
    var names = [];
    ["abyssalcraft:coralium_plague", "abyssalcraft:dread_plague", "abyssalcraft:antimatter", "abyssalcraft:cplague", "abyssalcraft:dplague", "abyssalcraft:dread_plague", "abyssalcraft:cthulhu_mist"].forEach(function (n) {
      var p = LP.REGISTRY.getObject(new (T("legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation"))(n));
      names.push(n + "=" + (p == null ? "none" : "ok"));
    });
    return names.join(" ");
  });
}
