// #644 The Mists of RioV (1.6.4): a mod enchantment's own getTranslatedName shows in the modern name (Enchantment.getFullname), and a boss killed
// drops what its getDropItemId override says (bridge to getDropItem). Jar in run-subtest/mods/1.6.4 (RioV 2.2.3 + MoLanguage when it asks).
// Output lines start with RIOV644.
if (typeof G === "undefined") G = {};
if (tick == 5) {
  try {
    var E = Java.type("legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment");
    var B = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710");
    var Reg = Java.type("net.minecraft.core.registries.Registries");
    var ME = Java.type("net.minecraft.world.item.enchantment.Enchantment");
    var look = server.registryAccess().lookupOrThrow(Reg.ENCHANTMENT);
    var RK = Java.type("net.minecraft.resources.ResourceKey");
    var out = [];
    for (var i = 0; i < 256; i++) {
      var e = E.enchantmentsList[i];
      if (e == null || e.getClass().getName().indexOf("sheenrox82") < 0) continue;
      var id = B.modernId(e);
      var h = look.get(RK.create(Reg.ENCHANTMENT, id));
      var name = h.isPresent() ? "" + ME.getFullname(h.get(), 2).getString() : "no holder";
      out.push(e.getClass().getSimpleName() + " " + id + " legacy='" + e.getTranslatedName(2) + "' modern='" + name + "'");
    }
    log.info("RIOV644 enchantments: " + out.join(" | "));
  } catch (x) { log.info("RIOV644 enchantment check failed " + x); }
}
if (tick == 10) {
  try {
    var R = Java.type("net.minecraft.core.registries.BuiltInRegistries");
    var names = [];
    R.ENTITY_TYPE.keySet().forEach(function (k) { if (("" + k).indexOf("boss") >= 0 || ("" + k).indexOf("riov") == 0) names.push("" + k); });
    log.info("RIOV644 entity types: " + names.join(","));
    G.boss = names.filter(function (n) { return n.indexOf("cow") >= 0 && n.indexOf("boss") >= 0; })[0];
  } catch (x) { log.info("RIOV644 entity list failed " + x); }
}
if (tick == 20 && G.boss) {
  try {
    var lvl = server.overworld();
    var ET = Java.type("net.minecraft.core.registries.BuiltInRegistries").ENTITY_TYPE;
    var RL = Java.type("net.minecraft.resources.ResourceLocation");
    var BP = Java.type("net.minecraft.core.BlockPos");
    var t = ET.get(RL.parse(G.boss));
    var ent = t.create(lvl);
    ent.moveTo(0.5, 100, 0.5);
    lvl.addFreshEntity(ent);
    G.ent = ent;
    log.info("RIOV644 spawned " + G.boss + " " + ent);
  } catch (x) { log.info("RIOV644 spawn failed " + x); }
}
if (tick == 40 && G.ent) {
  try {
    G.ent.kill();
    log.info("RIOV644 killed");
  } catch (x) { log.info("RIOV644 kill failed " + x); }
}
if (tick == 80 && G.ent) {
  try {
    var AABB = Java.type("net.minecraft.world.phys.AABB");
    var items = server.overworld().getEntitiesOfClass(Java.type("net.minecraft.world.entity.item.ItemEntity").class, new AABB(-20, 60, -20, 20, 140, 20));
    var d = [];
    items.forEach(function (i) { d.push("" + i.getItem()); });
    log.info("RIOV644 drops: " + d.join(", "));
  } catch (x) { log.info("RIOV644 drops failed " + x); }
}
