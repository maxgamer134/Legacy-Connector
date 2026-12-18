package legacyconnector.v1_12_2.net.minecraftforge.registries;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;

/** Forge's registry bookkeeping; mods read the block to item association (Quark swaps entries in it). */
public class GameData {
    private static final BiMap<Block, Item> BLOCK_ITEM = HashBiMap.create();

    /** An item block was created for a block. */
    public static void mcc$blockItem(Block block, Item item) {
        synchronized (BLOCK_ITEM) {
            BLOCK_ITEM.forcePut(block, item);
        }
    }

    public static BiMap<Block, Item> getBlockItemMap() {
        return BLOCK_ITEM;
    }

    /** {@code GameRegistry.register}'s implementation: the entry goes into the registry of its type (an unknown type is logged, not thrown). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V extends IForgeRegistryEntry<V>> V register_impl(V value) {
        if (value == null) throw new IllegalArgumentException("Attempted to register a null object");
        if (value.getRegistryName() == null) throw new IllegalArgumentException("Attempted to register an object without a registry name: " + value);
        IForgeRegistry registry = legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.findRegistry((Class) value.getRegistryType());
        if (registry != null) registry.register(value); // findRegistry logged a registry the layer does not have
        return value;
    }

    /** Block state ids ({@code Block.getStateId}/{@code getStateById}) as 1.12.2's id map. */
    private static final legacyconnector.v1_12_2.net.minecraft.util.ObjectIntIdentityMap<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> BLOCK_STATE_IDS =
            new legacyconnector.v1_12_2.net.minecraft.util.ObjectIntIdentityMap<>() {
                @Override
                public int get(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
                    return state == null ? -1 : Block.getStateId(state);
                }

                @Override
                public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getByValue(int id) {
                    return Block.getStateById(id);
                }

                @Override
                public void put(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState key, int value) {
                    // the ids are computed from the block's id and metadata
                }

                @Override
                public java.util.Iterator<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> iterator() {
                    return Block.BLOCK_STATE_IDS.iterator();
                }

                @Override
                public int size() {
                    int count = 0;
                    for (var ignored : this) count++;
                    return count;
                }
            };

    public static legacyconnector.v1_12_2.net.minecraft.util.ObjectIntIdentityMap<legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState> getBlockStateIDMap() {
        return BLOCK_STATE_IDS;
    }

    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation BLOCKS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:blocks");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation ITEMS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:items");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation POTIONS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:potions");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation BIOMES = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:biomes");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation SOUNDEVENTS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:soundevents");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation POTIONTYPES = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:potiontypes");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation ENCHANTMENTS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:enchantments");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation ENTITIES = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:entities");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation RECIPES = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:recipes");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation PROFESSIONS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:villagerprofessions");
    public static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation SERIALIZERS = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:dataserializers");

    /**
     * The registry of {@code type} as a legacy numbered registry (Forge's NamespacedWrapper): the same view as Block.REGISTRY, Item.REGISTRY,
     * Potion.REGISTRY... for vanilla registries, one live view for every other one (professions, entities, data serializers, mods' own).
     * Null only for a type without a registry.
     */
    @SuppressWarnings("unchecked")
    public static <V extends IForgeRegistryEntry<V>> legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespaced<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, V> getWrapper(Class<V> type) {
        return getWrapperDefaulted(type);
    }

    /** {@link #getWrapper} typed as the defaulted registry (blocks and items default to air, potion types to empty; the others have no default). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <V extends IForgeRegistryEntry<V>> legacyconnector.v1_12_2.net.minecraft.util.registry.RegistryNamespacedDefaultedByKey<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, V> getWrapperDefaulted(Class<V> type) {
        var registry = type == null ? null : legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.findRegistry((Class) type);
        if (!(registry instanceof org.kylepitcock.legacyconnector.v1_12_2.bridge.Registries1122.Reg<?> reg)) return null;
        return org.kylepitcock.legacyconnector.v1_12_2.bridge.Registries1122.wrapper(reg);
    }

    /** Entity classes to their registry entries (Forge kept this as the entity registry's slave map). */
    public static java.util.Map<Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity>, legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry> getEntityClassMap() {
        java.util.Map<Class<? extends legacyconnector.v1_12_2.net.minecraft.entity.Entity>, legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry> map = new java.util.LinkedHashMap<>();
        for (var entry : org.kylepitcock.legacyconnector.v1_12_2.bridge.Registries1122.ENTITIES.getValues()) {
            if (entry.getEntityClass() != null) map.putIfAbsent(entry.getEntityClass(), entry);
        }
        return map;
    }

    /** Data serializers to their registry entries (the data serializer registry's slave map). */
    public static java.util.Map<legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializer<?>, DataSerializerEntry> getSerializerMap() {
        java.util.Map<legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializer<?>, DataSerializerEntry> map = new java.util.IdentityHashMap<>();
        for (var entry : org.kylepitcock.legacyconnector.v1_12_2.bridge.Registries1122.DATA_SERIALIZERS.getValues()) {
            if (entry.getSerializer() != null) map.putIfAbsent(entry.getSerializer(), entry);
        }
        return map;
    }

    // Forge's own lifecycle (init, snapshots, freezing, firing the registry events): the platform runs that itself, so these do nothing.
    public static void init() {
    }

    public static void vanillaSnapshot() {
    }

    public static void freezeData() {
    }

    public static void revertToFrozen() {
    }

    public static void fireCreateRegistryEvents() {
    }

    public static void fireRegistryEvents() {
    }

    /** The entity registry (the numeric ids of entity types are its registration order). */
    @SuppressWarnings("unchecked")
    public static ForgeRegistry<legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry> getEntityRegistry() {
        return (ForgeRegistry<legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.EntityEntry>) (ForgeRegistry<?>)
                org.kylepitcock.legacyconnector.v1_12_2.bridge.Registries1122.ENTITIES;
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation checkPrefix(String name) {
        return checkPrefix(name, true);
    }

    /**
     * A registry name for {@code name}: its own namespace when it has one, else the active mod's id ("minecraft" outside mod loading).
     * A namespace other than the active mod's is kept (1.12 warned about it).
     */
    public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation checkPrefix(String name, boolean warnOverrides) {
        int index = name.lastIndexOf(':');
        String oldPrefix = index == -1 ? "" : name.substring(0, index).toLowerCase(java.util.Locale.ROOT);
        String path = index == -1 ? name : name.substring(index + 1);
        var active = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance().activeModContainer();
        String prefix = active == null || active.getModId() == null ? "minecraft" : active.getModId().toLowerCase(java.util.Locale.ROOT);
        if (!oldPrefix.isEmpty() && !oldPrefix.equals(prefix)) {
            if (warnOverrides) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Registry").debug("Mod {} registers {} in the namespace {}", prefix, path, oldPrefix);
            }
            prefix = oldPrefix;
        }
        return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(prefix, path);
    }
}
