// #694: which legacy World calls refuse or clamp a negative y? A structure builder (Too Much TnT) works at y -60 on a flat world.
// run: ./gradlew runServerSubTest -PsubTestDir=<dir> -PautostopTicks=40 -PserverTickScriptFrom=100 -PserverTickScript=<abs path>   (server.properties: level-type=flat)
var __p = String(java.lang.System.getProperty("legacyconnector.serverTickScript")).split("\\").join("/");
load(__p.substring(0, __p.lastIndexOf("/") + 1) + "lib-reika.js");
var WB = { wrap: function (l) { return Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$wrap(l); } };
var EB = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge");
var LB = Java.type("legacyconnector.v1_7_10.net.minecraft.init.Blocks");
var X = 200, Z = 200;
function chk(name, fn, want) {
  var got;
  try { got = String(fn()); } catch (ex) { got = "threw " + ex; }
  return (got == String(want) ? "ok     " : "DIFFERS") + " " + name + " = " + got + (got == String(want) ? "" : " (1.7.10 gives " + want + ")");
}
if (tick == 2) {
  var min = lvl().getMinBuildHeight(), max = lvl().getMaxBuildHeight();
  var w = WB.wrap(lvl());
  // solid floor y min..-61 (superflat already has it); clear -60..-50 to air
  for (var y = -60; y <= -40; y++) for (var dx = 0; dx < 8; dx++) for (var dz = 0; dz < 8; dz++) lvl().setBlock(bp(X + dx, y, Z + dz), Blocks.AIR.defaultBlockState(), 2);
  var Y = -60, out = ["min=" + min + " max=" + max];
  out.push(chk("getBlock(-60) air", function () { return w.getBlock(X, Y, Z) == LB.air; }, true));
  out.push(chk("setBlock(x,-60,z,stone)", function () { return w.setBlock(X, Y, Z, LB.stone); }, true));
  out.push(chk("  modern state stone", function () { return lvl().getBlockState(bp(X, Y, Z)).is(Blocks.STONE); }, true));
  out.push(chk("getBlock(-60) stone", function () { return w.getBlock(X, Y, Z) == LB.stone; }, true));
  out.push(chk("isAirBlock(-60) over stone", function () { return w.isAirBlock(X, Y, Z); }, false));
  out.push(chk("isAirBlock(-59)", function () { return w.isAirBlock(X, Y + 1, Z); }, true));
  out.push(chk("setBlock with meta+flags (log, 4, 2)", function () { return w.setBlock(X + 1, Y, Z, LB.log, 4, 2); }, true));
  out.push(chk("  getBlockMetadata", function () { return w.getBlockMetadata(X + 1, Y, Z); }, 4));
  out.push(chk("setBlockMetadataWithNotify(8)", function () { return w.setBlockMetadataWithNotify(X + 1, Y, Z, 8, 3); }, true));
  out.push(chk("  getBlockMetadata", function () { return w.getBlockMetadata(X + 1, Y, Z); }, 8));
  out.push(chk("setBlock(-64) bedrock layer (just inside)", function () { return w.setBlock(X + 2, min, Z, LB.stone); }, true));
  out.push(chk("getBlock(min-1) is bedrock (1.7 floor)", function () { return w.getBlock(X + 2, min - 1, Z) == LB.bedrock; }, true));
  out.push(chk("blockExists(-60)", function () { return w.blockExists(X, Y, Z); }, true));
  out.push(chk("blockExists(-200)", function () { return w.blockExists(X, -200, Z); }, "?"));
  out.push(chk("getHeightValue(x,z) (stone column -60)", function () { return w.getHeightValue(X, Z); }, -59));
  out.push(chk("getTopSolidOrLiquidBlock", function () { return w.getTopSolidOrLiquidBlock(X, Z); }, -59));
  out.push(chk("getHeightValue open column", function () { return w.getHeightValue(X + 4, Z + 4); }, "-61 on flat (grass top at -61, +1)"));
  out.push(chk("canBlockSeeTheSky(-59 above stone)", function () { return w.canBlockSeeTheSky(X, Y + 1, Z); }, true));
  out.push(chk("canBlockSeeTheSky(-60 inside stone)", function () { return w.canBlockSeeTheSky(X, Y, Z); }, false));
  out.push(chk("getHeight()", function () { return w.getHeight(); }, max));
  out.push(chk("getActualHeight()", function () { return w.getActualHeight(); }, max));
  out.push(chk("isBlockNormalCubeDefault(-60)", function () { return w.isBlockNormalCubeDefault(X, Y, Z, false); }, true));
  out.push(chk("doesBlockHaveSolidTopSurface(-60)", function () { return Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").doesBlockHaveSolidTopSurface(w, X, Y, Z); }, true));
  out.push(chk("setBlockToAir(-60)", function () { return w.setBlockToAir(X, Y, Z); }, true));
  out.push(chk("  air again", function () { return w.isAirBlock(X, Y, Z); }, true));
  out.push(chk("getBlockLightValue(-59)", function () { return w.getBlockLightValue(X, Y + 1, Z) >= 0; }, true));
  // entity position: a legacy player at -60 keeps its y; its block checks read -60
  var p = fp(); p.setPos(X + 5.5, -60, Z + 5.5);
  var lp = EB.wrap(p);
  out.push(chk("player posY at -60", function () { return Java.type("legacyconnector.v1_7_10.net.minecraft.entity.Entity").mcc$get$posY(lp); }, -60));
  out.push(chk("player chunk/block read at feet", function () { return w.getBlock(Math.floor(lp.posX), Math.floor(lp.posY), Math.floor(lp.posZ)) == LB.air; }, true));
  // explosion at -60 with a stone cube around it
  for (var a = 0; a < 3; a++) for (var b = 0; b < 3; b++) for (var c = 0; c < 3; c++) w.setBlock(X + a + 4, -61 + c, Z + b, LB.dirt);
  function cube(cx, cy, cz) { var n = 0; for (var a = -2; a <= 2; a++) for (var b = -2; b <= 2; b++) for (var c = -2; c <= 2; c++) if (!lvl().getBlockState(bp(cx + a, cy + c, cz + b)).isAir()) n++; return n; }
  // control: the same explosion through the modern level at y -60 (cube filled with dirt) and through the legacy call
  for (var a = 0; a < 5; a++) for (var b = 0; b < 5; b++) for (var c = 0; c < 5; c++) w.setBlock(X + 20 + a, -62 + c, Z + b, LB.dirt);
  var before = cube(X + 22, -60, Z + 2);
  lvl().explode(null, X + 22.5, -60.0, Z + 2.5, 3.0, Packages.net.minecraft.world.level.Level.ExplosionInteraction.TNT);
  out.push("modern explode at -60: solid blocks within r2 " + before + " -> " + cube(X + 22, -60, Z + 2));
  for (var a = 0; a < 5; a++) for (var b = 0; b < 5; b++) for (var c = 0; c < 5; c++) w.setBlock(X + 40 + a, -62 + c, Z + b, LB.dirt);
  before = cube(X + 42, -60, Z + 2);
  w.createExplosion(null, X + 42.5, -60.0, Z + 2.5, 3.0, true);
  out.push("legacy createExplosion at -60: " + before + " -> " + cube(X + 42, -60, Z + 2));
  for (var a = 0; a < 5; a++) for (var b = 0; b < 5; b++) for (var c = 0; c < 5; c++) w.setBlock(X + 60 + a, -62 + c, Z + b, LB.dirt);
  before = cube(X + 62, -60, Z + 2);
  w.newExplosion(null, X + 62.5, -60.0, Z + 2.5, 3.0, false, true);
  out.push("legacy newExplosion at -60: " + before + " -> " + cube(X + 62, -60, Z + 2));
  out.join("\n");
}
