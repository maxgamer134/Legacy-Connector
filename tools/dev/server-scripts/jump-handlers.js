// Lets mobs jump on a server without players, so the mods' handlers of a jump and of the entity tick run (#483): a handler that throws shows as a failed
// jump, a mob the game stopped ticking as "not ticking". One line: SERVERSCRIPT: JUMPS <done>, failed <n>, mobs not ticking <n>.
var E = Java.type("net.minecraft.world.entity.EntityType");
if (tick == 0) {
  var level = server.overworld(), at = level.getSharedSpawnPos();
  G = { mobs: [], jumps: 0, failed: 0 };
  [E.PIG, E.COW, E.SHEEP, E.CHICKEN].forEach(function (type, i) {
    var mob = type.create(level);
    mob.setPersistenceRequired();
    mob.setInvulnerable(true);
    mob.setPos(at.getX() + 2 * i + 0.5, at.getY() + 1, at.getZ() + 0.5);
    level.addFreshEntity(mob);
    G.mobs.push(mob);
  });
}
if (tick >= 20 && tick < 120 && tick % 5 == 0) {
  G.mobs.forEach(function (mob) {
    try {
      mob.jumpFromGround();
      G.jumps++;
    } catch (e) {
      if (G.failed++ == 0) log.info("SERVERSCRIPT: a jump failed: " + e);
    }
  });
}
if (tick == 400) {
  var still = G.mobs.filter(function (mob) { return mob.isRemoved() || mob.tickCount < 50; }).length;
  log.info("SERVERSCRIPT: JUMPS " + G.jumps + ", failed " + G.failed + ", mobs not ticking " + still);
}
