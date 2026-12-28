package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/** Block, level and player members of 1.15 (and Forge 31's block extension) that later versions removed or replaced ({@code forward/1.15.2/mc-calls.tsv}, batch 18). */
public final class BlockMembers1152 {
    private BlockMembers1152() {}

    /**
     * Forge 28 to 31's {@code state.canBeConnectedTo(level, pos, side)}: no block of the game answers yes; a 1.13.2 block that wrote the method
     * ({@code OldConnect1132}) is asked.
     */
    public static boolean canBeConnectedTo(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return state.getBlock() instanceof org.kylebeep.legacyconnector.v1_13_2.migrate.OldConnect1132 old && old.canBeConnectedTo(state, level, pos, side);
    }

    public static boolean canBeConnectedTo(Block block, BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return canBeConnectedTo(state, level, pos, side);
    }

    /** {@code super.canBeConnectedTo(...)}. */
    public static boolean plainConnect(Object block, BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return false;
    }

    private static final Map<Class<?>, Optional<OwnMethods1201.Own>> BEACON_BASE = new ConcurrentHashMap<>();

    /**
     * Forge 31's {@code state.isBeaconBase(level, pos, beacon)}: the block's own answer where its class wrote one, else the tag the question became in
     * 1.16. The beacon asks this too ({@code BeaconBaseLegacy1122Mixin}).
     */
    public static boolean isBeaconBase(BlockState state, LevelReader level, BlockPos pos, BlockPos beacon) {
        Boolean own = ownBeaconBase(state, level, pos, beacon);
        return own != null ? own : state.is(BlockTags.BEACON_BASE_BLOCKS);
    }

    /** {@code block.isBeaconBase(state, level, pos, beacon)}. */
    public static boolean isBeaconBase(Block block, BlockState state, LevelReader level, BlockPos pos, BlockPos beacon) {
        return isBeaconBase(state, level, pos, beacon);
    }

    /** {@code super.isBeaconBase(...)}: what Forge's own answered, without asking the override again. */
    public static boolean plainBeaconBase(Object block, BlockState state, LevelReader level, BlockPos pos, BlockPos beacon) {
        return state.is(BlockTags.BEACON_BASE_BLOCKS);
    }

    /** What the block's own {@code isBeaconBase} says, or null when no class below the game's writes one. */
    public static Boolean ownBeaconBase(BlockState state, LevelReader level, BlockPos pos, BlockPos beacon) {
        Block block = state.getBlock();
        OwnMethods1201.Own own = BEACON_BASE.computeIfAbsent(block.getClass(), c -> Optional.ofNullable(OwnMethods1201.nearest(c,
                OwnMethods1201::belowTheGame, "isBeaconBase", boolean.class, BlockState.class, LevelReader.class, BlockPos.class, BlockPos.class))).orElse(null);
        return own == null ? null : (Boolean) OwnMethods1201.invoke(own.handle(), block, state, level, pos, beacon);
    }

    /** Forge 31's {@code block.isReplaceableOreGen(state, level, pos, target)}. */
    public static boolean isReplaceableOreGen(Block block, BlockState state, LevelReader level, BlockPos pos, Predicate<BlockState> target) {
        return target.test(state);
    }

    /** 1.15's {@code block.emissiveRendering(state)}: a block property that takes the position since 1.16. */
    public static boolean emissiveRendering(Block block, BlockState state) {
        return state.getBlock() == block ? emissiveRendering(state) : Blocks1152.emissiveRendering(block, state);
    }

