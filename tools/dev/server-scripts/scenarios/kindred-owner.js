// #113: a tamed Kindred Legacy mob exposes its owner to modern commands and keeps it across save and reload.
// usage: LIBS=lib tools/dev/run-server-script.sh kindred-owner 300 100   (Kindred Legacy jar in run-subtest/mods/1.12.2)
if (typeof KO === "undefined") KO = { stage: 0 };
if (KO.stage === 0 && tick >= 50) {
  KO.stage = 1;
  KO.sp = realPlayer("koowner");
  var lvl = server.overworld();
  var BR = T("net.minecraft.core.registries.BuiltInRegistries");
  var type = null;
  BR.ENTITY_TYPE.keySet().forEach(function (k) { if (("" + k).indexOf("kindredlegacy:") == 0 && ("" + k).indexOf("umbreon") >= 0 && !type) type = BR.ENTITY_TYPE.get(k); });
  KO.sp.teleportTo(lvl, 0.5, 100, 0.5, 0, 0);
  KO.type = type;
  KO.mob = type.create(lvl);
  KO.mob.moveTo(3.5, 100, 3.5, 0, 0);
  lvl.addFreshEntity(KO.mob);
  var lp = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(KO.sp);
  KO.mob.mcc$legacy().setTamedBy(lp);
  log.info("KO owner(legacy)=" + KO.mob.mcc$legacy().getOwner() + " ownerUUID(modern)=" + KO.mob.getOwnerUUID() + " player=" + KO.sp.getUUID());
}
if (KO.stage === 1 && tick >= 60) {
  KO.stage = 2;
  var CT = T("net.minecraft.nbt.CompoundTag");
  var tag = new CT();
  KO.mob.saveWithoutId(tag);
  log.info("KO saved Owner=" + tag.get("Owner") + " OwnerUUID=" + tag.get("OwnerUUID") + " tame keys=" + tag.getAllKeys());
  var lvl = server.overworld();
  var m2 = KO.type.create(lvl);
  m2.load(tag);
  lvl.addFreshEntity(m2);
  log.info("KO reloaded ownerUUID(modern)=" + m2.getOwnerUUID() + " legacy owner=" + m2.mcc$legacy().getOwner() + " tamed=" + m2.mcc$legacy().isTamed());
  var res = server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPosition(m2.position()).withLevel(lvl), "execute as @e[type=" + ("" + KO.type.builtInRegistryHolder().key().location()) + ",limit=1] on owner run say OWNERFOUND");
  log.info("KO execute on owner run");
}
