// #105 (torches and rails of legacy structures) and the BiomeEvent colour listeners (#716 follow-up). Needs the fixture mods torch-rail-colour-105-fixtures.py builds:
// fix1710 and fix1122 write, while chunk 40,40 / 50,40 generates, rings of torches, levers and buttons around a stone (x+1, x-1, z+1, z-1) and two rows of nine rails
// whose metadata is across their line; fix1710 answers GetGrassColor for plains with two colours in turn and GetWaterColor for ocean with red, fix1122 GetFoliageColor
// for plains with the original colour xor FF, fix189c (Forge 1.8.9 public fields) GetFoliageColor for desert with 010203. Lines start with "TRC:".
// The gen* lines need a world with decoration (level-type normal): a flat world runs no legacy generators and they read air. A dedicated server has no
// colormap, so grass and foliage of biomes without a colour of their own are 0 there.
// Rings of furnaces, dispensers and chests: up to 1.7.10 (and Beta) the front points away from the stone whatever was written; in 1.12.2 only a front written into the
// stone turns round (y114 furnaces and y116 dispensers are written into it, y118 furnaces along it and must stay). The four pieces of fix1710 (a StructureComponent,
// coordBaseMode 0-3) hold nine rails, and a torch, furnace, dispenser and chest before a wall. fixb173 is a ModLoader mod for Beta 1.7.3.
// "waiting" lines: the same writes 32 blocks further east, outside the generation region, so they wait for their chunk. "pair" lines: double chests along x (free: south, a
// wall south of one half: north) and along z (a wall east of one half: west, free: east). oven, shooter, crate and variant are fix1710's own blocks extending the
// furnace, dispenser and chest; variant calls super and then restores its metadata (6-9). fix125 (1.2.5, needs -Pmappings125) writes torches with wrong metadata, which
// its game ignored, and redstone torches (76) with the right one. "placed" lines: a player at yaw 0, 90, 180, 270 gives metadata 2, 5, 3, 4.
// Controls: the same rings written into the loaded world through the legacy World, vanilla's own rails there, and the colours of biomes nobody listens for.
function trc(s) { log.info("TRC: " + s); }
if (tick == 20) {
  var BP = Java.type("net.minecraft.core.BlockPos"), level = server.overworld();
  var show = function (x, y, z) { return ("" + level.getBlockState(new BP(x, y, z))).replace("Block{minecraft:", "").replace("}", "").replace(",waterlogged=false", "").replace("waterlogged=false", ""); };
  var W = Java.type("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$wrap(level), B = Java.type("legacyconnector.v1_7_10.net.minecraft.init.Blocks");
  var ring = function (name, x, y, z) {
    trc(name + " y" + y + " E " + show(x + 1, y, z) + " | W " + show(x - 1, y, z) + " | S " + show(x, y, z + 1) + " | N " + show(x, y, z - 1)
        + " | meta " + [W.getBlockMetadata(x + 1, y, z), W.getBlockMetadata(x - 1, y, z), W.getBlockMetadata(x, y, z + 1), W.getBlockMetadata(x, y, z - 1)].join(","));
  };
  var rows = function (name, x, y, z) {
    var a = [], b = [];
    for (var i = 0; i < 9; i++) { a.push(show(x + i, y, z)); b.push(show(x, y, z + 3 + i)); }
    trc(name + " rails along x " + a.join(" ")); trc(name + " rails along z " + b.join(" "));
  };
  [[40, "gen1710"], [50, "gen1122"], [55, "genb173"]].forEach(function (g) {
    for (var cx = g[0] - 1; cx <= g[0] + 2; cx++) for (var cz = 39; cz <= 42; cz++) level.getChunk(cx, cz);
    var x = g[0] * 16 + 8, z = 648;
    ({ 40: [100, 102, 104, 106, 108, 114, 116, 118], 50: [104, 106, 108, 114, 116, 118], 55: [100, 114, 116, 118] })[g[0]].forEach(function (y) { ring(g[1], x, y, z); });
    trc(g[1] + " ground " + level.getHeight(Java.type("net.minecraft.world.level.levelgen.Heightmap$Types").OCEAN_FLOOR, x + 12, z + 12) + ", free furnace " + show(x + 5, 114, z) + ", free dispenser " + show(x + 5, 116, z));
    trc(g[1] + " standing " + show(x + 5, 101, z) + " meta " + W.getBlockMetadata(x + 5, 101, z));
    rows(g[1], x, 111, z);
  });
  var pairs = function (name, x, z) {
    trc(name + " pair x free " + show(x, 122, z) + " + " + show(x + 1, 122, z) + " | x wall south " + show(x, 124, z) + " + " + show(x + 1, 124, z)
        + " | z wall east " + show(x, 126, z) + " + " + show(x, 126, z + 1) + " | z free " + show(x, 128, z) + " + " + show(x, 128, z + 1));
  };
  [[40, "1710", [130, 132, 134, 136], [100, 104, 114, 116, 118, 130, 132, 134, 136]], [50, "1122", [], [104, 114, 116, 118]], [55, "b173", [], [100, 114, 116, 118]]].forEach(function (g) {
    var x = g[0] * 16 + 8;
    pairs("gen" + g[1], x, 648); pairs("waiting" + g[1], x + 32, 648);
    g[2].forEach(function (y) { ring("gen" + g[1], x, y, 648); });
    g[3].forEach(function (y) { ring("waiting" + g[1], x + 32, y, 648); });
  });
  for (var cx = 59; cx <= 62; cx++) for (var cz = 39; cz <= 42; cz++) level.getChunk(cx, cz);
  [968, 1000].forEach(function (x) {
    [100, 102, 104].forEach(function (y) { ring(x == 968 ? "gen125" : "waiting125", x, y, 648); });
    trc((x == 968 ? "gen125" : "waiting125") + " standing " + show(x + 5, 101, 648));
  });
  for (var cx = 44; cx <= 47; cx++) for (var cz = 39; cz <= 42; cz++) level.getChunk(cx, cz);
  for (var m = 0; m < 4; m++) {
    var found = [], y = 120 + m * 8;
    for (var dx = 0; dx < 9; dx++) for (var dz = 0; dz < 9; dz++) { var t = show(728 + dx, y + 1, 648 + dz); if (t != "air" && t != "stone") found.push(dx + "," + dz + " " + t); }
    trc("piece1710 mode " + m + ": " + found.join(" | "));
  }
  var x = 648, z = 648, put = function (y, block, m) {
    W.setBlock(x, y, z, B.stone, 0, 2);
    W.setBlock(x + 1, y, z, block, m[0], 2); W.setBlock(x - 1, y, z, block, m[1], 2); W.setBlock(x, y, z + 1, block, m[2], 2); W.setBlock(x, y, z - 1, block, m[3], 2);
    ring("live1710", x, y, z);
  };
  put(150, B.torch, [0, 0, 0, 0]); put(152, B.torch, [1, 2, 3, 4]); put(154, B.lever, [1, 2, 3, 4]); put(156, B.stone_button, [1, 2, 3, 4]);
  put(164, B.furnace, [2, 2, 2, 2]); put(166, B.dispenser, [1, 1, 1, 1]); put(168, B.chest, [0, 0, 0, 0]);
  var ofMod = function (n) { return Java.type("legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry").findBlock("fix1710", n); };
  put(170, ofMod("oven"), [0, 0, 0, 0]); put(172, ofMod("shooter"), [0, 0, 0, 0]); put(174, ofMod("crate"), [0, 0, 0, 0]); put(176, ofMod("variant"), [6, 7, 8, 9]);
  var sp = Java.type("net.neoforged.neoforge.common.util.FakePlayerFactory").getMinecraft(level), Hand = Java.type("net.minecraft.world.InteractionHand");
  var V3 = Java.type("net.minecraft.world.phys.Vec3"), Hit = Java.type("net.minecraft.world.phys.BlockHitResult"), Up = Java.type("net.minecraft.core.Direction").UP;
  var who = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge").wrap(sp), IS = Java.type("net.minecraft.world.item.ItemStack");
  var items = Java.type("net.minecraft.core.registries.BuiltInRegistries").ITEM, Loc = Java.type("net.minecraft.resources.ResourceLocation");
  sp.getAbilities().instabuild = true;
  ["fix1710:oven", "fix1710:shooter", "fix1710:crate", "fix1710:variant", "minecraft:furnace", "minecraft:dispenser", "minecraft:chest"].forEach(function (id, k) {
    var got = [], back = [];
    [0, 90, 180, 270].forEach(function (yaw, i) {
      var px = 640 + i * 3, pz = 660 + k * 3, on = new BP(px, 180, pz);
      level.setBlock(on, Java.type("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState(), 2);
      sp.setPos(px + 0.5, 181, pz + 3.5); sp.setYRot(yaw); sp.setYHeadRot(yaw); sp.setXRot(0);
      var st = new IS(items.get(Loc.parse(id)), 1); sp.setItemInHand(Hand.MAIN_HAND, st);
      sp.gameMode.useItemOn(sp, level, st, Hand.MAIN_HAND, new Hit(new V3(px + 0.5, 181, pz + 0.5), Up, on, false));
      got.push(show(px, 181, pz) == "air" ? "none" : W.getBlockMetadata(px, 181, pz));
      if (id.indexOf("minecraft:") == 0) { // legacy code turning the game's own block to a player
        var b = B[id.substring(10)]; W.setBlock(px, 185, pz, b, 0, 2); b.onBlockPlacedBy(W, px, 185, pz, who, null); back.push(W.getBlockMetadata(px, 185, pz));
      }
    });
    trc("placed " + id + " " + got.join(",") + (back.length ? " | by legacy code " + back.join(",") : ""));
  });
  var stone = Java.type("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState(), rail = Java.type("net.minecraft.world.level.block.Blocks").RAIL.defaultBlockState();
  for (var i = 0; i < 9; i++) { level.setBlock(new BP(x + i, 160, z), stone, 2); level.setBlock(new BP(x + i, 161, z), rail, 2); level.setBlock(new BP(x, 160, z + 3 + i), stone, 2); level.setBlock(new BP(x, 161, z + 3 + i), rail, 2); }
  rows("control(vanilla)", x, 161, z);
  var reg = server.registryAccess().registryOrThrow(Java.type("net.minecraft.core.registries.Registries").BIOME), RL = Java.type("net.minecraft.resources.ResourceLocation"), h = function (n) { return (n & 0xFFFFFF).toString(16); };
  reg.keySet().forEach(function (id) {
    var b = reg.get(id), e = b.getSpecialEffects(), first = b.getGrassColor(0, 0), second = b.getGrassColor(0, 0);
    var water = b.getWaterColor(), foliage = b.getFoliageColor(), listened = ["plains", "ocean", "desert", "meadow", "cherry_grove", "warm_ocean"].indexOf("" + id.getPath()) >= 0;
    if (listened || water != e.getWaterColor() || first != second) trc("biome " + id.getPath() + " grass " + h(first) + " then " + h(second) + " foliage " + h(foliage) + " water " + h(water) + " (own " + h(e.getWaterColor()) + ")");
  });
}
