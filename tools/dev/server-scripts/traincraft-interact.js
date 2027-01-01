// Traincraft interaction probe (#105): a vanilla dye right-clicked on a locomotive must paint it (the player must not board); a bucket must not mount either.
// run: ./gradlew runServerSubTest -PsubTestDir=run-tc -PautostopTicks=60 -PserverTickScriptFrom=100 -PserverTickScript=<abs path>
var __p = String(java.lang.System.getProperty("legacyconnector.serverTickScript")).split("\\").join("/");
load(__p.substring(0, __p.lastIndexOf("/") + 1) + "lib-reika.js");
var ENT = Java.type("net.minecraft.core.registries.BuiltInRegistries").ENTITY_TYPE;
var X = 100, Y = 60, Z = 100;
function legacyOf(e) { return Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge").wrap(e); }
function colorOf(e) { try { return String(legacyOf(e).getColor()); } catch (ex) { return "?" + ex; } }
function tryUse(e, id) {
  var p = fp();
  p.getInventory().setItem(Java.type('net.minecraft.world.entity.player.Inventory').class.getField('selected').getInt(p.getInventory()), modItem(id, 4));
  var before = colorOf(e);
  var r = "?";
  try { r = String(p.interactOn(e, Hand.MAIN_HAND)); } catch (ex) { r = "threw " + ex; }
  var left = p.getInventory().getSelected();
  var out = id + ": result=" + r + " color " + before + " -> " + colorOf(e) + " riding=" + (p.getVehicle() != null) + " left=" + left.getCount() + "x" + R.ITEM.getKey(left.getItem());
  if (p.getVehicle() != null) p.stopRiding();
  return out;
}
if (tick == 0) {
  flat(X - 6, Y, Z - 6, 30, 30, 8);
  "flat";
} else if (tick == 3) {
  var e = ENT.get(RL.parse("tc:loco_diesel_shunter")).create(lvl());
  e.setPos(X + 3.5, Y + 0.3, Z + 0.5);
  lvl().addFreshEntity(e);
  CART = e;
  fp().setPos(X + 3.5, Y + 0.3, Z + 2);
  "spawned";
} else if (tick == 8) {
  var out = [];
  var lg = legacyOf(CART);
  try { out.push("liveries=" + lg.getSpec().getLiveries() + " color=" + colorOf(CART)); } catch (ex) { out.push("spec " + ex); }
  ["minecraft:red_dye", "minecraft:blue_dye", "minecraft:white_dye", "minecraft:lava_bucket", "minecraft:water_bucket", "minecraft:bucket", "minecraft:coal"].forEach(function (id) { out.push(tryUse(CART, id)); });
  out.join("\n");
} else if (tick == 12) {
  // direct: what does the mod's own interactFirst answer, and what does it see (item class, damage, world side)
  var out2 = [];
  var lg2 = legacyOf(CART);
  var P = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge");
  ["minecraft:red_dye", "minecraft:blue_dye", "minecraft:coal", "minecraft:lava_bucket"].forEach(function (id) {
    var p = fp();
    p.getInventory().setItem(Java.type('net.minecraft.world.entity.player.Inventory').class.getField('selected').getInt(p.getInventory()), modItem(id, 4));
    var pl = P.wrap(p);
    var cur = pl.inventory.getCurrentItem();
    var r;
    try { r = lg2.interactFirst(pl); } catch (ex) { r = "threw " + ex; }
    out2.push(id + ": held=" + (cur == null ? "null" : cur.getItem().getClass().getName() + " dmg " + cur.getItemDamage()) + " interactFirst=" + r + " color=" + colorOf(CART) + " riding=" + (p.getVehicle() != null));
    if (p.getVehicle() != null) p.stopRiding();
  });
  out2.join("\n");
}
