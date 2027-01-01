// IC2 Classic 1.12.2 (#233): recipes whose result is an ic2 shovel/spade/saber/mower item (the report: bronze shovel without recipe), then the boat float probe below.
var RR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
if (tick == 5) {
  var rm = server.getRecipeManager();
  var n = 0, shovels = [];
  rm.getRecipes().forEach(function (h) {
    var r = h.value();
    var res = r.getResultItem(server.registryAccess());
    var id = "" + RR.ITEM.getKey(res.getItem());
    if (id.indexOf("ic2:") == 0 && /shovel|spade|saber|mow|bronze/.test(id)) shovels.push(id + " <- " + h.id());
  });
  log.info("RECIPEPROBE: " + shovels.length + " " + shovels.join(" | "));
  var ids = [];
  RR.ITEM.keySet().forEach(function (k) { var s = "" + k; if (s.indexOf("ic2:") == 0 && /shovel|spade|bronze/.test(s)) ids.push(s); });
  log.info("RECIPEPROBE items: " + ids.join(","));
}
// Boat float probe (#233, IC2 Classic 1.12.2): builds a stone-bottomed pool two blocks deep high in the sky, spawns each entity type whose id
// contains "boat" (plus the vanilla oak boat) in it and logs its height over time. Output lines start with BOATPROBE.
var R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var BP = Java.type("net.minecraft.core.BlockPos");
var Blocks = Java.type("net.minecraft.world.level.block.Blocks");
function out(s) { log.info("BOATPROBE: " + s); }
var types = [];
if (tick == 30) {
  var lvl = server.overworld();
  lvl.getChunk(0, 0); lvl.getChunk(2, 0); lvl.getChunk(-2, 0);
  R.ENTITY_TYPE.entrySet().forEach(function (e) {
    var id = "" + e.getKey().location();
    if (id.indexOf("boat") >= 0 && id.indexOf("chest") < 0 && (id.indexOf("ic2") == 0 || id == "minecraft:oak_boat")) types.push(e.getValue());
  });
  gtypes = types;
  out("TYPES " + types.map(function (t) { return "" + R.ENTITY_TYPE.getKey(t); }).join(","));
  var base = 200;
  for (var i = 0; i < types.length; i++) {
    var cx = i * 8;
    for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) {
      lvl.setBlock(new BP(cx + x, base, z), Blocks.STONE.defaultBlockState(), 3);
      lvl.setBlock(new BP(cx + x, base + 1, z), Blocks.WATER.defaultBlockState(), 3);
      lvl.setBlock(new BP(cx + x, base + 2, z), Blocks.WATER.defaultBlockState(), 3);
    }
    var ent = types[i].create(lvl);
    if (ent == null) { out("create failed " + R.ENTITY_TYPE.getKey(types[i])); continue; }
    ent.setPos(cx + 0.5, base + 3.2, 0.5);
    lvl.addFreshEntity(ent);
    out("spawned " + R.ENTITY_TYPE.getKey(types[i]) + " at " + ent.getY());
  }
}
if (tick == 60 || tick == 100 || tick == 150) {
  var lvl = server.overworld();
  var ts = (typeof gtypes === 'undefined') ? [] : gtypes;
  for (var i = 0; i < ts.length; i++) {
    var l = lvl.getEntities(ts[i], new (Java.type("net.minecraft.world.phys.AABB"))(i * 8 - 3, 190, -3, i * 8 + 4, 215, 4), function (e) { return true; });
    l.forEach(function (e) { out("tick " + tick + " " + R.ENTITY_TYPE.getKey(e.getType()) + " y=" + e.getY() + " minY=" + e.getBoundingBox().minY + " maxY=" + e.getBoundingBox().maxY + " h=" + e.getBbHeight()); });
  }
}

// ---- worker g2 additions: IC2 Classic Nano saber / mower toggle (#233) and NTM-CE radiation (#114). Lines start with G2PROBE.
function g2(s) { log.info("G2PROBE: " + s); }
var G2_MS = Java.type("net.minecraft.world.item.ItemStack");
var G2_St = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
var G2_RL = Java.type("net.minecraft.resources.ResourceLocation");
var G2_WB = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122");
function g2held(fp, hand) {
  var held = fp.getItemInHand(hand);
  var v = G2_St.fromModern(held);
  return "" + R.ITEM.getKey(held.getItem()) + " meta=" + v.getMetadata() + " tag=" + v.getTagCompound();
}
if (tick == 200) {
  try {
    var lvl = server.overworld();
    var fp = Java.type("net.neoforged.neoforge.common.util.FakePlayerFactory").getMinecraft(lvl);
    var IH = Java.type("net.minecraft.world.InteractionHand");
    var EI = Java.type("ic2.api.item.ElectricItem");
    var ids = [];
    R.ITEM.keySet().forEach(function (k) { var s = "" + k; if (s.indexOf("ic2:") == 0 && /mow|saber/.test(s)) ids.push(s); });
    g2("toggle candidates " + ids.join(","));
    ids.forEach(function (id) {
      try {
        var item = R.ITEM.get(G2_RL.parse(id));
        var view = G2_St.fromModern(new G2_MS(item));
        EI.manager.charge(view, 1.0e9, 2147483647, true, false);
        var ms = G2_St.toModern(view);
        fp.setItemInHand(IH.MAIN_HAND, ms);
        g2(id + " before: " + g2held(fp, IH.MAIN_HAND));
        for (var i = 0; i < 3; i++) {
          var r = fp.getItemInHand(IH.MAIN_HAND).use(lvl, fp, IH.MAIN_HAND);
          g2(id + " use#" + i + " result=" + r.getResult() + " held: " + g2held(fp, IH.MAIN_HAND));
        }
      } catch (e) { g2(id + " ERR " + e); }
    });
  } catch (e) { g2("toggle ERR " + e); }
}
if (tick == 230) {
  try {
    var lvl = server.overworld();
    lvl.getChunk(0, 0);
    var GC = Java.type("com.hbm.config.GeneralConfig");
    g2("NTM enableRads=" + GC.enableRads + " advancedRadiation=" + GC.advancedRadiation);
    var CRM = Java.type("com.hbm.handler.radiation.ChunkRadiationManager");
    var ws = G2_WB.wrap(lvl);
    var LBP = Java.type("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
    var p = new LBP(8, 70, 8);
    g2("provider chunk(0,0) loaded=" + (ws.getChunkProvider().getLoadedChunk(0, 0) != null) + " rad before=" + CRM.proxy.getRadiation(ws, p));
    CRM.proxy.incrementRad(ws, p, 1000.0);
    g2("rad right after increment=" + CRM.proxy.getRadiation(ws, p));
    gG2ws = ws; gG2p = p; gG2crm = CRM;
  } catch (e) { g2("radiation ERR " + e); }
}
if (tick == 250 || tick == 300 || tick == 340) {
  try { g2("tick " + tick + " rad=" + gG2crm.proxy.getRadiation(gG2ws, gG2p)); } catch (e) { g2("radiation read ERR " + e); }
}
