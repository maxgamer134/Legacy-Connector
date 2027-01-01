// One headless run over the 2026-12-12 queue (#143 Ars Magica 2, #337 AVP, #144 Thaumcraft nodes, #403 lightsabers, #128 Portal Gun).
// Run: LIBS=lib bash tools/dev/run-server-script.sh tools/dev/server-scripts/queue-2026-12-12.js 1500 100
// Mods: 1.7.10 (AM2 + AnimationAPI, Thaumcraft + Baubles, AdvancedLightsabers, iChunUtil + PortalGun) in run-subtest/mods/1.7.10, 1.12.2 (AVP + MDXLib) in mods/1.12.2.
var _o = function (s) { log.info("SERVERSCRIPT: " + s); };
var R_ = Java.type("net.minecraft.core.registries.BuiltInRegistries");
if (tick == 0) { Q = { sp: realPlayer("QUEUE") }; Q.lp = legacy(Q.sp); _o("player up"); }

// ---- #143 AM2: picking up the compendium unlocks the secrets (server side) and syncs the extended properties to the client
if (tick == 5) {
  try {
    var EP = T("am2.playerextensions.ExtendedProperties");
    var Items = T("am2.items.ItemsCommonProxy");
    var LIS = T("legacyconnector.v1_7_10.net.minecraft.item.ItemStack");
    var stack = T("legacyconnector.v1_7_10.net.minecraft.item.ItemStack").mcc$toModern(new LIS(Items.arcaneCompendium, 1, 0));
    var lvl = server.overworld();
    Q.sp.setPos(0.5, 120, 0.5);
    var ie = new (Java.type("net.minecraft.world.entity.item.ItemEntity"))(lvl, 0.5, 120, 0.5, stack);
    ie.setPickUpDelay(0); lvl.addFreshEntity(ie); Q.ie = ie; ie.playerTouch(Q.sp);
    var ch = Q.sp.connection.connection.channel();
    Q.out0 = ch.outboundMessages().size();
    _o("AM2 magicLevel before " + EP.For(Q.lp).getMagicLevel() + " outbound before " + Q.out0);
  } catch (e) { _o("AM2 setup EXC " + e); }
}
if (tick == 40) {
  try {
    var EP = T("am2.playerextensions.ExtendedProperties");
    var ch = Q.sp.connection.connection.channel();
    var q = ch.outboundMessages().toArray(); var names = {};
    for (var i = Q.out0; i < q.length; i++) { var n = String(q[i].getClass().getSimpleName()); names[n] = (names[n] || 0) + 1; }
    _o("AM2 item still there " + !Q.ie.isRemoved() + " magicLevel after " + EP.For(Q.lp).getMagicLevel() + " outbound " + JSON.stringify(names));
  } catch (e) { _o("AM2 check EXC " + e); }
}

// ---- #403: a mod mob sending to the server from its own server tick (Sith ghost): must not throw
if (tick == 30) {
  try {
    var W = T("com.fiskmods.lightsabers.common.network.ALNetworkManager").wrapper;
    var PT = T("com.fiskmods.lightsabers.common.network.PacketTileAction");
    W.sendToServer(new PT(Q.lp, 0, 0, 0, 0));
    _o("AL sendToServer on the server thread: no exception");
  } catch (e) { _o("AL sendToServer EXC " + e); }
}

// ---- #337 AVP: what keeps a facehugger off aliens
if (tick == 50) {
  try {
    var lvl = server.overworld();
    var ids = [];
    R_.ENTITY_TYPE.entrySet().forEach(function (e) { var id = "" + e.getKey().location(); if (id.indexOf("avp:") == 0) ids.push(id); });
    _o("AVP entity types " + ids.length);
    var Sel = T("org.alien.common.entity.ai.selector.EntitySelectorParasitoid");
    var Pred = T("org.lib.common.predicate.Predicates");
    var MC = T("org.avp.common.config.ModelConfig");
    _o("AVP denyList size " + MC.getInstance().getParasites().denyList.size() + " sample " + Array.prototype.slice.call(MC.getInstance().getParasites().denyList.toArray(), 0, 6));
    var find = function (part) { var r = null; R_.ENTITY_TYPE.entrySet().forEach(function (e) { var id = "" + e.getKey().location(); if (r == null && id.indexOf(part) >= 0) r = e.getValue(); }); return r; };
    var tests = ["drone", "warrior", "facehugger", "chestburster", "marine", "yautja"];
    tests.forEach(function (n) {
      var t = find(n); if (t == null) { _o("AVP no type " + n); return; }
      var e = t.create(lvl); e.setPos(5.5, 120, 5.5); lvl.addFreshEntity(e);
      var le = T("legacyconnector.v1_12_2.net.minecraft.entity.Entity");
      var lv = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap ? T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(e) : null;
      var entry = null; try { entry = T("legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityRegistry").mcc$getEntryForInstance(lv); } catch (x) { entry = "EXC " + x; }
      _o("AVP " + n + " view " + (lv == null ? null : lv.getClass().getName()) + " entry " + entry + " IS_PARASITOID_TARGET " + (lv == null ? "?" : Pred.IS_PARASITOID_TARGET.test(lv)) + " selector " + (lv == null ? "?" : Sel.instance.test(lv)));
    });
  } catch (e) { _o("AVP probe EXC " + e); try { e.printStackTrace(); } catch (x) {} }
}

// ---- #144 Thaumcraft: node census over 400 generated chunks (types and modifiers; wild nodes are 1 per 25 chunks, special types 1 in 15)
if (tick >= 60 && (typeof NC === "undefined" || !NC.done)) {
  if (typeof NC === "undefined") { NC = { ring: 0, nodes: 0, types: {}, mods: {} }; }
  var lvl = server.overworld();
  if (NC.ring <= 6) {
    for (var cx = -NC.ring; cx <= NC.ring; cx++) for (var cz = -NC.ring; cz <= NC.ring; cz++) {
      if (Math.max(Math.abs(cx), Math.abs(cz)) != NC.ring) continue;
      var chunk = lvl.getChunk(cx + 40, cz + 40);
      var it = chunk.getBlockEntities().values().iterator();
      while (it.hasNext()) {
        var be = it.next();
        if (!(be instanceof T("org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity"))) continue;
        var lt = be.legacy();
        if (lt != null && lt instanceof T("thaumcraft.common.tiles.TileNode")) {
          NC.nodes++;
          var ty = String(lt.getNodeType()); NC.types[ty] = (NC.types[ty] || 0) + 1;
          var md = String(lt.getNodeModifier()); NC.mods[md] = (NC.mods[md] || 0) + 1;
        }
      }
    }
    NC.ring++;
  } else if (!NC.done) { NC.done = true; _o("TC nodes " + NC.nodes + " over " + ((2 * 6 + 1) * (2 * 6 + 1)) + " chunks; types " + JSON.stringify(NC.types) + " modifiers " + JSON.stringify(NC.mods)); }
}

// ---- #128 Portal Gun: the refreshTexturePacksScheduled write links (client call, so only the shim accessor is checked)
if (tick == 20) {
  try {
    var MCs = T("legacyconnector.v1_7_10.net.minecraft.client.Minecraft");
    _o("PG shim accessor present " + (MCs.class.getDeclaredMethods().filter ? "" : "") + Array.prototype.slice.call(MCs.class.getDeclaredMethods()).some(function (m) { return String(m.getName()) == "mcc$set$refreshTexturePacksScheduled"; }));
  } catch (e) { _o("PG check EXC " + e); }
}
