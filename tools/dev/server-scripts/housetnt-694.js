// #694 house TNTs below y 0: primes each house TNT entity in a stone chamber and counts the non-air blocks the house adds. Lines HOUSETNT.
// Phase A: stone everywhere (block at y=0 opaque) at y=40 and y=-30. Phase B: the chamber at y=40 and the column under it carved to air down to y=-3 (y=0 is air,
// as in a modern superflat world) - the mod reads the block at y=0 for its ground test.
var BP = Java.type("net.minecraft.core.BlockPos"), BI = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var Blocks = Java.type("net.minecraft.world.level.block.Blocks");
function out(s) { log.info("HOUSETNT: " + s); }
function lv() { return server.overworld(); }
function setb(x, y, z, b) { lv().setBlock(new BP(x, y, z), b.defaultBlockState(), 2); }
function fillBox(x0, y0, z0, x1, y1, z1, b) { for (var x = x0; x <= x1; x++) for (var y = y0; y <= y1; y++) for (var z = z0; z <= z1; z++) setb(x, y, z, b); }
function countBox(cx, cy, cz) { var n = 0; for (var x = cx - 9; x <= cx + 9; x++) for (var y = cy; y <= cy + 12; y++) for (var z = cz - 9; z <= cz + 9; z++) if (!lv().getBlockState(new BP(x, y, z)).isAir()) n++; return n; }
var TYPES = [];
if (tick == 3) {
  BI.ENTITY_TYPE.keySet().forEach(function (k) { var s = "" + k; if (s.indexOf("housetnt") >= 0 || s.indexOf("house_tnt") >= 0) TYPES.push(s); });
  out("house entity types: " + TYPES.join(","));
  CASES = [];
  var cz = 700, col = 0;
  var cases = [["A", 40], ["A", -30], ["B", 40]];
  TYPES.forEach(function (t) {
    cases.forEach(function (cs) {
      var cx = 700 + col * 30; col++;
      var cy = cs[1];
      for (var fx = (cx - 12) >> 4; fx <= (cx + 12) >> 4; fx++) for (var fz = (cz - 12) >> 4; fz <= (cz + 12) >> 4; fz++) lv().setChunkForced(fx, fz, true);
      fillBox(cx - 12, -62, cz - 12, cx + 12, 60, cz + 12, Blocks.STONE);
      fillBox(cx - 10, cy, cz - 10, cx + 10, cy + 12, cz + 10, Blocks.AIR);
      if (cs[0] == "B") fillBox(cx - 10, -3, cz - 10, cx + 10, cy - 1, cz + 10, Blocks.AIR);
      if (cs[0] == "B") fillBox(cx - 12, -4, cz - 12, cx + 12, -4, cz + 12, Blocks.STONE);
      CASES.push({t: t, ph: cs[0], cx: cx, cy: cy, cz: cz, before: -1});
    });
  });
}
if (tick == 10) CASES.forEach(function (c) {
  c.before = countBox(c.cx, c.cy, c.cz);
  var r = server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "summon " + c.t + " " + c.cx + ".5 " + (c.cy + 1) + " " + c.cz + ".5");
});
if (tick == 400) CASES.forEach(function (c) { out(c.t + " phase " + c.ph + " y=" + c.cy + ": non-air in chamber box before=" + c.before + " after=" + countBox(c.cx, c.cy, c.cz) + " ground(y=0) air=" + lv().getBlockState(new BP(c.cx, 0, c.cz)).isAir()); });
// probe of the rewritten read: what the layer answers for the floor column of each chamber (shim World, BuildHeight helper)
if (tick == 380) {
  var LW = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World"), BH = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.BuildHeight");
  var lw = LW.mcc$wrap(lv());
  CASES.forEach(function (c) {
    var b = BH.floorBlock(lw, c.cx, 0, c.cz), at0 = lw.getBlock(c.cx, 0, c.cz);
    out(c.t + " phase " + c.ph + " y=" + c.cy + " probe: bottom=" + BH.bottom(lw) + " floorBlock=" + b + " opaque=" + b.isOpaqueCube() + " legacy y=0=" + at0 + " modern -64=" + lv().getBlockState(new BP(c.cx, -64, c.cz)));
  });
}
