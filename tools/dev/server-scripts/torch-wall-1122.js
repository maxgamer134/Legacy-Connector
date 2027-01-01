// A mod's 1.12.2 torch facing east (value 1) hangs on the block to its west. In 1.12.2 BlockTorch.checkForDrop asks only that side, so with a floor and
// no wall it drops, with a wall it stays. The block self test gives a floor only and counts such a torch as lost "without a reason".
//   GRADLE_EXTRA="-PserverTickScript=<abs path of this file> -PserverTickScriptFrom=100" tools/dev/verify.sh worldtypes1122-tfc
// then read the TORCHWALL lines of the log: PASS/FAIL per torch and "TORCHWALL DONE".
var BP = Java.type("net.minecraft.core.BlockPos");
var BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var Blocks = Java.type("net.minecraft.world.level.block.Blocks");
var Legacy = Java.type("org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block");
var Torch = Java.type("legacyconnector.v1_12_2.net.minecraft.block.BlockTorch");
var lvl = server.overworld(), spawn = lvl.getSharedSpawnPos(), Y = 180;
function at(i, dx, dy) { return new BP(spawn.getX() + i * 6 + dx, Y + dy, spawn.getZ() + 8); }
if (tick == 0) {
  var torches = [];
  BIR.BLOCK.forEach(function (b) { if (b instanceof Legacy && b.legacy() instanceof Torch) torches.push(b); });
  torches = torches.slice(0, 6);
  torches.forEach(function (b, i) {
    [0, 3].forEach(function (dx) { lvl.setBlock(at(i, dx, -1), Blocks.STONE.defaultBlockState(), 2); });
    lvl.setBlock(at(i, 2, 0), Blocks.STONE.defaultBlockState(), 2); // the wall, west of the second torch only
    [0, 3].forEach(function (dx) { lvl.setBlock(at(i, dx, 0), b.stateForMeta(1), 3); });
  });
}
if (tick == 60) {
  torches.forEach(function (b, i) {
    var floorOnly = lvl.getBlockState(at(i, 0, 0)).is(b), wall = lvl.getBlockState(at(i, 3, 0)).is(b);
    log.info("TORCHWALL " + (!floorOnly && wall ? "PASS" : "FAIL") + " " + BIR.BLOCK.getKey(b) + ": on a floor without a wall " + (floorOnly ? "stays" : "drops")
        + ", at a wall " + (wall ? "stays" : "drops"));
    [[0, 0], [3, 0], [2, 0], [0, -1], [3, -1]].forEach(function (p) { lvl.setBlock(at(i, p[0], p[1]), Blocks.AIR.defaultBlockState(), 2); });
  });
  log.info("TORCHWALL DONE " + torches.length + " torch(es)");
}
