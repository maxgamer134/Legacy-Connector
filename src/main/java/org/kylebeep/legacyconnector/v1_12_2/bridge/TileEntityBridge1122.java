package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityHost;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Tile entity registration ({@code GameRegistry.registerTileEntity}), the host block entity type and tile entity lookup. */
public final class TileEntityBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TileEntities");
    private static final Map<String, Class<? extends TileEntity>> BY_NAME = new HashMap<>();
    private static final List<Legacy1122EntityHost> BLOCKS = new ArrayList<>();
    private static BlockEntityType<Legacy1122BlockEntity> type;

    static {
        org.kylebeep.legacyconnector.core.HostedMovingPiston.reads("1.12.2", LegacyMovingPiston1122::read);
    }

    private TileEntityBridge1122() {}

    public static synchronized void registerClass(Class<? extends TileEntity> cls, String name) {
        BY_NAME.put(name, cls);
        BY_CLASS.putIfAbsent(cls, name);
    }

    /** The ids of the layer's own view classes, which stand for block entities 1.12.2 did not have. */
    static final String VIEW = "legacyconnector:view_";
    private static final Map<Class<?>, String> BY_CLASS = new HashMap<>();

    /** The registered name of a tile entity class (as it was registered, e.g. "modid:machine"), or null. */
    public static synchronized String nameOf(Class<?> cls) {
        String name = BY_CLASS.get(cls);
        // TileEntity.getKey(te.getClass()): never null for a tile entity found in a world
        return name != null || cls == null || !cls.getName().startsWith("org.kylebeep.legacyconnector.") ? name
                : VIEW + cls.getSimpleName().toLowerCase(java.util.Locale.ROOT);
    }

    /** The registered classes with their names, as they are now. */
    public static synchronized Map<Class<?>, String> names() {
        return new HashMap<>(BY_CLASS);
    }

    public static synchronized Class<? extends TileEntity> classOf(String name) {
        var c = BY_NAME.get(name);
        if (c == null && name != null && name.indexOf(':') < 0) c = BY_NAME.get("minecraft:" + OLD_IDS.getOrDefault(name, name));
        // named after a class of the game, and saved before mods were told its original name
        if (c == null && name != null && name.contains("legacyconnector")) c = BY_NAME.get(org.kylebeep.legacyconnector.compat.jdk.LegacyClassNames.withoutRoots(name));
        return c;
    }

    /** Whether saved data with this id finds a class. */
    public static boolean known(String id) {
        return classOf(id) != null;
    }

    /** Whether these are data of a mod that is not here: no class has their id, and it is not one the layer gave. */
    public static boolean nobodys(CompoundTag saved) {
        String id = saved.getString("id");
        return !id.isEmpty() && !id.startsWith(VIEW) && !known(id);
    }

    /** What the tile entity would save now; empty, which is like no other, when it cannot. */
    public static CompoundTag saved(TileEntity tile) {
        try {
            return tile.writeToNBT(new NBTTagCompound()).mcc$modern().copy();
        } catch (RuntimeException | LinkageError e) {
            return new CompoundTag();
        }
    }

    /** Whether these are the same data, wherever the tile entity stands. */
    public static boolean same(CompoundTag saved, CompoundTag other) {
        other = other.copy();
        for (String at : new String[] {"x", "y", "z"}) if (saved.contains(at)) other.put(at, saved.get(at));
        return other.equals(saved);
    }

    /** The game's tile entity ids until 1.10.2 (saved data that mods of 1.8 to 1.10.2 carry or write), as 1.11's data fixer renamed them. */
    private static final Map<String, String> OLD_IDS = Map.ofEntries(Map.entry("Airportal", "end_portal"), Map.entry("Banner", "banner"),
            Map.entry("Beacon", "beacon"), Map.entry("Cauldron", "brewing_stand"), Map.entry("Chest", "chest"), Map.entry("Comparator", "comparator"),
            Map.entry("Control", "command_block"), Map.entry("DLDetector", "daylight_detector"), Map.entry("Dropper", "dropper"),
            Map.entry("EnchantTable", "enchanting_table"), Map.entry("EndGateway", "end_gateway"), Map.entry("EnderChest", "ender_chest"),
            Map.entry("FlowerPot", "flower_pot"), Map.entry("Furnace", "furnace"), Map.entry("Hopper", "hopper"), Map.entry("MobSpawner", "mob_spawner"),
            Map.entry("Music", "noteblock"), Map.entry("Piston", "piston"), Map.entry("RecordPlayer", "jukebox"), Map.entry("Sign", "sign"),
            Map.entry("Skull", "skull"), Map.entry("Structure", "structure_block"), Map.entry("Trap", "dispenser"));

    public static synchronized void addBlock(Legacy1122EntityHost block) {
        BLOCKS.add(block);
    }

    public static BlockEntityType<Legacy1122BlockEntity> type() {
        return type;
    }

    /** Registers the host type once all legacy blocks exist (end of legacy loading). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void registerType() {
        if (type != null) return;
        var hosts = new java.util.LinkedHashSet<net.minecraft.world.level.block.Block>();
        for (var b : BLOCKS) hosts.add((net.minecraft.world.level.block.Block) b);
        hosts.addAll(VanillaSwap1122.tileBlocks()); // vanilla blocks that run a mod's block with its own tile entity
        var blocks = hosts.toArray(new net.minecraft.world.level.block.Block[0]);
        BlockEntityType<Legacy1122BlockEntity> built = BlockEntityType.Builder.of(Legacy1122BlockEntity::new, blocks).build(null);
        LegacyRegistrar.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_tile_1_12_2"),
                (BlockEntityType<?>) built);
        GuestTiles1122.letIn(built);
        type = built;
    }

    /** A tile entity loaded from saved data: its class is found by the "id" the legacy writeToNBT stored, else the block creates it. */
    public static TileEntity createAndLoad(Block block, World world, IBlockState state, NBTTagCompound tag) {
        TileEntity te = null;
        if (block != null && block.hasTileEntity(state)) te = block.createTileEntity(world, state);
        boolean guest = te != null && block.mcc$vanilla != null; // in the game's own block the data's class counts: it is a mod's (GuestTiles1122)
        if ((te == null || guest) && tag.hasKey("id")) {
            String id = tag.getString("id");
            Class<? extends TileEntity> cls = BY_NAME.get(BY_NAME.containsKey(id) ? id : org.kylebeep.legacyconnector.compat.jdk.LegacyClassNames.withoutRoots(id));
            if (cls != null && (te == null || cls != te.getClass())) {
                try {
                    var ctor = cls.getDeclaredConstructor();
                    ctor.setAccessible(true);
                    te = ctor.newInstance();
                } catch (ReflectiveOperationException e) {
                    LOG.error("Cannot create the legacy tile entity {}", cls.getName(), e);
                }
            }
        }
        if (te != null) {
            te.setWorld(world);
            te.mcc$worldCreate(world);
            te.readFromNBT(tag);
        }
        return te;
    }

    /** The legacy tile entity at a position of a modern level, or null. */
    public static TileEntity legacyAt(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        var be = level.getBlockEntity(pos);
        return be instanceof Legacy1122BlockEntity l ? l.legacy() : null;
    }
}
