// AbyssalCraft 1.12.2, second survival pass (#133): the mod's explosion below y=0, the plagues applied to mobs and cured with the antidote,
// armour and tool numbers on a mob. Run after abyssalcraft-survival.js (which sets G up):
//   LIBS="lib abyssalcraft-survival" tools/dev/run-server-script.sh tools/dev/server-scripts/abyssalcraft-survival2.js 600 100 --fresh
// Controls: the same explosion at y=100 (must remove blocks, else the y=-30 result means nothing), the zombie without armour (armour value 2)
// and the plain pig (keeps full health). The mobs' chunks are force-loaded and each mob's tickCount is printed: 0 means nothing was measured.
// Not run since the control, the forced chunks and the armour ids were added. Output lines start with ABY:.
var RL12 = function (s) { return new (T("legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation"))(s); };
var wrap = function (e) { return T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(e); };
function mob(type, dx, dz) {
  var e = BR.ENTITY_TYPE.get(RLc.parse(type)).create(G.lvl);
  e.moveTo(G.x + dx + 0.5, G.y, G.z + dz + 0.5, 0, 0);
  e.setNoAi(true); e.setPersistenceRequired();
  G.lvl.addFreshEntity(e);
  return e;
}
function stack(id) { return new (T("net.minecraft.world.item.ItemStack"))(BR.ITEM.get(RLc.parse(id))); }
function countAir(x0, y0, z0) {
  var n = 0;
  for (var x = -3; x <= 3; x++) for (var y = -3; y <= 3; y++) for (var z = -3; z <= 3; z++) if (G.lvl.getBlockState(new BPc(x0 + x, y0 + y, z0 + z)).isAir()) n++;
  return n;
}
function explode(y) {
  var stone = T("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState();
  for (var x = -6; x <= 6; x++) for (var dy = -6; dy <= 6; dy++) for (var z = -6; z <= 6; z++) G.lvl.setBlock(new BPc(G.x + x, y + dy, G.z + z), stone, 2);
  var X = T("com.shinoow.abyssalcraft.common.world.ACExplosion");
  var ex = new X(G.lw, null, G.x + 0.5, y, G.z + 0.5, 6, false, false);
  ex.doExplosionA();
  ex.doExplosionB(true);
  return "air right after " + countAir(G.x, y, G.z) + ", listed blocks " + ex.getAffectedBlockPositions().size();
}
if (tick == 150) {
  for (var cx = 0; cx <= 4; cx++) for (var cz = -1; cz <= 4; cz++) G.lvl.setChunkForced(cx, cz, true);
  step("explosion control at y=100", function () { return explode(100); });
  step("explosion below y=0", function () { return explode(-30); });
}
if (tick == 160) {
  step("plague setup", function () {
    var P = T("legacyconnector.v1_12_2.net.minecraft.potion.Potion");
    var PE = T("legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect");
    G.pigs = {};
    var i = 0;
    ["control", "cplague", "dplague", "cured"].forEach(function (n) {
      var m = mob("minecraft:pig", -6 + 4 * i++, 8);
      G.pigs[n] = m;
      var id = n == "dplague" ? "abyssalcraft:dplague" : "abyssalcraft:cplague";
      if (n != "control") wrap(m).addPotionEffect(new PE(P.REGISTRY.getObject(RL12(id)), 2000, 0));
    });
    var o = [];
    for (var k in G.pigs) o.push(k + " effects=" + G.pigs[k].getActiveEffects().size() + " hp=" + G.pigs[k].getHealth());
    return o.join("; ");
  });
  step("armour and tools", function () {
    var Slot = T("net.minecraft.world.entity.EquipmentSlot");
    G.zombies = {};
    var i = 0;
    // item id prefixes: coralium "cor", abyssalnite "a"
    ["none", "cor", "dreadium", "ethaxium", "a"].forEach(function (n) {
      var z = mob("minecraft:zombie", -8 + 4 * i++, -9);
      G.zombies[n] = z;
      if (n == "none") return;
      [["helmet", Slot.HEAD], ["chestplate", Slot.CHEST], ["leggings", Slot.LEGS], ["boots", Slot.FEET]].forEach(function (p) {
        var names = { helmet: ["helmet"], chestplate: ["plate", "chestplate"], leggings: ["legs", "leggings"], boots: ["boots"] }[p[0]];
        for (var j = 0; j < names.length; j++) {
          var ids = [n + names[j], n + "_" + names[j]];
          for (var q = 0; q < 2; q++) { var st = stack("abyssalcraft:" + ids[q]); if (!st.isEmpty()) { z.setItemSlot(p[1], st); return; } }
        }
        out("no " + n + " " + p[0] + " id found");
      });
    });
    var stone = T("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState();
    ["corpickaxe", "coralium_pickaxe", "dreadiumpickaxe", "dreadium_pickaxe", "ethaxiumpickaxe", "ethaxium_pickaxe"].forEach(function (n) {
      var st = stack("abyssalcraft:" + n);
      if (!st.isEmpty()) out("tool " + n + " speed on stone " + st.getDestroySpeed(stone) + " correct=" + st.isCorrectToolForDrops(stone) + " durability " + st.getMaxDamage());
    });
  });
}
if (tick == 300) {
  step("explosion result", function () { return "air of 343: control " + countAir(G.x, 100, G.z) + ", below y=0 " + countAir(G.x, -30, G.z); });
  step("plague result", function () {
    var o = [];
    for (var k in G.pigs) o.push(k + " ticks=" + G.pigs[k].tickCount + " effects=" + G.pigs[k].getActiveEffects().size() + " hp=" + G.pigs[k].getHealth() + " alive=" + G.pigs[k].isAlive());
    return o.join("; ");
  });
  step("antidote", function () {
    var st = stack("abyssalcraft:antidote");
    if (st.isEmpty()) st = stack("abyssalcraft:coraliumantidote");
    var names = [];
    BR.ITEM.keySet().forEach(function (k) { if (("" + k).indexOf("abyssalcraft:") == 0 && ("" + k).indexOf("antidote") >= 0) names.push("" + k); });
    out("antidote items " + names);
    if (names.length == 0) return "no antidote item";
    var m = G.pigs.cured;
    var LIS = T("legacyconnector.v1_12_2.net.minecraft.item.ItemStack");
    var I = T("legacyconnector.v1_12_2.net.minecraft.item.Item");
    var res = [];
    names.forEach(function (n) {
      var item = I.getByNameOrId(n);
      for (var meta = 0; meta < 2; meta++) item.onItemUseFinish(new LIS(item, 1, meta), G.lw, wrap(m));
      res.push(n + " -> effects=" + m.getActiveEffects().size());
    });
    return res.join(", ");
  });
  step("armour result", function () {
    var o = [];
    for (var k in G.zombies) o.push(k + " ticks=" + G.zombies[k].tickCount + " armor=" + G.zombies[k].getArmorValue() + " effects=" + G.zombies[k].getActiveEffects().size());
    return o.join("; ");
  });
}
