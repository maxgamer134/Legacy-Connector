package legacyconnector.v1_12_2.net.minecraft.util.datafix.walkers;

import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixesManager;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.IDataFixer;

/**
 * Vanilla 1.12.2's walkers over its own saves, as far as mods' fixes can be reached through them (imported worlds, structure templates). The
 * game's saves of 1.10 and older name its tile entities without a namespace; both are known.
 */
public final class VanillaSaveWalkers {
    private static final Set<String> CONTAINERS = Set.of("minecraft:chest", "minecraft:furnace", "minecraft:dispenser", "minecraft:dropper",
            "minecraft:brewing_stand", "minecraft:hopper", "minecraft:shulker_box", "Chest", "Furnace", "Trap", "Dropper", "Cauldron", "Hopper");

    private VanillaSaveWalkers() {}

    public static void register(DataFixer fixer) {
        // WorldInfo$1
        fixer.registerVanillaWalker(FixTypes.LEVEL, (f, c, v) -> {
            one(f, c, "Player", FixTypes.PLAYER, v);
            return c;
        });
        // AnvilChunkLoader$1
        fixer.registerVanillaWalker(FixTypes.CHUNK, (f, c, v) -> {
            if (c.hasKey("Level", 10)) {
                NBTTagCompound level = c.getCompoundTag("Level");
                list(f, level, "Entities", FixTypes.ENTITY, v);
                list(f, level, "TileEntities", FixTypes.BLOCK_ENTITY, v);
            }
            return c;
        });
        fixer.registerVanillaWalker(FixTypes.BLOCK_ENTITY, (f, c, v) -> {
            String id = c.getString("id");
            if (CONTAINERS.contains(id)) DataFixesManager.processInventory(f, c, v, "Items");
            if (id.equals("minecraft:jukebox") || id.equals("RecordPlayer")) DataFixesManager.processItemStack(f, c, v, "RecordItem");
            // TileEntityMobSpawner$2
            if (id.equals("minecraft:mob_spawner") || id.equals("MobSpawner")) spawner(f, c, v);
            return c;
        });
        fixer.registerVanillaWalker(FixTypes.ENTITY, (f, c, v) -> {
            // Entity$1
            list(f, c, "Passengers", FixTypes.ENTITY, v);
            // the game's own entities only: a mod's entity is walked when the mod registered a walker for it
            String id = c.getString("id");
            if (!ofTheGame(id)) return c;
            for (String key : new String[] {"ArmorItems", "HandItems", "Items", "Inventory"}) DataFixesManager.processInventory(f, c, v, key);
            for (String key : new String[] {"Item", "SaddleItem", "ArmorItem", "FireworksItem", "Potion"}) DataFixesManager.processItemStack(f, c, v, key);
            if (id.equals("minecraft:spawner_minecart") || id.equals("MinecartSpawner")) spawner(f, c, v);
            // EntityVillager$1
            if ((id.equals("minecraft:villager") || id.equals("Villager")) && c.hasKey("Offers", 10)) {
                NBTTagCompound offers = c.getCompoundTag("Offers");
                if (offers.hasKey("Recipes", 9)) {
                    NBTTagList recipes = offers.getTagList("Recipes", 10);
                    for (int i = 0; i < recipes.tagCount(); i++) {
                        NBTTagCompound recipe = recipes.getCompoundTagAt(i);
                        for (String key : new String[] {"buy", "buyB", "sell"}) DataFixesManager.processItemStack(f, recipe, v, key);
                        recipes.set(i, recipe);
                    }
                }
            }
            return c;
        });
        // EntityPlayer$1, EntityPlayerMP$1
        fixer.registerVanillaWalker(FixTypes.PLAYER, (f, c, v) -> {
            DataFixesManager.processInventory(f, c, v, "Inventory");
            DataFixesManager.processInventory(f, c, v, "EnderItems");
            one(f, c, "ShoulderEntityLeft", FixTypes.ENTITY, v);
            one(f, c, "ShoulderEntityRight", FixTypes.ENTITY, v);
            if (c.hasKey("RootVehicle", 10)) one(f, c.getCompoundTag("RootVehicle"), "Entity", FixTypes.ENTITY, v);
            return c;
        });
        // BlockEntityTag, EntityTag: what an item carries of a block or an entity (a filled shulker box, a spawn egg)
        fixer.registerVanillaWalker(FixTypes.ITEM_INSTANCE, (f, c, v) -> {
            if (!c.hasKey("tag", 10)) return c;
            NBTTagCompound tag = c.getCompoundTag("tag");
            if (tag.hasKey("BlockEntityTag", 10)) carried(f, tag, "BlockEntityTag", FixTypes.BLOCK_ENTITY, blockEntityOf(c.getString("id")), v);
            if (tag.hasKey("EntityTag", 10)) {
                String item = c.getString("id");
                carried(f, tag, "EntityTag", FixTypes.ENTITY, item.equals("minecraft:armor_stand") ? item : null, v);
            }
            return c;
        });
        // Template$2
        fixer.registerVanillaWalker(FixTypes.STRUCTURE, (f, c, v) -> {
            nbt(f, c, "entities", FixTypes.ENTITY, v);
            nbt(f, c, "blocks", FixTypes.BLOCK_ENTITY, v);
            return c;
        });
    }

