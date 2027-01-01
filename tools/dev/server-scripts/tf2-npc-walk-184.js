// #184: do TF2 NPCs get stuck in grass or mid-air? A RED and a BLU soldier 25 blocks apart over a field of short grass / tall grass / ferns
// with a 2-block ledge in the middle: they should walk towards each other. Prints positions and path state every 40 ticks.
// usage: LIBS=lib tools/dev/run-server-script.sh tools/dev/server-scripts/tf2-npc-walk-184.js 700 100 --fresh   (MOBA / MOBB name the mobs)
var Vec3 = T("net.minecraft.world.phys.Vec3");
var EB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
function cmd(c) { var level = server.overworld(); server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPosition(new Vec3(0.5, 150, 0.5)), c); }
if (typeof F === "undefined") {
  F = { n: 0, mobs: [] };
  var A = typeof MOBA === "undefined" ? "soldier" : MOBA, B = typeof MOBB === "undefined" ? "soldier" : MOBB;
  cmd("forceload add -32 -32 32 32");
  cmd("fill -30 140 -30 30 148 30 minecraft:stone");
  cmd("fill -30 149 -30 30 149 30 minecraft:grass_block");
  cmd("fill -30 150 -30 30 160 30 minecraft:air");
  cmd("fill -30 150 -30 30 150 30 minecraft:short_grass replace minecraft:air");
  cmd("fill -9 150 -30 -5 151 30 minecraft:tall_grass replace minecraft:short_grass");
  cmd("fill 5 150 -30 9 150 30 minecraft:fern replace minecraft:short_grass");
  cmd("fill -1 150 -30 1 150 30 minecraft:stone");
  cmd("fill -2 152 -30 2 152 30 minecraft:air");
  cmd("difficulty normal");
  cmd("kill @e[type=!player]");
  cmd("summon rafradek_tf2_weapons:" + A + " -12.5 150 0.5");
  cmd("summon rafradek_tf2_weapons:" + B + " 12.5 150 0.5");
  "spawned";
} else {
  F.n++;
  var out = "";
  if (F.n == 50) {
    server.overworld().getAllEntities().forEach(function (e) { if (("" + e.getType().builtInRegistryHolder().key().location()).indexOf("rafradek_tf2_weapons") == 0 && F.mobs.length < 2) F.mobs.push(e); });
    F.mobs.forEach(function (m, i) { var l = EB.existing(m); l.setEntTeam(i); l.setAttackTarget(null); });
    F.last = {};
  }
  if (F.n > 50 && F.n % 40 == 0) {
    F.mobs.forEach(function (m) {
      var nav = m.getNavigation();
      out += "\n  id" + m.getId() + " pos=" + m.getX().toFixed(1) + "," + m.getY().toFixed(2) + "," + m.getZ().toFixed(1) + " onGround=" + m.onGround() + " hp=" + m.getHealth() + " target=" + (m.getTarget() ? m.getTarget().getId() : "-") + " navDone=" + nav.isDone() + " path=" + (nav.getPath() ? nav.getPath().getNodeCount() + "@" + nav.getPath().getNextNodeIndex() : "-") + " v=" + m.getDeltaMovement().x.toFixed(3) + "," + m.getDeltaMovement().y.toFixed(3) + "," + m.getDeltaMovement().z.toFixed(3) + " nav=" + nav.getClass().getSimpleName();
    });
    out = "t=" + F.n + out;
  }
  out;
}
