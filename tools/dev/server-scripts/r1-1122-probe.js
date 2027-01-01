// R1 probe, 1.12.2: world event listeners, TileEntity.create/setWorldCreate, container regression through the modern menu.
// mods: Thaumcraft + Baubles + Botania + AE2 rv6 + Charset Lib/Crafting in run-r1-1122/mods/1.12.2
// run: cat lib.js r1-1122-probe.js > run.js (lib.js here is the 1.7.10-flavoured helper: only T/realPlayer/P/bp are used)
//      ./gradlew runServerSubTest -PsubTestDir=run-r1-1122 -PselfTests=false -PautostopTicks=260 -PserverTickScriptFrom=40 -PserverTickScript=<abs run.js>
function out(s) { log.info("R1: " + s); }
function X(f, label) { try { return f(); } catch (e) { var s = ""; try { var st = (e.getStackTrace ? e : e.javaException).getStackTrace(); for (var i = 0; i < st.length && i < 6; i++) s += " | " + st[i]; } catch (x) {} out(label + " EXC " + e + s); return null; } }
var BR = T("net.minecraft.core.registries.BuiltInRegistries");
var RL = T("net.minecraft.resources.ResourceLocation");
var level = server.overworld();
var WB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122");
var EB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
var LWorld = T("legacyconnector.v1_12_2.net.minecraft.world.World");
if (typeof G === "undefined") G = { phase: 0, counts: {} };
var counts = G.counts;
function hit(n) { counts[n] = (counts[n] || 0) + 1; }

