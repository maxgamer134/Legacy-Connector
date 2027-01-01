// #336/#666: a rocket placed the mod's own way (rocket item on a merged 3x3 landing pad, real server player) must survive an entity save and load (what a chunk save does).
var X0 = 1300, Y0 = 150, Z0 = 1300;
if (typeof RP === "undefined") { RP = realPlayer("Dev"); RP.setGameMode(T("net.minecraft.world.level.GameType").CREATIVE); L.fp = function () { return RP; }; ROCKET_DONE = false; }
function findItem(pred) { var r = null; L.R.ITEM.keySet().forEach(function (k) { var s = ("" + k).toLowerCase(); if (r == null && pred(s)) r = L.R.ITEM.get(k); }); return r; }
function use(item, x, y, z) {
  var lv = L.lvl(), st = new L.IS(item); RP.setItemInHand(L.Hand.MAIN_HAND, st);
  return RP.gameMode.useItemOn(RP, lv, st, L.Hand.MAIN_HAND, new L.BHR(new L.Vec3(x + 0.5, y + 1, z + 0.5), L.Dir.UP, new L.BP(x, y, z), false));
}
if (tick == 0) { L.platform(X0 - 3, Y0, Z0 - 3, 12, 12, 8); RP.teleportTo(L.lvl(), X0 + 1.5, Y0 + 1, Z0 + 5.5, 0, 30); }
if (tick == 20) {
  var pad = findItem(function (s) { return s.indexOf("galacticraftcore:") == 0 && s.indexOf("landing") >= 0 && s.indexOf("full") < 0 && !/_\d+$/.test(s); });
  for (var x = 0; x < 3; x++) for (var z = 0; z < 3; z++) use(pad, X0 + x, Y0 - 1, Z0 + z);
}
if (tick == 100 && !ROCKET_DONE) {
  ROCKET_DONE = true;
  var lv = L.lvl();
  var rocket = findItem(function (s) { return s == "galacticraftcore:rocket_t1"; });
  var res = use(rocket, X0 + 1, Y0, Z0 + 1);
  var AB = T("net.minecraft.world.phys.AABB");
  var es = lv.getEntities(null, new AB(X0 - 3, Y0 - 2, Z0 - 3, X0 + 6, Y0 + 12, Z0 + 6));
  L.say("rocket use=" + res + " entities=" + es.size());
  for (var i = 0; i < es.size(); i++) {
    var e = es.get(i);
    var tag = new (T("net.minecraft.nbt.CompoundTag"))();
    var ok = e.save(tag);
    L.say("entity " + L.R.ENTITY_TYPE.getKey(e.getType()) + " saved=" + ok + " tagSize=" + tag.size() + " keys=" + tag.getAllKeys());
    if (ok) {
      var ET = T("net.minecraft.world.entity.EntityType");
      var back = ET.create(tag, lv);
      L.say("reloaded " + (back.isPresent() ? back.get() + " rocketType=" + T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(back.get()).rocketType : "EMPTY"));
    }
  }
}
L.run(tick);
