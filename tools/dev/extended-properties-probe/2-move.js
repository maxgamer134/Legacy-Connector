var o = "";
if (L18) o += P("far horse bothered", function () { var p = props(farH, EID); fld(p, "tolerance").setDouble(p, 0.4375); fld(p, "lastBotheredTime").setLong(p, 1234); level.setChunkForced(200, 200, false); return tol(farH); });
if (L18) o += P("dimension change", function () {
  var h = level.getEntity(nearId), nether = server.getLevel(T("net.minecraft.world.level.Level").NETHER); nether.setChunkForced(0, 0, true);
  var copy = T("net.minecraft.world.entity.EntityType").HORSE.create(level); copy.moveTo(6.5, 100, 6.5, 0, 0); copy.setNoGravity(true); copy.setNoAi(true); level.addFreshEntity(copy);
  var p = props(copy, EID); fld(p, "tolerance").setDouble(p, 0.3125);
  var DT = T("net.minecraft.world.level.portal.DimensionTransition"), V = T("net.minecraft.world.phys.Vec3");
  var there = copy.changeDimension(new DT(nether, new V(6.5, 100, 6.5), V.ZERO, 0, 0, DT.DO_NOTHING));
  return "same object=" + (there === copy) + " " + tol(there);
});
o += P("back from the End", function () {
  var before = BRG.wrap(sp1).getExtendedProperties("McJtyLibPreferencesProperties"); var old = sp1;
  sp1 = server.getPlayerList().respawn(sp1, true, RR.CHANGED_DIMENSION);
  return "new player=" + (old !== sp1) + " same properties=" + (before === BRG.wrap(sp1).getExtendedProperties("McJtyLibPreferencesProperties")) + "\n   " + pstate(sp1);
});
o += P("logout and login", function () {
  server.getPlayerList().remove(sp1); sp1 = realPlayer("Ext"); return pstate(sp1);
});
o += P("death", function () {
  sp2 = realPlayer("Dier"); setAll(sp2); var s = "alive: " + pstate(sp2);
  sp2.kill(); sp2 = server.getPlayerList().respawn(sp2, false, RR.KILLED); return s + "\n   respawned: " + pstate(sp2);
});
o;
