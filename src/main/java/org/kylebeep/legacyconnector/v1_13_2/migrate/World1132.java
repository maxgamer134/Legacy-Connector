package org.kylebeep.legacyconnector.v1_13_2.migrate;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.SettableFuture;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTestType;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192;

/** World, ray trace, loot and scheduling members 1.14 removed or reshaped (forward stage Y0, forward/1.13.2/mc-calls.tsv names each). */
public final class World1132 {
    private World1132() {}

    // ------------------------------------------------------------------ scheduled tasks (Guava futures until 1.13)

    /** Who runs a task: the client or server itself, or for a level (1.13 worlds took tasks, and passed them on to it) the one of its side. */
    static BlockableEventLoop<?> loop(Object executor) {
        if (executor instanceof net.minecraft.server.level.ServerLevel level) return level.getServer();
        if (executor instanceof Level level) {
            return net.neoforged.neoforge.common.util.LogicalSidedProvider.WORKQUEUE.get(level.isClientSide
                    ? net.neoforged.fml.LogicalSide.CLIENT : net.neoforged.fml.LogicalSide.SERVER);
        }
        return (BlockableEventLoop<?>) executor;
    }

    /** {@code addScheduledTask(Runnable)} of the client and the server: at once on their own thread, else queued. */
    public static ListenableFuture<Object> schedule(Object executor, Runnable task) {
        return listenable(loop(executor).submit(task));
    }

    /** {@code callFromMainThread(Callable)}. */
    public static <V> ListenableFuture<V> schedule(Object executor, Callable<V> task) {
        SettableFuture<V> out = SettableFuture.create();
        loop(executor).submit(() -> {
            try {
                out.set(task.call());
            } catch (Exception e) {
                out.setException(e);
            }
        });
        return out;
    }

    /** Forge 25's {@code NetworkEvent.Context.enqueueWork}. */
    public static ListenableFuture<Object> enqueueWork(legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent.Context context, Runnable task) {
        return listenable(context.enqueueWork(task));
    }

    private static ListenableFuture<Object> listenable(CompletableFuture<?> future) {
        SettableFuture<Object> out = SettableFuture.create();
        future.whenComplete((value, error) -> {
            if (error != null) out.setException(error);
            else out.set(value);
        });
        return out;
    }

    // ------------------------------------------------------------------ entities and players of a level

    /** {@code world.spawnEntity(entity)}: a client world took it too (a mod's client-only visual). */
    public static boolean addEntity(Level level, Entity entity) {
        if (!level.isClientSide()) return level.addFreshEntity(entity);
        ClientWorld1132.addEntity(level, entity);
        return true;
    }

    public static boolean addEntity(LevelAccessor level, Entity entity) {
        return level instanceof Level real ? addEntity(real, entity) : level.addFreshEntity(entity);
    }

    /** {@code world.playerEntities}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<Player> players(Level level) {
        return (List) level.players();
    }

    /** {@code world.loadedEntityList}: a copy, as the game keeps its entities in sections now. */
    public static List<Entity> loadedEntities(Level level) {
        List<Entity> out = new ArrayList<>();
        (level instanceof ServerLevel server ? server.getAllEntities() : ClientWorld1132.entities(level)).forEach(out::add);
        return out;
    }

