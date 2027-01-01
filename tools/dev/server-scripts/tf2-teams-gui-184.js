// #184: teams and the NPC GUI. A player joins RED (scoreboard), a RED soldier is summoned: are they allies for TF2Util.isOnSameTeam (what
// the mod asks), does right-clicking the NPC (processInteract) open its GUI (FMLNetworkHandler.openGui -> a menu opens on the server player)?
// usage: LIBS=lib tools/dev/run-server-script.sh tools/dev/server-scripts/tf2-teams-gui-184.js 300 100 --fresh
var Vec3 = T("net.minecraft.world.phys.Vec3");
var EB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
function cmd(c) { var level = server.overworld(); server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level).withPosition(new Vec3(0.5, 150, 0.5)), c); }
if (typeof G === "undefined") {
  G = { n: 0, mobs: [] };
  cmd("forceload add -16 -16 16 16");
  cmd("fill -16 148 -16 16 148 16 minecraft:stone");
  cmd("fill -16 149 -16 16 160 16 minecraft:air");
  cmd("kill @e[type=!player]");
  G.player = realPlayer("Tester");
  G.player.teleportTo(0.5, 149, 8.5);
  G.player.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL);
  cmd("summon rafradek_tf2_weapons:" + (typeof MOB === "undefined" ? "soldier" : MOB) + " 0.5 149 0.5");
  "setup done";
} else {
  G.n++;
  var out = "";
  if (G.n == 60) {
    server.overworld().getAllEntities().forEach(function (e) { if (("" + e.getType().builtInRegistryHolder().key().location()).indexOf("tf2") >= 0 && G.mobs.length < 1) G.mobs.push(e); });
    var sb = server.getScoreboard();
    var names = []; sb.getPlayerTeams().forEach(function (t) { names.push(t.getName()); });
    out += "teams=" + names.join(",");
    G.mobs.forEach(function (m) { EB.existing(m).setEntTeam(0); EB.existing(m).setAttackTarget(null); });
    cmd("team join RED Tester");
  }
  if (G.n == 80 && G.mobs.length) {
    var m = G.mobs[0], l = EB.existing(m), p = EB.wrap(G.player);
    var CL = l.getClass().getClassLoader();
    var U = CL.loadClass("rafradek.TF2weapons.util.TF2Util");
    var EN = CL.loadClass("legacyconnector.v1_12_2.net.minecraft.entity.Entity");
    out += "npcTeam=" + l.getTeam() + " playerTeam=" + p.getTeam() + " sameObj=" + (l.getTeam() === p.getTeam()) + " isOnSameTeam=" + U.getMethod("isOnSameTeam", EN, EN).invoke(null, l, p)
      + " modernPlayerTeam=" + G.player.getTeam() + " scoreName=" + G.player.getScoreboardName();
    G.player.setPos(0.5, 149, 3.5);
    var hand = CL.loadClass("legacyconnector.v1_12_2.net.minecraft.util.EnumHand").getField("MAIN_HAND").get(null);
    out += " | interact=" + l.processInteract(p, hand) + " menu=" + G.player.containerMenu + " customer=" + l.getCustomer ;
  }
  if (G.n == 100) out += "menuAfter=" + G.player.containerMenu + " menuClass=" + G.player.containerMenu.getClass().getName();
  out;
}