    /** Up to 1.10.2 the game's own entities had plain names ({@code ItemFrame}), and mods' were {@code modid.Name}. */
    private static boolean ofTheGame(String id) {
        return id.startsWith("minecraft:") || !id.isEmpty() && id.indexOf(':') < 0 && id.indexOf('.') < 0;
    }

    /** The tile entity of the game's own container items, or null. */
    private static String blockEntityOf(String item) {
        if (!item.startsWith("minecraft:")) return null;
        if (item.endsWith("_shulker_box")) return "minecraft:shulker_box";
        if (item.equals("minecraft:trapped_chest")) return "minecraft:chest";
        return CONTAINERS.contains(item) || item.equals("minecraft:jukebox") || item.equals("minecraft:mob_spawner") ? item : null;
    }

    /** As vanilla: the tag is given its id for the fixes and walkers to judge it by, and loses it again if it had none. */
    private static void carried(IDataFixer f, NBTTagCompound tag, String key, FixTypes type, String id, int v) {
        NBTTagCompound data = tag.getCompoundTag(key);
        boolean added = id != null && !data.hasKey("id", 8);
        if (added) data.setString("id", id);
        NBTTagCompound out = f.process(type, data, v);
        if (added) out.removeTag("id");
        tag.setTag(key, out);
    }

    private static void spawner(IDataFixer f, NBTTagCompound c, int v) {
        if (c.hasKey("SpawnPotentials", 9)) {
            NBTTagList potentials = c.getTagList("SpawnPotentials", 10);
            for (int i = 0; i < potentials.tagCount(); i++) one(f, potentials.getCompoundTagAt(i), "Entity", FixTypes.ENTITY, v);
        }
        one(f, c, "SpawnData", FixTypes.ENTITY, v);
    }

    private static void one(IDataFixer f, NBTTagCompound c, String key, FixTypes type, int v) {
        if (c.hasKey(key, 10)) c.setTag(key, f.process(type, c.getCompoundTag(key), v));
    }

    private static void list(IDataFixer f, NBTTagCompound c, String key, FixTypes type, int v) {
        if (!c.hasKey(key, 9)) return;
        NBTTagList list = c.getTagList(key, 10);
        for (int i = 0; i < list.tagCount(); i++) list.set(i, f.process(type, list.getCompoundTagAt(i), v));
    }

    private static void nbt(IDataFixer f, NBTTagCompound c, String key, FixTypes type, int v) {
        NBTTagList list = c.getTagList(key, 10);
        for (int i = 0; i < list.tagCount(); i++) one(f, list.getCompoundTagAt(i), "nbt", type, v);
    }
}
