// A Fabric mod's data on an entity survives a save: Trinkets keeps the worn items in a Cardinal Components component. No player joins, so a data pack
// written here gives players one slot, a fake player wears a diamond in it, and a second fake player reads the first one's saved tag.
// One line: SERVERSCRIPT: TRINKETS saved <n>, read back <n> (1 and 1 when the component was written and read again).
if (tick == 0) {
  var Files = Java.type("java.nio.file.Files"), Res = Java.type("net.minecraft.world.level.storage.LevelResource");
  var pack = server.getWorldPath(Res.DATAPACK_DIR).resolve("lctrinkets");
  var dir = pack.resolve("data/trinkets/entities");
  Files.createDirectories(dir);
  Files.writeString(pack.resolve("pack.mcmeta"), '{"pack":{"pack_format":48,"description":"one trinket slot for players"}}');
  Files.writeString(dir.resolve("lctrinkets.json"), '{"entities":["player"],"slots":["chest/necklace"]}');
  server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
}
if (tick == 200) {
  try {
    var Api = Java.type("dev.emi.trinkets.api.TrinketsApi");
    var Fake = Java.type("net.neoforged.neoforge.common.util.FakePlayerFactory");
    var Profile = Java.type("com.mojang.authlib.GameProfile"), UUID = Java.type("java.util.UUID");
    var Stack = Java.type("net.minecraft.world.item.ItemStack"), Items = Java.type("net.minecraft.world.item.Items");
    var Tag = Java.type("net.minecraft.nbt.CompoundTag");
    var level = server.overworld();
    var player = function (name) { return Fake.get(level, new Profile(UUID.randomUUID(), name)); };
    var slot = function (who) {
      return Api.getTrinketComponent(who).get().getInventory().get("chest").get("necklace");
    };
    var first = player("lcsave1"), second = player("lcsave2");
    slot(first).setItem(0, new Stack(Items.DIAMOND));
    var tag = first.saveWithoutId(new Tag());
    var saved = String(tag).indexOf("minecraft:diamond") >= 0 ? 1 : 0;
    second.load(tag);
    var back = slot(second).getItem(0).is(Items.DIAMOND) ? 1 : 0;
    log.info("SERVERSCRIPT: TRINKETS saved " + saved + ", read back " + back);
  } catch (e) {
    log.info("SERVERSCRIPT: TRINKETS failed: " + e);
  }
}
