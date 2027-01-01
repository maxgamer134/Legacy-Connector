package legacyconnector.v1_7_10.cpw.mods.fml.common.registry;

import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModContainer;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;

/** FML's registry access point. */
public class GameData {
    /** Stacks mods publish by name (GameRegistry.registerCustomItemStack), by mod id and name. */
    static final com.google.common.collect.Table<String, String, legacyconnector.v1_7_10.net.minecraft.item.ItemStack> customItemStacks =
            com.google.common.collect.Tables.synchronizedTable(com.google.common.collect.HashBasedTable.create());

    /** FML's owners of entries registered under another mod's name; mods add to it by reflection. */
    private static java.util.Map<GameRegistry.UniqueIdentifier, ModContainer> customOwners = new java.util.HashMap<>();

    public static void mcc$customItemStack(String modId, String name, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        customItemStacks.put(modId, name, stack);
    }

    /** FML's (deprecated) direct handles on the two registries, the same objects as {@link #getBlockRegistry}/{@link #getItemRegistry}. */
    public static final FMLControlledNamespacedRegistry<Block> blockRegistry = getBlockRegistry();
    public static final FMLControlledNamespacedRegistry<Item> itemRegistry = getItemRegistry();

    @SuppressWarnings("unchecked")
    public static FMLControlledNamespacedRegistry<Block> getBlockRegistry() {
        return (FMLControlledNamespacedRegistry<Block>) Block.blockRegistry;
    }

    @SuppressWarnings("unchecked")
    public static FMLControlledNamespacedRegistry<Item> getItemRegistry() {
        return (FMLControlledNamespacedRegistry<Item>) Item.itemRegistry;
    }

    /**
     * Phantoms: FML 1.4 to 1.6's id table (numeric item id to its {@code ItemData}) and its index (mod id, registered name, numeric id), read by reflection.
     * 1.7.10 has neither. Each read is a copy of the table as it is now: taking an entry out of it changes nothing in the game.
     */
    @Deprecated
    private static java.util.Map<Integer, legacyconnector.v1_6_4.cpw.mods.fml.common.registry.ItemData> idMap;
    @Deprecated
    private static com.google.common.collect.ImmutableTable<String, String, Integer> modObjectTable;

    public static java.util.Map<Integer, legacyconnector.v1_6_4.cpw.mods.fml.common.registry.ItemData> mcc$get$idMap() {
        return legacyconnector.v1_6_4.facade.cpw.mods.fml.common.registry.GameData.mcc$idMap();
    }

    public static com.google.common.collect.ImmutableTable<String, String, Integer> mcc$get$modObjectTable() {
        return legacyconnector.v1_6_4.facade.cpw.mods.fml.common.registry.GameData.mcc$modObjectTable();
    }

    /** The main (active) registry set; mods read it by reflection to call the two-step registration below. */
    private static final GameData mainData = new GameData();

    /** What FML saved of the ids with a world: each name, marked as a block's or an item's, with its id. */
    public static class GameDataSnapshot {
        public final java.util.Map<String, Integer> idMap;
        public final java.util.Set<String> blockSubstitutions;
        public final java.util.Set<String> itemSubstitutions;

        public GameDataSnapshot(java.util.Map<String, Integer> idMap, java.util.Set<String> blockSubstitutions, java.util.Set<String> itemSubstitutions) {
            this.idMap = idMap;
            this.blockSubstitutions = blockSubstitutions;
            this.itemSubstitutions = itemSubstitutions;
        }
    }

    public static GameDataSnapshot buildItemDataList() {
        java.util.Map<String, Integer> ids = new java.util.HashMap<>();
        getBlockRegistry().serializeInto(ids);
        getItemRegistry().serializeInto(ids);
        return new GameDataSnapshot(ids, new java.util.HashSet<>(), new java.util.HashSet<>());
    }

    /** The main (active) registry set. */
    public static GameData getMain() {
        return mainData;
    }

    /** Registers an item and returns its id; the layer numbers the ids itself, so the wanted one is not looked at. */
    public int registerItem(Item item, String name, int idHint) {
        int colon = name.indexOf(':');
        GameRegistry.registerItem(item, name.substring(colon + 1), colon < 0 ? null : name.substring(0, colon));
        return Item.getIdFromItem(item);
    }

    int registerItem(Item item, String name) {
        return registerItem(item, name, -1);
    }

    /** Registers a block alone: whoever calls this registers the block's item too, under the same name. */
    int registerBlock(Block block, String name, int idHint) {
        int colon = name.indexOf(':');
        GameRegistry.registerBlock(block, null, name.substring(colon + 1), colon < 0 ? null : name.substring(0, colon));
        return Block.getIdFromBlock(block);
    }

    int registerBlock(Block block, String name) {
        return registerBlock(block, name, -1);
    }

    int register(Object thing, String name, int idHint) {
        if (thing instanceof Block block) return registerBlock(block, name, idHint);
        if (thing instanceof Item item) return registerItem(item, name, idHint);
        throw new IllegalArgumentException("An invalid registry object is to be added, only instances of Block or Item are allowed.");
    }

    /** FML froze the registries after loading and reverted to the frozen copy on a failed world join; the host owns that cycle here. */
    public static void freezeData() {
    }

    public static void revertToFrozen() {
    }

    /** Writes the registry contents to a file (a debugging aid of FML's): there is no id table to dump. */
    public static void dumpRegistry(java.io.File minecraftDir) {
    }

    /** Owner of a "modid:name" registry name. */
    public static ModContainer findModOwner(String name) {
        ModContainer own = customOwners.get(new GameRegistry.UniqueIdentifier(name));
        if (own != null) return own;
        int colon = name.indexOf(':');
        String mod = colon < 0 ? "minecraft" : name.substring(0, colon);
        return Loader.instance().getIndexedModList().get(mod);
    }
}
