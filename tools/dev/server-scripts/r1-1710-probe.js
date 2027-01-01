// R1 probe, 1.7.10: container regression through the modern menu (AgriCraft, AE2 rv3) and setItem/initializeContents forwarding.
// mods: AgriCraft + AE2 rv3 (+ whatever they need) in run-r1-1710/mods/1.7.10
// run: cat lib.js r1-1710-probe.js > run.js; ./gradlew runServerSubTest -PsubTestDir=run-r1-1710 -PselfTests=false -PautostopTicks=200 -PserverTickScriptFrom=40 -PserverTickScript=<abs run.js>
function out(s) { log.info("R1: " + s); }
function X(f, label) { try { return f(); } catch (e) { var s = ""; try { var st = (e.getStackTrace ? e : e.javaException).getStackTrace(); for (var i = 0; i < st.length && i < 6; i++) s += " | " + st[i]; } catch (x) {} out(label + " EXC " + e + s); return null; } }
var BR = T("net.minecraft.core.registries.BuiltInRegistries");
var RL = T("net.minecraft.resources.ResourceLocation");
var level = server.overworld();
if (typeof G === "undefined") G = { phase: 0 };
if (tick == 40) {
  level.getChunk(0, 0); level.getChunk(1, 1);
  var names = [];
  BR.BLOCK.keySet().forEach(function (k) { var s = "" + k; if (/seedanalyzer|seed_analyzer|workbench|cellwork/i.test(s)) names.push(s); });
  out("candidate blocks: " + names.join(","));
}
// ---- container regression
function itemKey(s) { return "" + BR.ITEM.getKey(s.getItem()); }
function isPlayerSlot(s, sp) { var l = s.legacy ? s.legacy() : null; return l != null && l.inventory === LegacyPlayerInv(sp); }
function invIndex(s) { return s.legacy().getSlotIndex(); }
// ghost slots (AE2's SlotFakeTypeOnly config slots) hold a one-item copy of what was shift-clicked by design: no real items
function isGhost(s) { var l = s.legacy ? s.legacy() : null; return l != null && /Fake|Phantom|Ghost/.test(String(l.getClass().getSimpleName())); }
function census(menu, sp) {
  var m = {};
  var add = function (s) { if (s.isEmpty()) return; var k = itemKey(s); m[k] = (m[k] || 0) + s.getCount(); };
  var shown = {};
  for (var i = 0; i < menu.slots.size(); i++) { var sl = menu.slots.get(i); if (!isGhost(sl)) add(sl.getItem()); if (isPlayerSlot(sl, sp)) shown[invIndex(sl)] = true; }
  var inv = sp.getInventory();
  for (var j = 0; j < inv.getContainerSize(); j++) if (!shown[j]) add(inv.getItem(j));
  add(menu.getCarried());
  return m;
}
function same(a, b) { return JSON.stringify(Object.keys(a).sort().map(function (k) { return [k, a[k]]; })) == JSON.stringify(Object.keys(b).sort().map(function (k) { return [k, b[k]]; })); }
function stack(n, c) { return new (T("net.minecraft.world.item.ItemStack"))(BR.ITEM.get(RL.parse(n)), c); }
var CT = T("net.minecraft.world.inventory.ClickType");
function runContainer(label, makeContainer) {
  X(function () {
    var sp = G.sp || (G.sp = realPlayer("R1"));
    sp.getInventory().clearContent();
    sp.getInventory().setItem(0, stack("minecraft:cobblestone", 64));
    sp.getInventory().setItem(1, stack("minecraft:iron_ingot", 30));
    sp.getInventory().setItem(2, stack("minecraft:redstone", 20));
    sp.getInventory().setItem(3, stack("minecraft:cobblestone", 10));
    sp.setPos(10, 101, 10);
    var cont = makeContainer(sp);
    if (cont == null) { out(label + ": no container"); return; }
    T("org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge").openManual(sp, 0, cont);
    var menu = sp.containerMenu;
    out(label + ": menu " + menu.getClass().getSimpleName() + " slots=" + menu.slots.size());
    var before = census(menu, sp);
    var fails = [], trail = [];
    var step = function (name, f) {
      try { f(); } catch (e) { fails.push(name + " EXC " + e); return; }
      var now = census(menu, sp);
      var inCont = 0;
      for (var q = 0; q < cs.length; q++) inCont += menu.slots.get(cs[q]).getItem().getCount();
      trail.push(name + ":container=" + inCont);
      var dump = [];
      for (var q = 0; q < cs.length; q++) { var it = menu.slots.get(cs[q]).getItem(); if (!it.isEmpty()) dump.push("#" + cs[q] + "=" + it.getCount() + "x" + itemKey(it) + "(" + menu.slots.get(cs[q]).legacy().getClass().getSimpleName() + ")"); }
      if (!same(before, now)) trail.push("NONEMPTY-CONTAINER-SLOTS " + dump.join(" "));
      if (!same(before, now)) fails.push(name + " census " + JSON.stringify(now) + " vs " + JSON.stringify(before));
    };
    var ps = [];
    for (var i = 0; i < menu.slots.size(); i++) if (isPlayerSlot(menu.slots.get(i), sp)) ps.push(i);
    var cs = [];
    for (var i = 0; i < menu.slots.size(); i++) if (!isPlayerSlot(menu.slots.get(i), sp)) cs.push(i);
    out(label + ": player slots " + ps.length + " container slots " + cs.length);
    // find the menu slot that shows inventory slot k
    var showing = function (k) { for (var i = 0; i < menu.slots.size(); i++) { var s = menu.slots.get(i); if (isPlayerSlot(s, sp) && invIndex(s) == k) return i; } return -1; };
    step("pickup", function () { menu.clicked(showing(1), 0, CT.PICKUP, sp); if (cs.length) menu.clicked(cs[0], 0, CT.PICKUP, sp); menu.clicked(showing(8), 0, CT.PICKUP, sp); });
    step("shift", function () { menu.clicked(showing(2), 0, CT.QUICK_MOVE, sp); menu.clicked(showing(0), 0, CT.QUICK_MOVE, sp); });
    step("drag", function () {
      menu.clicked(showing(3), 0, CT.PICKUP, sp);
      menu.clicked(-999, 0, CT.QUICK_CRAFT, sp);
      for (var j = 0; j < cs.length && j < 3; j++) menu.clicked(cs[j], 1, CT.QUICK_CRAFT, sp);
      menu.clicked(-999, 2, CT.QUICK_CRAFT, sp);
      if (!menu.getCarried().isEmpty()) menu.clicked(showing(9), 0, CT.PICKUP, sp);
    });
    step("pickupAll", function () {
      menu.clicked(showing(4), 0, CT.PICKUP, sp);
      menu.clicked(showing(5), 0, CT.PICKUP, sp);
      menu.clicked(showing(5), 0, CT.PICKUP_ALL, sp);
      if (!menu.getCarried().isEmpty()) menu.clicked(showing(10), 0, CT.PICKUP, sp);
    });
    step("close", function () { menu.removed(sp); sp.containerMenu = sp.inventoryMenu; });
    out(label + ": " + (fails.length == 0 ? "PASS (census constant over pickup, shift, drag, pickup-all, close) " + trail.join(" ") : "FAIL " + fails.join(" ## ") + " TRAIL " + trail.join(" ")));
  }, label);
}
var LegacyPlayerInv = function (sp) { return legacy(sp).inventory; };
function tileAt(blockId, x) {
  var lw = lworld(level);
  var b = BR.BLOCK.get(RL.parse(blockId));
  var p = bp(x, 100, 20);
  level.setBlock(p, b.defaultBlockState(), 3);
  return lw.getTileEntity(x, 100, 20);
}
if (tick == 55) level.getChunk(1, 1);
if (tick == 60) runContainer("agricraft seed analyzer", function (sp) { var te = tileAt("agricraft:seedanalyzer", 20); return new (T("com.InfinityRaider.AgriCraft.container.ContainerSeedAnalyzer"))(LegacyPlayerInv(sp), te); });
if (tick == 65) runContainer("ae2 cell workbench", function (sp) { var te = tileAt("appliedenergistics2:tile.blockcellworkbench", 24); return new (T("appeng.container.implementations.ContainerCellWorkbench"))(LegacyPlayerInv(sp), te); });
if (tick == 80) {
  X(function () {
    var sp = G.sp;
    var te = tileAt("agricraft:seedanalyzer", 26);
    var cont = new (T("com.InfinityRaider.AgriCraft.container.ContainerSeedAnalyzer"))(LegacyPlayerInv(sp), te);
    T("org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge").openManual(sp, 0, cont);
    var menu = sp.containerMenu;
    var hooks = T("org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts");
    var LIS = T("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
    out("seed analyzer overrides putStackInSlot=" + hooks.overrides(cont.getClass(), "putStackInSlot", java.lang.Integer.TYPE, LIS.class));
    menu.setItem(0, 5, stack("minecraft:cobblestone", 5));
    out("setItem(0) -> slot0 now " + menu.slots.get(0).getItem() + " legacy slot " + cont.getSlot(0).getStack() + " stateId=" + menu.getStateId());
    var cont2 = new (T("appeng.container.implementations.ContainerCellWorkbench"))(LegacyPlayerInv(sp), tileAt("appliedenergistics2:tile.blockcellworkbench", 28));
    T("org.kylebeep.legacyconnector.v1_7_10.bridge.GuiBridge").openManual(sp, 0, cont2);
    var menu2 = sp.containerMenu;
    out("cell workbench overrides putStackInSlot=" + hooks.overrides(cont2.getClass(), "putStackInSlot", java.lang.Integer.TYPE, LIS.class));
    menu2.setItem(0, 3, stack("minecraft:stick", 2));
    out("cell workbench setItem(0) -> " + menu2.slots.get(0).getItem());
    var items = new java.util.ArrayList();
    for (var i = 0; i < menu2.slots.size(); i++) items.add(i == 1 ? stack("minecraft:stick", 4) : stack("minecraft:air", 1));
    menu2.initializeContents(4, items, stack("minecraft:air", 1));
    out("cell workbench initializeContents slot1 -> " + menu2.slots.get(1).getItem());
  }, "setItem");
}
