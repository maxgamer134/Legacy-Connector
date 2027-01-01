// QuantumFlux (1.12.2, #695): the Netherbane ritual. A player in the Nether tosses a diamond sword named "Netherbane" on a platform built here
// (9x9 netherrack floor, roof, walls, no lava): the mod's ItemTossEvent handler cancels the toss and spawns its own EntityItem subclass
// (EntityItemNetherbane: fire-immune, step machine in onUpdate: lightning, seven skeletons with names from a list, then the stack becomes the
// Netherbane). Lines start with NBANE; every 100 ticks after the toss they list the item entities (modern and legacy class, stack) and the
// named skeletons near the player. Run with a fixed seed (server.properties level-seed=1234) and the bridge's debug lines in debug.log.
//   cat tools/dev/server-scripts/lib.js tools/dev/server-scripts/quantumflux-netherbane-1122.js > run.js
//   ./gradlew runServerSubTest -PautostopTicks=1200 -PserverTickScriptFrom=100 -PserverTickScript=<abs path of run.js>   (QuantumFlux in mods/1.12.2)
var NB_Registries = Java.type("net.minecraft.core.registries.Registries");
var NB_RK = Java.type("net.minecraft.resources.ResourceKey");
var NB_RL = Java.type("net.minecraft.resources.ResourceLocation");
var NB_BIR = Java.type("net.minecraft.core.registries.BuiltInRegistries");
var NB_BP = Java.type("net.minecraft.core.BlockPos");
var NB_Blocks = Java.type("net.minecraft.world.level.block.Blocks");
function nbOut(s) { log.info("NBANE: " + s); }
if (typeof nbPlayer === "undefined") { nbPlayer = null; nbT0 = -1; }
function nbRun(label, fn) { try { fn(); } catch (e) { nbOut(label + " threw " + e); } }
function nbLegacy(e) {
  try {
    var w = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(e);
    return w.getClass().getName() + " item=" + w.getItem() + " displayName=[" + w.getItem().getDisplayName() + "] dimension=" + w.dimension + " dead=" + w.isDead + " age=" + w.age;
  } catch (x) { return "unreadable " + x; }
}
if (tick == 20) nbRun("platform", function () {
  var nether = server.getLevel(NB_RK.create(NB_Registries.DIMENSION, NB_RL.parse("minecraft:the_nether")));
  nether.getChunk(0, 0); nether.getChunk(-1, -1); nether.getChunk(0, -1); nether.getChunk(-1, 0);
  for (var dx = -5; dx <= 5; dx++) for (var dz = -5; dz <= 5; dz++) for (var y = 79; y <= 85; y++) {
    var edge = Math.abs(dx) == 5 || Math.abs(dz) == 5;
    var b = (y == 79 || y == 85 || (edge && y > 79 && y < 85)) ? NB_Blocks.NETHERRACK : NB_Blocks.AIR;
    nether.setBlock(new NB_BP(dx, y, dz), b.defaultBlockState(), 3);
  }
  nbPlayer = realPlayer("nbwatch");
  nbPlayer.teleportTo(nether, 0.5, 80, 0.5, 0.0, 0.0);
  nbPlayer.setGameMode(Java.type("net.minecraft.world.level.GameType").CREATIVE);
  nbOut("platform built; player in " + nbPlayer.level().dimension().location() + " at " + nbPlayer.blockPosition());
});
if (tick == 60 && nbPlayer != null) nbRun("toss", function () {
  var Items = Java.type("net.minecraft.world.item.Items");
  var stack = new (Java.type("net.minecraft.world.item.ItemStack"))(Items.DIAMOND_SWORD);
  stack.set(Java.type("net.minecraft.core.component.DataComponents").CUSTOM_NAME, Java.type("net.minecraft.network.chat.Component").literal("Netherbane"));
  nbT0 = tick;
  var inv = nbPlayer.getInventory();
  inv.setItem(Java.type('net.minecraft.world.entity.player.Inventory').class.getField('selected').getInt(inv), stack);
  var item = nbPlayer.drop(true); // the Q key: ServerPlayer.drop(boolean) posts ItemTossEvent (CommonHooks.onPlayerTossEvent)
  nbOut("drop returned " + item + (item ? " legacy: " + nbLegacy(item) : ""));
});
if (nbT0 > 0 && (tick - nbT0) % 100 == 0 && tick - nbT0 <= 900) nbRun("census", function () {
  var lvl = nbPlayer.level(), p = nbPlayer.blockPosition();
  var box = new (Java.type("net.minecraft.world.phys.AABB"))(p.getX() - 12, 70, p.getZ() - 12, p.getX() + 12, 100, p.getZ() + 12);
  var counts = {}, names = [];
  lvl.getAllEntities().forEach(function (e) {
    if (!box.contains(e.getX(), e.getY(), e.getZ())) return;
    var id = "" + NB_BIR.ENTITY_TYPE.getKey(e.getType());
    var extra = "";
    if (e instanceof Java.type("net.minecraft.world.entity.item.ItemEntity")) extra = "[" + e.getItem() + " class=" + e.getClass().getName() + " legacy=" + nbLegacy(e) + "]";
    else if (id == "legacyconnector:legacy1122_entity") extra = "[hosted " + nbLegacy(e) + "]";
    else if (e.hasCustomName()) names.push(id + ":" + e.getCustomName().getString());
    counts[id + extra] = (counts[id + extra] || 0) + 1;
  });
  nbOut("tick +" + (tick - nbT0) + ": " + JSON.stringify(counts) + " named=" + JSON.stringify(names));
});