    /** {@code createExplosion(source, x, y, z, strength, damagesTerrain)}. */
    public static Explosion explode(Level level, Entity source, double x, double y, double z, float strength, boolean damagesTerrain) {
        return level.explode(source, x, y, z, strength, damagesTerrain ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
    }

    // ------------------------------------------------------------------ ray traces (one RayTraceResult class, null for a miss)

    // 1.13 RayTraceResult had public constructors; HitResult is abstract now, each kind has its own class

    public static HitResult entityResult(Entity entity) {
        return new EntityHitResult(entity);
    }

    public static HitResult entityResult(Entity entity, Vec3 at) {
        return new EntityHitResult(entity, at);
    }

    public static HitResult blockResult(Vec3 at, Direction side, BlockPos pos) {
        return new BlockHitResult(at, side, pos, false);
    }

    /** {@code new RayTraceResult(type, at, side, pos)}: the type is the caller's word (a miss at the end of a ray, mostly). */
    public static HitResult typedResult(HitResult.Type type, Vec3 at, Direction side, BlockPos pos) {
        return new BlockHitResult(at, side, pos, false) {
            @Override
            public HitResult.Type getType() {
                return type;
            }
        };
    }

    public static HitResult blockResult(Vec3 at, Direction side) {
        return new BlockHitResult(at, side, BlockPos.containing(at), false);
    }

    public static HitResult.Type hitType(HitResult hit) {
        return hit.getType();
    }

    public static Entity hitEntity(HitResult hit) {
        return hit instanceof EntityHitResult entity ? entity.getEntity() : null;
    }

    public static Direction hitSide(HitResult hit) {
        return hit instanceof BlockHitResult block ? block.getDirection() : null;
    }

    public static BlockPos hitPos(HitResult hit) {
        return hit instanceof BlockHitResult block ? block.getBlockPos() : null;
    }

    public static HitResult rayTrace(Level level, Vec3 from, Vec3 to) {
        return rayTrace(level, from, to, ClipContext.Fluid.NONE, false, false);
    }

    public static HitResult rayTrace(Level level, Vec3 from, Vec3 to, ClipContext.Fluid fluids) {
        return rayTrace(level, from, to, fluids, false, false);
    }

    public static HitResult rayTrace(Level level, Vec3 from, Vec3 to, ClipContext.Fluid fluids, boolean ignoreWithoutCollision, boolean returnMiss) {
        if (isNaN(from) || isNaN(to)) return null;
        BlockHitResult hit = level.clip(new ClipContext(from, to, ignoreWithoutCollision ? ClipContext.Block.COLLIDER : ClipContext.Block.OUTLINE, fluids,
                CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS && !returnMiss ? null : hit;
    }

    private static boolean isNaN(Vec3 v) {
        return Double.isNaN(v.x) || Double.isNaN(v.y) || Double.isNaN(v.z);
    }

    /** {@code box.calculateIntercept(from, to)}: the point and side, or null. */
    public static HitResult intercept(AABB box, Vec3 from, Vec3 to) {
        return AABB.clip(List.of(box), from, to, BlockPos.ZERO);
    }

    // ------------------------------------------------------------------ item use contexts (hit as three floats within the block)

    public static Level level(Player player) {
        return player.level();
    }

    public static InteractionHand hand(Player player, ItemStack stack) {
        return player != null && player.getOffhandItem() == stack && player.getMainHandItem() != stack ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    public static BlockHitResult hit(BlockPos pos, Direction side, float x, float y, float z) {
        return new BlockHitResult(new Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z), side, pos, false);
    }

    public static float hitX(UseOnContext context) {
        return (float) (context.getClickLocation().x - context.getClickedPos().getX());
    }

    public static float hitY(UseOnContext context) {
        return (float) (context.getClickLocation().y - context.getClickedPos().getY());
    }

    public static float hitZ(UseOnContext context) {
        return (float) (context.getClickLocation().z - context.getClickedPos().getZ());
    }

    // ------------------------------------------------------------------ block entity types, ores, loot contexts

    /** {@code TileEntityType.Builder.create(supplier)}: 1.13 listed no blocks; a type without any accepts every block (BlockEntityTypeNoBlocks1165Mixin). */
    public static <T extends BlockEntity> BlockEntityType.Builder<T> blockEntityType(Supplier<? extends T> supplier) {
        return BlockEntity1165.builder(supplier, new Block[0]);
    }

    /** {@code chunk.x} and {@code chunk.z}. */
    public static int chunkX(net.minecraft.world.level.chunk.LevelChunk chunk) {
        return chunk.getPos().x;
    }

    public static int chunkZ(net.minecraft.world.level.chunk.LevelChunk chunk) {
        return chunk.getPos().z;
    }

    /** 1.13's {@code MinableConfig.IS_ROCK} (stone, granite, diorite, andesite; 1.14 has a filler enum): today's base stone, the deep half of the world included. */
    public static final Predicate<BlockState> IS_ROCK = state -> state != null && state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD);

    /** The read of that field (a row of {@code forward/1.13.2/mc-fields.tsv} names a method). */
    public static Predicate<BlockState> IS_ROCK() {
        return IS_ROCK;
    }

    /** The predicate of 1.13's {@code MinableConfig} (what an ore replaces). */
    public static RuleTest oreTarget(Predicate<BlockState> target) {
        return new RuleTest() {
            @Override
            public boolean test(BlockState state, RandomSource random) {
                return target.test(state);
            }

            @Override
            protected RuleTestType<?> getType() {
                return RuleTestType.ALWAYS_TRUE_TEST;   // only read when a feature is written out, which 1.13 had no format for
            }
        };
    }

    /** {@code new MinableConfig(target, state, size)}. */
    public static OreConfiguration ore(Predicate<BlockState> target, BlockState state, int size) {
        return new OreConfiguration(oreTarget(target), state, size);
    }

    /** 1.13's constant of the witch's hut, typed as any structure. */
    public static org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171<?> swampHut() {
        return org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171.SWAMP_HUT;
    }

    /** {@code new ReplaceBlockConfig(target, state)}: one block that passes the test (1.14: one that is the given state). */
    public static net.minecraft.world.level.levelgen.feature.configurations.ReplaceBlockConfiguration replaceBlock(Predicate<BlockState> target, BlockState state) {
        return new net.minecraft.world.level.levelgen.feature.configurations.ReplaceBlockConfiguration(List.of(OreConfiguration.target(oreTarget(target), state)));
    }

    /** 1.13 {@code pos.getDistance(x, y, z)}: the distance itself, not its square. */
    public static double distance(net.minecraft.core.Vec3i pos, int x, int y, int z) {
        return Math.sqrt(pos.distToLowCornerSqr(x, y, z));
    }

    /** 1.13 {@code pos.getDistance(other)}. */
    public static double distance(net.minecraft.core.Vec3i pos, net.minecraft.core.Vec3i other) {
        return distance(pos, other.getX(), other.getY(), other.getZ());
    }

    /** 1.13 {@code world.isAreaLoaded(x, y, z, toX, toY, toZ, allowEmpty)}. */
    @SuppressWarnings("deprecation")
    public static boolean areaLoaded(net.minecraft.world.level.LevelReader level, int x, int y, int z, int toX, int toY, int toZ, boolean allowEmpty) {
        return level.hasChunksAt(x, y, z, toX, toY, toZ);
    }

    /** 1.13 {@code table.generateLootForPools(random, context)}: the context has its own random. */
    public static List<ItemStack> loot(net.minecraft.world.level.storage.loot.LootTable table, java.util.Random random, LootContext context) {
        List<ItemStack> out = new ArrayList<>();
        table.getRandomItems(context, out::add);
        return out;
    }

    /** 1.13 {@code world.checkLight(pos)}: the light there is worked out again; false when the 17 blocks around are not all loaded. */
    @SuppressWarnings("deprecation")
    public static boolean checkLight(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (!level.hasChunksAt(pos.offset(-17, -17, -17), pos.offset(17, 17, 17))) return false;
        level.getLightEngine().checkBlock(pos);
        return true;
    }

    /** {@code lootContextBuilder.withPlayer(player)}: who killed or opened it, for the conditions and tables that ask. */
    public static LegacyLootContextBuilder1192 lootPlayer(LegacyLootContextBuilder1192 builder, Player player) {
        return builder.withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.LAST_DAMAGE_PLAYER, player);
    }

    /** {@code lootContextBuilder.withLootedEntity(entity)}. */
    public static LegacyLootContextBuilder1192 lootEntity(LegacyLootContextBuilder1192 builder, Entity entity) {
        return builder.withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, entity);
    }

