// #336 (1.12.2): fuel a Tier 1 rocket on a merged pad, put the player in it, ignite, fly to the atmosphere height (GC: y > 1200) and see what happens
// (planet selection / dimension transfer on a server). Prelude: LIBS="lib lib-rotary rig". Log prefix "LAUNCH336".
var X0 = 1300, Y0 = 150, Z0 = 1300;
function o(s) { log.info("LAUNCH336: " + s); }
if (typeof RP === "undefined") { RP = realPlayer("Dev"); RP.setGameMode(T("net.minecraft.world.level.GameType").CREATIVE); L.fp = function () { return RP; }; RK = null; RK_UUID = null; }
function findItem(pred) { var r = null; L.R.ITEM.keySet().forEach(function (k) { var s = ("" + k).toLowerCase(); if (r == null && pred(s)) r = L.R.ITEM.get(k); }); return r; }
function use(item, x, y, z) {
  var lv = L.lvl(), st = new L.IS(item); RP.setItemInHand(L.Hand.MAIN_HAND, st);
  return RP.gameMode.useItemOn(RP, lv, st, L.Hand.MAIN_HAND, new L.BHR(new L.Vec3(x + 0.5, y + 1, z + 0.5), L.Dir.UP, new L.BP(x, y, z), false));
}
function findRocket() {
  var found = null;
  server.getAllLevels().forEach(function (lv) {
    var AB = T("net.minecraft.world.phys.AABB");
    if (RK_UUID == null) { if (lv.dimension().location().toString() == "minecraft:overworld") { var es = lv.getEntities(null, new AB(X0 - 3, Y0 - 2, Z0 - 3, X0 + 6, Y0 + 12, Z0 + 6)); for (var i = 0; i < es.size(); i++) if (("" + L.R.ENTITY_TYPE.getKey(es.get(i).getType())) == "galacticraftcore:rocket_t1") found = es.get(i); } }
    else { var e = lv.getEntity(RK_UUID); if (e != null) found = e; }
  });
  return found;
}
var EB = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122");
if (tick == 0) { L.platform(X0 - 3, Y0, Z0 - 3, 12, 12, 8); RP.teleportTo(L.lvl(), X0 + 1.5, Y0 + 1, Z0 + 5.5, 0, 30); }
if (tick == 20) {
  var pad = findItem(function (s) { return s.indexOf("galacticraftcore:") == 0 && s.indexOf("landing") >= 0 && s.indexOf("full") < 0 && !/_\d+$/.test(s); });
  for (var x = 0; x < 3; x++) for (var z = 0; z < 3; z++) use(pad, X0 + x, Y0 - 1, Z0 + z);
}
if (tick == 100) {
  var rocket = findItem(function (s) { return s == "galacticraftcore:rocket_t1"; });
  o("place use=" + use(rocket, X0 + 1, Y0, Z0 + 1));
}
if (tick == 120) {
  try {
    var rk = findRocket(); RK_UUID = rk.getUUID();
    var w = EB.wrap(rk);
    var cl = w.getClass().getClassLoader();
    var GCF = cl.loadClass("micdoodle8.mods.galacticraft.core.GCFluids");
    var fluid = GCF.getField("fluidFuel").get(null);
    var FSc = Java.type("legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack"); var fs = new FSc(fluid, 2000);
    o("rocket " + rk + " fuel added=" + w.addFuel(fs, true) + " hasValidFuel=" + w.hasValidFuel() + " maxFuel=" + w.getMaxFuel());
    RP.teleportTo(L.lvl(), rk.getX(), rk.getY(), rk.getZ(), 0, 0);
    o("startRiding=" + RP.startRiding(rk, true) + " passengers=" + rk.getPassengers().size());
    w.timeUntilLaunch = 60;
    w.ignite();
    o("ignited launchPhase=" + w.launchPhase + " timeUntilLaunch=" + w.timeUntilLaunch);
  } catch (e) { o("EXC " + e); }
}
if (tick > 120 && (tick % 20 == 0 && (tick < 180 || tick > 200))) {
  try {
    var rk2 = findRocket();
    var dimOf = RP.level().dimension().location().toString();
    if (rk2 == null) o("t" + tick + " rocket GONE; player dim=" + dimOf + " pos=" + RP.getX().toFixed(1) + "," + RP.getY().toFixed(1) + "," + RP.getZ().toFixed(1) + " vehicle=" + RP.getVehicle());
    else { var w2 = EB.wrap(rk2); o("t" + tick + " rocket y=" + rk2.getY().toFixed(1) + " dim=" + rk2.level().dimension().location() + " phase=" + w2.launchPhase + " countdown=" + w2.timeUntilLaunch + " passengers=" + rk2.getPassengers().size() + "; player dim=" + dimOf + " vehicle=" + (RP.getVehicle() != null)); }
  } catch (e) { o("EXC2 " + e); }
}
if (tick == 200) { var rr = findRocket(); if (rr != null) { rr.setPos(rr.getX(), 1180, rr.getZ()); o("rocket moved to y=1180 (flight 150..1200 already shown at 20 blocks/s)"); } }
if (tick == 340) {
  // What the planet selection screen's "Launch" ends in on the server: the mod's own scheduled dimension change of the player (client packet case, here called directly).
  try {
    var lp = EB.wrap(RP);
    var cl2 = lp.getClass().getClassLoader();
    var moon = cl2.loadClass("micdoodle8.mods.galacticraft.core.util.ConfigManagerCore").getField("idDimensionMoon").getInt(null);
    var SDC = cl2.loadClass("micdoodle8.mods.galacticraft.core.wrappers.ScheduledDimensionChange");
    var sc = SDC.getConstructors()[0].newInstance(lp, moon);
    cl2.loadClass("micdoodle8.mods.galacticraft.core.tick.TickHandlerServer").getMethod("scheduleNewDimensionChange", SDC).invoke(null, sc);
    o("scheduled dimension change to moon id " + moon);
  } catch (e) { o("EXC3 " + e); }
}
if (tick > 360 && tick % 20 == 0) {
  try { var v = RP.getVehicle(); if (v != null) { var lw = EB.wrap(v); o("lander t" + tick + " y=" + v.getY() + " tickCount=" + v.tickCount + " delta=" + v.getDeltaMovement() + " onGround=" + v.onGround() + " noGrav=" + v.isNoGravity() + " removed=" + v.isRemoved() + " ticking=" + (v.level() != null) + " legacyMotionY=" + lw.motionY + " class=" + lw.getClass().getName() + " launchPhase=" + lw.launchPhase); } else o("lander: no vehicle"); } catch (e) { o("EXC4 " + e); }
}
L.run(tick);