    public static boolean emissiveRendering(BlockState state) {
        return state.emissiveRendering(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** 1.15's {@code level.containsFireBlock(box)}: fire or lava in a loaded box. */
    public static boolean containsFireBlock(Level level, AABB box) {
        BlockPos from = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos to = new BlockPos(net.minecraft.util.Mth.ceil(box.maxX) - 1, net.minecraft.util.Mth.ceil(box.maxY) - 1, net.minecraft.util.Mth.ceil(box.maxZ) - 1);
        if (!level.hasChunksAt(from, to)) return false;
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.FIRE) || state.is(Blocks.LAVA)) return true;
        }
        return false;
    }

    /** 1.15's {@code level.setSpawnPos(pos)}: the client's level data has its own setter, the server tells its players. */
    public static void setSpawnPos(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) server.setDefaultSpawnPos(pos, server.getRespawnData().yaw());
        else if (level.getLevelData() instanceof net.minecraft.world.level.storage.WritableLevelData data) data.setSpawn(pos, level.getRespawnData().yaw());
    }

    /** The falling entity 1.15's {@code onLand} did not have. */
    public static net.minecraft.world.entity.item.FallingBlockEntity noFallingBlock() {
        return null;
    }

    /** Forge 31's {@code player.setSpawnPoint(pos, forced, message, dimension)}. */
    public static void setSpawnPoint(ServerPlayer player, BlockPos pos, boolean forced, boolean message, LegacyDimensionType1152 dimension) {
        player.setRespawnPosition(dimension == null ? player.level().dimension() : dimension.key(), pos, 0.0F, forced, message);
    }

    /** 1.15's {@code FlintAndSteelItem.canUse(state, level, pos)}: whether fire can be lit in that place. */
    public static boolean canUseFlintAndSteel(BlockState state, LevelAccessor level, BlockPos pos) {
        if (!state.isAir()) return false;
        if (BaseFireBlock.getState(level, pos).canSurvive(level, pos)) return true;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(side)).isPortalFrame(level, pos.relative(side))) {
                return PortalShape.findEmptyPortalShape(level, pos, Direction.Axis.X).isPresent();
            }
        }
        return false;
    }

    /** 1.15's {@code netherPortalBlock.trySpawnPortal(level, pos)}. */
    public static boolean trySpawnPortal(net.minecraft.world.level.block.NetherPortalBlock block, LevelAccessor level, BlockPos pos) {
        java.util.Optional<PortalShape> shape = PortalShape.findEmptyPortalShape(level, pos, Direction.Axis.X);
        shape.ifPresent(PortalShape::createPortalBlocks);
        return shape.isPresent();
    }

    /** 1.15's {@code inventory.clearInventory(filter, max)}: 1.16 also empties the crafting slots it is given. */
    public static int clearInventory(net.minecraft.world.entity.player.Inventory inventory, Predicate<net.minecraft.world.item.ItemStack> filter, int max) {
        return inventory.clearOrCountMatchingItems(filter, max, new net.minecraft.world.SimpleContainer(0));
    }

    /** 1.15's {@code levelData.isGenerateMapFeatures()}. */
    public static boolean isGenerateMapFeatures(net.minecraft.world.level.storage.LevelData data) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null || server.getWorldData().worldGenOptions().generateStructures();
    }

    /** 1.15's {@code server.reloadResources()}: the selected packs again. */
    public static void reloadResources(MinecraftServer server) {
        server.reloadResources(server.getPackRepository().getSelectedIds());
    }

    /** 1.15's {@code level.getMobCategoryCounts()}: the counts of the last spawning round. */
    public static it.unimi.dsi.fastutil.objects.Object2IntMap<net.minecraft.world.entity.MobCategory> mobCategoryCounts(ServerLevel level) {
        net.minecraft.world.level.NaturalSpawner.SpawnState state = level.getChunkSource().getLastSpawnState();
        return state == null ? it.unimi.dsi.fastutil.objects.Object2IntMaps.emptyMap() : state.getMobCategoryCounts();
    }

    /** 1.15's {@code PoiType.allPoiStates()}. */
    public static java.util.stream.Stream<BlockState> allPoiStates() {
        return net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE.stream().flatMap(t -> t.matchingStates().stream());
    }

    /** 1.15's {@code SkullBlockEntity.profileCache}: the running server's. */
    public static net.minecraft.server.players.GameProfileCache profileCache() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getProfileCache();
    }

    /**
     * 1.15's private {@code GameProfileCache.getProfileInfo(uuid)}: the cached entry, marked as used, or null. The entry's class is not public, so it is
     * answered as an Object (the caller gets a cast to it).
     */
    public static Object profileInfo(net.minecraft.server.players.GameProfileCache cache, java.util.UUID id) {
        cache.get(id);   // marks the entry as used
        try {
            var field = net.minecraft.server.players.GameProfileCache.class.getDeclaredField("profilesByUUID");
            field.setAccessible(true);
            return ((java.util.Map<?, ?>) field.get(cache)).get(id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The profile cache cannot be read", e);
        }
    }

    /** 1.15's {@code ProjectileUtil.getEntityHitResult(level, shooter, from, to, box, filter, maxDistanceSquared)}: only entities nearer than that. */
    public static EntityHitResult entityHitResult(Level level, net.minecraft.world.entity.Entity shooter, Vec3 from, Vec3 to, AABB box,
            Predicate<net.minecraft.world.entity.Entity> filter, double maxDistanceSquared) {
        net.minecraft.world.entity.Entity nearest = null;
        double best = maxDistanceSquared;
        for (net.minecraft.world.entity.Entity entity : level.getEntities(shooter, box, filter)) {
            java.util.Optional<Vec3> hit = entity.getBoundingBox().inflate(0.3D).clip(from, to);
            if (hit.isEmpty()) continue;
            double distance = from.distanceToSqr(hit.get());
            if (distance < best) {
                nearest = entity;
                best = distance;
            }
        }
        return nearest == null ? null : new EntityHitResult(nearest);
    }

    private static LegacyCategoryHolder all;

    private record LegacyCategoryHolder(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory category) {}

    /** 1.15's {@code EnchantmentCategory.ALL}: an item any other category takes. */
    public static synchronized org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory allCategory() {
        if (all == null) {
            all = new LegacyCategoryHolder(org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.create("ALL", item -> {
                for (var c : org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantmentCategory.values()) {
                    if (!"ALL".equals(c.name()) && c.canEnchant(item)) return true;
                }
                return false;
            }));
        }
        return all.category();
    }

    /** 1.15's {@code SurfaceBuilder.AIR}. */
    public static BlockState air() {
        return Blocks.AIR.defaultBlockState();
    }

    /** Forge 31's {@code PlayerEvent.NameFormat.getDisplayname()}, a string before 1.16. */
    public static String displayName(net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat event) {
        return Text1152.getColoredString(event.getDisplayname());
    }

    public static void setDisplayName(net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat event, String name) {
        event.setDisplayname(net.minecraft.network.chat.Component.literal(name == null ? "" : name));
    }

    /** 1.15's field {@code entity.changingDimensionDelay}. */
    public static int portalCooldown(net.minecraft.world.entity.Entity entity) {
        return entity.getPortalCooldown();
    }

    public static void setPortalCooldown(net.minecraft.world.entity.Entity entity, int ticks) {
        entity.setPortalCooldown(ticks);
    }
}