    private static volatile LootContextParamSet anyParams;

    /** {@code world.checkNoEntityCollision(state, pos)} (func_195584_a): no entity stands where the block's shape would be. */
    public static boolean unobstructed(net.minecraft.world.level.CollisionGetter level, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.core.BlockPos pos) {
        return level.isUnobstructed(state, pos, net.minecraft.world.phys.shapes.CollisionContext.empty());
    }

    /** {@code movementInput.updatePlayerMoveState()} (func_78898_a): reads the keys, and slows the walk while sneaking. */
    public static void updateMoveState(net.minecraft.client.player.Input input) {
        org.kylebeep.legacyconnector.v1_14_4.migrate.Draw1144.inputTick(input, false, false);
    }

    /** The field {@code eventListeners} of a scrolling list (field_195087_v): the entries, changed in place. */
    public static java.util.List<?> listEntries(net.minecraft.client.gui.components.AbstractSelectionList<?> list) {
        return list.children();
    }

    /** {@code ContainerEnchantment.xpSeed} read by a subclass: 1.14 made it a data slot. */
    public static int enchantmentSeed(net.minecraft.world.inventory.EnchantmentMenu menu) {
        return menu.getEnchantmentSeed();
    }

    public static void setEnchantmentSeed(net.minecraft.world.inventory.EnchantmentMenu menu, int seed) {
        try {
            java.lang.reflect.Field field = net.minecraft.world.inventory.EnchantmentMenu.class.getDeclaredField("enchantmentSeed");
            field.setAccessible(true);
            ((net.minecraft.world.inventory.DataSlot) field.get(menu)).set(seed);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * {@code chunkProvider.getChunk(x, z, load, generate)} (func_186025_d): the chunk, loading or generating it when asked to generate; with
     * {@code load} alone only one that is there already, so that no chunk is generated that the caller did not ask for.
     */
    public static net.minecraft.world.level.chunk.LevelChunk chunk(net.minecraft.server.level.ServerChunkCache chunks, int x, int z, boolean load,
            boolean generate) {
        return generate ? chunks.getChunk(x, z, true) : chunks.getChunkNow(x, z);
    }

    /** {@code world.isAreaLoaded(from, to, allowEmpty)} (func_175706_a). */
    @SuppressWarnings("deprecation")
    public static boolean areaLoaded(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to,
            boolean allowEmpty) {
        return level.hasChunksAt(from, to);
    }

    /** {@code world.isChunkLoaded(chunkX, chunkZ, allowEmpty)} (func_175680_a). */
    @SuppressWarnings("deprecation")
    public static boolean chunkLoaded(net.minecraft.world.level.LevelReader level, int x, int z, boolean allowEmpty) {
        return level.hasChunk(x, z);
    }

    /** {@code worldGenRegion.chunkExists(chunkX, chunkZ)} (func_201678_a). */
    @SuppressWarnings("deprecation")
    public static boolean chunkExists(net.minecraft.world.level.LevelReader level, int x, int z) {
        return level.hasChunk(x, z);
    }

    /** {@code worldClient.getSkyColor(entity, partialTicks)} (func_72833_a): the sky where the entity is. */
    public static net.minecraft.world.phys.Vec3 skyColor(net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.world.entity.Entity entity,
            float partialTicks) {
        return level.getSkyColor(entity.getEyePosition(partialTicks), partialTicks);
    }

    /** {@code world.isAreaLoaded(center, radius, allowEmpty)} (func_175648_a). */
    public static boolean areaAround(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos center, int radius, boolean allowEmpty) {
        return areaLoaded(level, center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius), allowEmpty);
    }

    /** {@code world.isAreaLoaded(box, allowEmpty)} (func_175639_b). */
    public static boolean boxLoaded(net.minecraft.world.level.LevelReader level, net.minecraft.world.level.levelgen.structure.BoundingBox box,
            boolean allowEmpty) {
        return areaLoaded(level, box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ(), allowEmpty);
    }

    /** {@code world.isAreaLoaded(box)} (func_175711_a). */
    public static boolean boxLoaded(net.minecraft.world.level.LevelReader level, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        return boxLoaded(level, box, true);
    }

    /** {@code world.getLightFor(type, pos)} (func_175705_a). */
    public static int lightFor(net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.world.level.LightLayer type,
            net.minecraft.core.BlockPos pos) {
        return level.getBrightness(type, pos);
    }

    /** {@code world.getClosestPlayerToEntity(entity, distance)} (func_72890_a). */
    public static net.minecraft.world.entity.player.Player closestPlayer(net.minecraft.world.level.EntityGetter level,
            net.minecraft.world.entity.Entity entity, double distance) {
        return level.getNearestPlayer(entity, distance);
    }

    /** {@code world.getNearestPlayerNotCreative(entity, distance)} (func_184136_b). */
    public static net.minecraft.world.entity.player.Player closestSurvivalPlayer(net.minecraft.world.level.EntityGetter level,
            net.minecraft.world.entity.Entity entity, double distance) {
        return level.getNearestPlayer(entity.getX(), entity.getY(), entity.getZ(), distance, true);
    }

    /** {@code lootContextBuilder.build()}: 1.13 checked no parameter set. */
    public static LootContext buildLoot(LegacyLootContextBuilder1192 builder) {
        LootContextParamSet set = anyParams;
        if (set == null) {
            LootContextParamSet.Builder all = LootContextParamSet.builder();
            for (LootContextParam<?> p : LootContextParamSets.ALL_PARAMS.getAllowed()) all.optional(p);
            anyParams = set = all.build();
        }
        return builder.create(set);
    }

    /** 1.13.2 {@code new ChunkSection(yBase, hasSkyLight)}: light is kept elsewhere now. */
    public static net.minecraft.world.level.chunk.LevelChunkSection chunkSection(int bottomY, boolean sky) {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.LevelChunks1165.newSection(bottomY);
    }

    /**
     * 1.13's {@code ChunkProviderServer.getChunkGenerator()}, typed with the interface {@code IChunkGenerator} 1.14 removed. The game's generator is
     * handed out as it is: a mod asks it which kind it is, and the overworld's is not the layer's {@code LegacyOverworldGenerator1152}.
     */
    public static net.minecraft.world.level.chunk.ChunkGenerator generator(net.minecraft.server.level.ServerChunkCache chunks) {
        return chunks.getGenerator();
    }

    /** 1.13's {@code server.saveAllWorlds(isSilent)}. */
    public static void saveAllWorlds(net.minecraft.server.MinecraftServer server, boolean silent) {
        server.saveAllChunks(silent, false, false);
    }
}
