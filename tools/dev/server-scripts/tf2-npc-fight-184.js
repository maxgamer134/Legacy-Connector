// #184: a RED and a BLU TF2 mercenary 10 blocks apart in the open: do they target each other, fire and deal damage? (no player)
// usage: LIBS=lib tools/dev/run-server-script.sh tools/dev/server-scripts/tf2-npc-fight-184.js 500 100   (TF2 Stuff Reloaded in run-subtest/mods/1.12.2)
// MOBA / MOBB (globals before the script) pick the entity names, default soldier vs soldier.
var Vec3 = T("net.minecraft.world.phys.Vec3");
var EB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
function cmd(c) { var level = server.overworld(); server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPosition(new Vec3(0.5, 150, 0.5)), c); }
if (typeof F === "undefined") {
  F = { n: 0, mobs: [] };
  var A = typeof MOBA === "undefined" ? "soldier" : MOBA, B = typeof MOBB === "undefined" ? "soldier" : MOBB;
  cmd("forceload add -16 -16 16 16");
  cmd("fill -16 148 -16 16 148 16 minecraft:stone");
  cmd("fill -16 149 -16 16 160 16 minecraft:air");
  cmd("difficulty normal");
  cmd("kill @e[type=!player]");
  var before = {};
  server.overworld().getAllEntities().forEach(function (e) { before[e.getId()] = 1; });
  cmd("summon rafradek_tf2_weapons:" + A + " -5.5 149 0.5");
  cmd("summon rafradek_tf2_weapons:" + B + " 5.5 149 0.5");
  server.overworld().getAllEntities().forEach(function (e) { if (!before[e.getId()] && ("" + e.getType().builtInRegistryHolder().key().location()).indexOf("tf2") >= 0 && F.mobs.length < 0) F.mobs.push(e); });
  "spawned " + F.mobs.length;
} else {
  F.n++;
  var out = "";
  if (F.n == 100) server.overworld().getAllEntities().forEach(function (e) { if (("" + e.getType().builtInRegistryHolder().key().location()).endsWith(":" + (typeof MOBA === "undefined" ? "soldier" : MOBA)) && F.mobs.length < 2) F.mobs.push(e); });
  if (F.n == 101) F.mobs.forEach(function (m, i) { var l = EB.existing(m); l.setEntTeam(i); l.setAttackTarget(null); });
  if (F.n % 20 == 0) {
    F.mobs.forEach(function (m) {
      var l = EB.existing(m);
      if (l == null || l.tasks == null || l.targetTasks == null || l.tasks.mcc$get$taskEntries() == null || l.targetTasks.mcc$get$taskEntries() == null) { out += "\n  " + m.getId() + " no legacy view/tasks " + l + (l ? " tasks=" + l.tasks + " tgt=" + l.targetTasks : ""); return; }
      var run = [], it = l.tasks.mcc$get$taskEntries().iterator();
      while (it.hasNext()) { var g = it.next(); if (g.using) run.push("" + g.action.getClass().getSimpleName()); }
      var tr = [], it2 = l.targetTasks.mcc$get$taskEntries().iterator();
      while (it2.hasNext()) { var g2 = it2.next(); if (g2.using) tr.push("" + g2.action.getClass().getSimpleName()); }
      var dx = "";
      try {
        var tg = l.getAttackTarget(), it0 = l.getHeldItemMainhand().getItem();
        var CL = l.getClass().getClassLoader();
        var Cap = CL.loadClass("rafradek.TF2weapons.TF2weapons").getField("WEAPONS_CAP").get(null);
        var st = l.getCapability(Cap, null);
        var U = CL.loadClass("rafradek.TF2weapons.util.TF2Util"), WD = CL.loadClass("rafradek.TF2weapons.util.WeaponData");
        var EL = CL.loadClass("legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase");
        var ci = U.getMethod("canInteract", EL).invoke(null, l);
        var wd = WD.getMethod("getCapability", l.getHeldItemMainhand().getClass()).invoke(null, l.getHeldItemMainhand());
        var m1 = m.getMainHandItem();
        var s1 = l.getHeldItemMainhand(); var m2 = m.getMainHandItem(); var s2 = l.getHeldItemMainhand(); var m3 = m.getMainHandItem();
        dx += " modernSame=" + (m1 === m2) + "/" + (m2 === m3) + " tag=" + s1.getTagCompound() + " count=" + s1.getCount() + " meta=" + s1.getMetadata();
        var wd2 = WD.getMethod("getCapability", s1.getClass()).invoke(null, s2);
        dx += " sameStack=" + (s1 === s2) + " sameCap=" + (wd === wd2) + " stack=" + s1.getClass().getName();
        dx += " active=" + WD.getMethod("getCapability", s1.getClass()).invoke(null, s1).active;
        dx += " canInteract=" + ci + " wdActive=" + wd.active + " fire1Cool=" + wd.fire1Cool + " ticksTotal=" + st.ticksTotal + " age=" + l.ticksExisted + " state=" + st.state + " ammo=" + l.getAmmo() + " clip=" + (it0.getClip ? it0.getClip(l.getHeldItemMainhand()) : "?") + " canSee=" + (tg ? l.getEntitySenses().canSee(tg) : "-") + " ammoOk=" + (tg ? it0.isAmmoSufficient(l.getHeldItemMainhand(), l, true) : "-") + " shouldFire=" + (tg ? it0.shouldEntityFire(l.getHeldItemMainhand(), l, tg) : "-");
      } catch (e) { dx = " dx-exc " + e; }
      out += "\n  " + m.getId() + dx + " team=" + (l.getEntTeam ? l.getEntTeam() : "?") + " hp=" + m.getHealth() + " target=" + (m.getTarget() ? m.getTarget().getId() : "-") + " held=" + m.getMainHandItem() + " pos=" + m.blockPosition().toShortString() + " tasks=" + run.join(",") + " tgt=" + tr.join(",");
    });
    var cnt = {}; server.overworld().getAllEntities().forEach(function (e) { var k = "" + e.getType().builtInRegistryHolder().key().location(); cnt[k] = (cnt[k] || 0) + 1; });
    var parts = []; for (var k in cnt) parts.push(k.replace("rafradek_tf2_weapons:", "") + "=" + cnt[k]);
    out = "t=" + F.n + " ents[" + parts.join(",") + "]" + out;
  }
  out;
}