if (tick == 40) {
  level.getChunk(0, 0);
  var ls = server.getAllLevels().iterator(), desc = [];
  while (ls.hasNext()) { var lv = ls.next(); desc.push(lv.dimension().location() + "=" + (WB.peek(lv) == null ? "noview" : "view")); }
  out("views before: " + desc.join(" "));
  var nether = server.getLevel(T("net.minecraft.world.level.Level").NETHER);
  // zero-cost: a level nobody asked a legacy view of stays without one while entities join and leave
  if (nether != null) {
    nether.getChunk(0, 0);
    var peekBefore = WB.peek(nether);
    var pig0 = T("net.minecraft.world.entity.EntityType").PIG.create(nether);
    pig0.setPos(8, 100, 8);
    nether.addFreshEntity(pig0);
    pig0.discard();
    out("zero-cost: peek(nether) before=" + peekBefore + " after join=" + WB.peek(nether));
  } else out("zero-cost: no nether level");

  var lw = WB.wrap(level);
  var IWEL = T("legacyconnector.v1_12_2.net.minecraft.world.IWorldEventListener");
  var Impl = Java.extend(IWEL, {
    notifyBlockUpdate: function () { hit("notifyBlockUpdate"); },
    notifyLightSet: function () { hit("notifyLightSet"); },
    markBlockRangeForRenderUpdate: function () { hit("markBlockRangeForRenderUpdate"); },
    playSoundToAllNearExcept: function () { hit("playSoundToAllNearExcept"); },
    playRecord: function () { hit("playRecord"); },
    spawnParticle: function () { hit("spawnParticle"); },
    onEntityAdded: function (e) { hit("onEntityAdded"); G.addedEntity = e; },
    onEntityRemoved: function (e) { hit("onEntityRemoved"); G.removedEntity = e; },
    broadcastSound: function () { hit("broadcastSound"); },
    playEvent: function () { hit("playEvent"); },
    sendBlockBreakProgress: function () { hit("sendBlockBreakProgress"); }
  });
  G.listener = new Impl();
  lw.addEventListener(G.listener);
  G.lw = lw;
  var pos = T("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
  var p = new pos(8, 100, 8);
  var snd = X(function () { return T("legacyconnector.v1_12_2.net.minecraft.init.SoundEvents").BLOCK_STONE_BREAK; }, "sound");
  var cat = T("legacyconnector.v1_12_2.net.minecraft.util.SoundCategory").BLOCKS;
  X(function () { lw.playSound(null, 8.5, 100.5, 8.5, snd, cat, 1.0, 1.0); }, "playSound");
  X(function () { lw.playEvent(null, 2001, p, 1); }, "playEvent");
  X(function () { lw.notifyLightSet(p); }, "notifyLightSet");
  X(function () { lw.markBlockRangeForRenderUpdate(0, 90, 0, 1, 91, 1); }, "markRange");
  X(function () { lw.sendBlockBreakProgress(1, p, 3); }, "breakProgress");
  X(function () { lw.playRecord(p, snd); }, "playRecord");
  X(function () { lw.playBroadcastSound(1023, p, 0); }, "broadcast");
  out("listener after API calls: " + JSON.stringify(counts));
  // entity: native add (host join event) and shim add
  var pig = T("net.minecraft.world.entity.EntityType").PIG.create(level);
  pig.setPos(8, 100, 8);
  var c0 = counts.onEntityAdded || 0;
  level.addFreshEntity(pig);
  out("native addFreshEntity: onEntityAdded +" + ((counts.onEntityAdded || 0) - c0) + " (expect 1)");
  var pig2 = T("net.minecraft.world.entity.EntityType").COW.create(level);
  pig2.setPos(9, 100, 8);
  var view2 = EB.wrap(pig2);
  c0 = counts.onEntityAdded || 0;
  var ok = lw.spawnEntity(view2);
  out("shim spawnEntity=" + ok + ": onEntityAdded +" + ((counts.onEntityAdded || 0) - c0) + " (expect 1)");
  G.pig = pig; G.cow2 = pig2; G.view2 = view2; G.rem0 = counts.onEntityRemoved || 0;
  lw.removeEntity(view2);
  pig.discard();
  G.phase = 1;
}
if (tick == 46 && G.phase == 1) {
  out("after discards: onEntityRemoved +" + ((counts.onEntityRemoved || 0) - G.rem0) + " (expect 2)");
  G.lw.removeEventListener(G.listener);
  G.phase = 2;
}

// ---- TileEntity.create order (setWorldCreate before readFromNBT) with a subclass registered under a test id
if (tick == 48) {
  var TE = T("legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity");
  var order = [];
  G.order = order;
  var Sub = Java.extend(TE, {
    setWorldCreate: function (w) { order.push("setWorldCreate"); Java.super(G.sub).setWorldCreate(w); },
    readFromNBT: function (n) { order.push("readFromNBT"); Java.super(G.sub).readFromNBT(n); }
  });
  G.sub = new Sub();
  var NBT = T("legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound");
  X(function () {
    T("org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122").registerClass(G.sub.getClass(), "r1probe:tile");
    var tag = new NBT();
    tag.setString("id", "r1probe:tile");
    var te = TE.create(G.lw, tag);
    out("TileEntity.create order=" + order.join(",") + " (expect setWorldCreate,readFromNBT) te=" + te);
    order.length = 0;
    var te2 = T("org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122").createAndLoad(null, G.lw, null, tag);
    out("createAndLoad order=" + order.join(",") + " te=" + te2);
  }, "create");
}

// ---- a mod tile (Thaumcraft research table: overrides setWorldCreate) keeps its data through a save/load round trip
if (tick == 50) {
  X(function () {
    var blk = BR.BLOCK.get(RL.parse("thaumcraft:research_table"));
    var bp0 = bp(12, 100, 12);
    level.setBlock(bp0, blk.defaultBlockState(), 3);
    var be = level.getBlockEntity(bp0);
    var te = be.legacy();
    out("research table tile " + te.getClass().getName() + " overrides setWorldCreate=" + T("org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122").overrides(te.getClass(), "setWorldCreate", T("legacyconnector.v1_12_2.net.minecraft.world.World").class));
    var LIS = T("legacyconnector.v1_12_2.net.minecraft.item.ItemStack");
    var LItem = T("legacyconnector.v1_12_2.net.minecraft.item.Item");
    te.setInventorySlotContents(0, new LIS(LItem.getByNameOrId("minecraft:paper"), 7, 0));
    var tag = be.saveWithFullMetadata(level.registryAccess());
    var BE = T("net.minecraft.world.level.block.entity.BlockEntity");
    var again = BE.loadStatic(bp0, level.getBlockState(bp0), tag, level.registryAccess());
    again.setLevel(level);
    var te2 = again.legacy();
    out("round trip: slot0 before=" + te.getStackInSlot(0) + " after load=" + (te2 == null ? "null" : te2.getStackInSlot(0)));
  }, "research table");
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
    T("org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122").openManual(sp, 0, cont);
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
var LegacyPlayerInv = function (sp) { return T("legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer").mcc$get$inventory(EB.wrap(sp)); };
function tileAt(blockId, x) {
  var b = BR.BLOCK.get(RL.parse(blockId));
  var p = bp(x, 100, 20);
  level.setBlock(p, b.defaultBlockState(), 3);
  return level.getBlockEntity(p).legacy();
}
if (tick == 55) level.getChunk(1, 1);
if (tick == 60) runContainer("thaumcraft arcane workbench", function (sp) { var te = tileAt("thaumcraft:arcane_workbench", 20); return new (T("thaumcraft.common.container.ContainerArcaneWorkbench"))(LegacyPlayerInv(sp), te); });
if (tick == 65) runContainer("thaumcraft golem builder", function (sp) { var te = tileAt("thaumcraft:golem_builder", 22); return new (T("thaumcraft.common.container.ContainerGolemBuilder"))(LegacyPlayerInv(sp), te); });
if (tick == 70) runContainer("ae2 cell workbench", function (sp) { var te = tileAt("appliedenergistics2:cell_workbench", 24); return new (T("appeng.container.implementations.ContainerCellWorkbench"))(LegacyPlayerInv(sp), te); });

if (tick == 75) runContainer("botania bauble box", function (sp) {
  var LIS = T("legacyconnector.v1_12_2.net.minecraft.item.ItemStack"), LItem = T("legacyconnector.v1_12_2.net.minecraft.item.Item");
  var names = []; BR.ITEM.keySet().forEach(function (k) { if (/bauble_?box/i.test("" + k)) names.push("" + k); });
  out("box items: " + names.join(","));
  var box = new LIS(LItem.getByNameOrId(names[0]), 1, 0);
  var inv = new (T("vazkii.botania.client.gui.box.InventoryBaubleBox"))(box);
  var cont = new (T("vazkii.botania.client.gui.box.ContainerBaubleBox"))(EB.wrap(sp), inv);
  G.baubleCont = cont;
  return cont;
});
if (tick == 76 && G.baubleCont) X(function () {
  var cont = G.baubleCont, sp = G.sp;
  var Hosts = T("org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122");
  out("bauble box overrides setAll=" + Hosts.overrides(cont.getClass(), "setAll", T("java.util.List").class));
  T("org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122").openManual(sp, 0, cont);
  var menu = sp.containerMenu;
  var items = new java.util.ArrayList();
  for (var i = 0; i < menu.slots.size(); i++) items.add(i == 3 ? stack("minecraft:stick", 4) : stack("minecraft:air", 1));
  menu.initializeContents(7, items, stack("minecraft:air", 1));
  var snap = function (c) { var r = []; for (var i = 0; i < c.inventorySlots.size(); i++) { var s = c.getSlot(i).getStack(); r.push(s.isEmpty() ? "-" : s.getCount() + "x" + s.getItem().getRegistryName()); } return r.join(","); };
  var ids = ["minecraft:stick", "minecraft:iron_ingot", "minecraft:coal"];
  var mk = function (modern) { var l = new java.util.ArrayList(); for (var i = 0; i < menu.slots.size(); i++) l.add(modern ? stack(ids[i % 3], 2 + i % 5) : null); return l; };
  var viaMenu = (function () { var l = mk(true); menu.initializeContents(7, l, stack("minecraft:air", 1)); return snap(cont); })();
  // reset, then the mod's own setAll with the same legacy stacks
  var LStacks = T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
  for (var i = 0; i < cont.inventorySlots.size(); i++) cont.getSlot(i).putStack(T("legacyconnector.v1_12_2.net.minecraft.item.ItemStack").EMPTY);
  var direct = (function () { var l = new java.util.ArrayList(); for (var i = 0; i < menu.slots.size(); i++) l.add(LStacks.fromModern(stack(ids[i % 3], 2 + i % 5))); cont.setAll(l); return snap(cont); })();
  out("bauble box setAll: via menu == mod's own setAll: " + (viaMenu == direct) + "; menu=" + viaMenu.substring(0, 160) + " direct=" + direct.substring(0, 160));
  menu.removed(sp); sp.containerMenu = sp.inventoryMenu;
}, "baubles setAll");
// ---- (d) setItem / initializeContents forwarding, bounded call depth
if (tick == 80) {
  X(function () {
    var sp = G.sp;
    var te = tileAt("thaumcraft:golem_builder", 26);
    var cont = new (T("thaumcraft.common.container.ContainerGolemBuilder"))(LegacyPlayerInv(sp), te);
    T("org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122").openManual(sp, 0, cont);
    var menu = sp.containerMenu;
    var hooks = T("org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122");
    var LIS = T("legacyconnector.v1_12_2.net.minecraft.item.ItemStack");
    out("golem builder overrides putStackInSlot=" + hooks.overrides(cont.getClass(), "putStackInSlot", java.lang.Integer.TYPE, LIS.class));
    var st = stack("minecraft:cobblestone", 5);
    menu.setItem(0, 5, st);
    out("setItem(0) -> slot0 now " + menu.slots.get(0).getItem() + " legacy slot " + cont.getSlot(0).getStack() + " stateId=" + menu.getStateId());
    // same through a container that does not override it: the player's own slots of a hosted menu
    var cont2 = new (T("thaumcraft.common.container.ContainerArcaneWorkbench"))(LegacyPlayerInv(sp), tileAt("thaumcraft:arcane_workbench", 28));
    T("org.kylebeep.legacyconnector.v1_12_2.bridge.GuiBridge1122").openManual(sp, 0, cont2);
    var menu2 = sp.containerMenu;
    out("arcane workbench overrides putStackInSlot=" + hooks.overrides(cont2.getClass(), "putStackInSlot", java.lang.Integer.TYPE, LIS.class));
    menu2.setItem(0, 3, stack("minecraft:stick", 2));
    out("arcane setItem(0) -> " + menu2.slots.get(0).getItem());
    var items = new java.util.ArrayList();
    for (var i = 0; i < menu2.slots.size(); i++) items.add(i == 1 ? stack("minecraft:stick", 4) : stack("minecraft:air", 1));
    menu2.initializeContents(4, items, stack("minecraft:air", 1));
    out("arcane initializeContents slot1 -> " + menu2.slots.get(1).getItem());
  }, "setItem");
}
