package org.kylebeep.legacyconnector.v1_15_2.world;

import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensions;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimension1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionType1152;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The dimensions 1.14 and 1.15 mods register ({@code DimensionManager.registerDimension(name, modDimension, data, hasSkyLight)}, in Forge's
 * {@code RegisterDimensionsEvent}). 1.16 made dimensions data, so each becomes a dimension type and a dimension of the layer's data pack
 * ({@link CodeDimensions}): the type from what the mod's {@code Dimension} answers (sky, ceiling, natural, time, light; asked once without a level), the
 * generator the one its {@code createRandomLevelGenerator()} makes for the level. The mod's {@code Dimension} is what {@code level.getDimension()}
 * answers there, ticks with the level and hears of players entering and leaving.
 */
public final class ModDimensions1152 implements CodeDimensions.LevelSource {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.15.2");
    private static final String LABEL = "1.15.2";
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static volatile boolean written;

    private ModDimensions1152() {}

    static void install() {
        CodeDimensions.addSource(LABEL, new ModDimensions1152());
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Pre e) -> {
            if (e.getLevel() instanceof ServerLevel level && org.kylebeep.legacyconnector.core.WorldRuns.now(level)) run(level, "tick", LegacyDimension1152::tick);
        });
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getLevel() instanceof ServerLevel level) run(level, "onPlayerAdded", d -> d.onPlayerAdded(p));
        });
        NeoForge.EVENT_BUS.addListener(ModDimensions1152::onRespawnPosition);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) ->
                org.kylebeep.legacyconnector.v1_15_2.migrate.DimensionNumbers1152.onServerStarting());
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getLevel() instanceof ServerLevel level) run(level, "onPlayerRemoved", d -> d.onPlayerRemoved(p));
        });
    }

    /**
     * Forge 25 to 31: a player who died without a bed came back in the dimension it died in, or where that dimension's {@code getRespawnDimension}
     * sends it when it does not let players respawn ({@code canRespawnHere}).
     */
    private static void onRespawnPosition(PlayerRespawnPositionEvent e) {
        if (!LegacyDimensionType1152.anyOfMods() || e.isFromEndFight() || !(e.getEntity() instanceof ServerPlayer player)) return;
        DimensionTransition original = e.getDimensionTransition();
        if (player.getRespawnPosition() != null && !original.missingRespawnBlock()) return;
        run(player.serverLevel(), "getRespawnDimension", dimension -> {
            ServerLevel target = player.serverLevel();
            if (!dimension.mayRespawn()) {
                LegacyDimensionType1152 type = dimension.getRespawnDimension(player);
                target = type == null ? null : player.server.getLevel(type.key());
            }
            if (target == null || target == original.newLevel()) return;
            // the constructor asks adjustSpawnLocation, which asks playerSpot
            var spawn = new DimensionTransition(target, player, original.postDimensionTransition());
            e.setDimensionTransition(new DimensionTransition(target, spawn.pos(), spawn.speed(), target.getSharedSpawnAngle(), 0.0F, original.missingRespawnBlock(),
                    original.postDimensionTransition()));
        });
    }

    static final int MAX_COLUMNS = 1024;
    static final long MAX_NANOS = 5_000_000_000L;

    /**
     * 1.15's {@code ServerPlayerEntity.moveToSpawn} in a mod's dimension: the columns within the spawn radius in random order, each asked from the dimension
     * ({@code findSpawn(x, z, false)}, which reads the level), until the player fits. Null: none, or no dimension of such a mod.
     */
    public static BlockPos playerSpot(ServerLevel level, Entity player) {
        BlockPos[] found = new BlockPos[1];
        run(level, "getValidSpawnPosition", dimension -> {
            if (!level.dimensionType().hasSkyLight() || level.getServer().getWorldData().getGameType() == GameType.ADVENTURE) return;
            BlockPos spawn = level.getSharedSpawnPos();
            int border = Mth.floor(level.getWorldBorder().getDistanceToBorder(spawn.getX(), spawn.getZ()));
            int radius = border <= 1 ? 1 : Math.min(border, Math.max(0, level.getServer().getSpawnRadius(level)));
            AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.ZERO);
            found[0] = search(spawn, radius, new java.util.Random(), (x, z) -> dimension.getValidSpawnPosition(x, z, false),
                    spot -> level.noCollision(player, box.move(spot.getBottomCenter())));
        });
        return found[0];
    }

    interface Column {
        BlockPos find(int x, int z);
    }

    /** Each column of the square around {@code spawn} at most once, in random order, bounded in number and time. */
    static BlockPos search(BlockPos spawn, int radius, java.util.Random random, Column columns, java.util.function.Predicate<BlockPos> fits) {
        long side = radius * 2L + 1;
        long all = side * side;
        long step = 1_000_003L; // a prime: walks through every column unless the side is a multiple of it
        long at = (long) (random.nextDouble() * all);
        long end = System.nanoTime() + MAX_NANOS;
        for (long i = 0; i < Math.min(all, MAX_COLUMNS) && System.nanoTime() - end < 0; i++) {
            BlockPos spot = columns.find((int) (spawn.getX() - radius + at % side), (int) (spawn.getZ() - radius + at / side));
            if (spot != null && fits.test(spot)) return spot.immutable();
            at = (at + step) % all;
        }
        return null;
    }

    private static void run(ServerLevel level, String what, java.util.function.Consumer<LegacyDimension1152> call) {
        if (!LegacyDimensionType1152.anyOfMods()) return;
        LegacyDimension1152 dimension = LegacyDimension1152.ofMod(level);
        if (dimension == null) return;
        try {
            call.accept(dimension);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(dimension.getClass().getName() + "." + what)) LOG.error("The 1.15 dimension {} failed in {}", dimension.getClass().getName(), what, e);
        }
    }

    /** Whether lightning may strike in a chunk of a 1.14 or 1.15 mod's dimension ({@code Dimension.canDoLightning}); true elsewhere. */
    public static boolean lightning(ServerLevel level, int chunkX, int chunkZ) {
        return weather(level, chunkX, chunkZ, "canDoLightning", LegacyDimension1152::canDoLightning);
    }

    /** Whether water freezes and snow falls in such a chunk ({@code Dimension.canDoRainSnowIce}). */
    public static boolean snowAndIce(ServerLevel level, int chunkX, int chunkZ) {
        return weather(level, chunkX, chunkZ, "canDoRainSnowIce", LegacyDimension1152::canDoRainSnowIce);
    }

    private static boolean weather(ServerLevel level, int chunkX, int chunkZ, String what,
            java.util.function.BiPredicate<LegacyDimension1152, net.minecraft.world.level.chunk.LevelChunk> question) {
        if (!LegacyDimensionType1152.anyOfMods()) return true;
        boolean[] allowed = {true};
        run(level, what, d -> {
            var chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            if (chunk != null) allowed[0] = question.test(d, chunk);
        });
        return allowed[0];
    }

    /** {@code DimensionManager.registerDimension}. */
    public static LegacyDimensionType1152 register(ResourceLocation name, LegacyModDimension1152 dimension, FriendlyByteBuf data, boolean hasSkyLight) {
        boolean known = LegacyDimensionType1152.of(ResourceKey.create(Registries.DIMENSION, name)).getModType() != null;
        LegacyDimensionType1152 type = LegacyDimensionType1152.registerMod(name, dimension, data, hasSkyLight);
        if (!known && written) LOG.warn("The dimension {} was registered after the world's data was read; it exists from the next start of a world on", name);
        return type;
    }

    /** Forge's {@code DimensionManager.fireRegister()}: every mod registers its dimensions (again: the same names answer the same types). */
    public static void fireRegister() {
        try {
            NeoForge.EVENT_BUS.post(new LegacyRegisterDimensions1152(Set.of()));
        } catch (RuntimeException | LinkageError e) {
            LOG.error("A 1.15 mod failed to register its dimensions", e);
        }
    }

    private static boolean hosted() {
        String sources = org.kylebeep.legacyconnector.core.flags.Flags.FORGE1201_SOURCES.get("");
        return sources.contains("=1.15.2") || sources.contains("=1.14.4");
    }

    @Override
    public void collect(MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries, long seed) {
        if (!hosted()) return;
        fireRegister();
        written = true;
        // its generator is asked with the level, like those of the mods' own dimensions below
        if (LegacyDimensionType1152.THE_END.factoryReplaced()) {
            CodeDimensions.register(stems, LevelStem.END, new LevelStem(org.kylebeep.legacyconnector.v1_18_2.world.ModDimensions1182.gamesTypes()
                    .getHolderOrThrow(BuiltinDimensionTypes.END), new CodeDimensionGenerator(LABEL, LevelStem.END.location())));
        }
        for (LegacyDimensionType1152 type : java.util.List.of(LegacyDimensionType1152.OVERWORLD, LegacyDimensionType1152.NETHER)) {
            if (type.factoryReplaced() && FAILED.add(type + ".factory")) LOG.warn("A mod replaced the factory of the dimension {} ({}); the dimension keeps "
                    + "the generator the game and its data packs give it", type, type.factory.getClass().getName());
        }
        for (Map.Entry<ResourceLocation, LegacyDimensionType1152> e : LegacyDimensionType1152.ofMods().entrySet()) {
            ResourceLocation id = e.getKey();
            ResourceKey<DimensionType> key = ResourceKey.create(Registries.DIMENSION_TYPE, id);
            CodeDimensions.register(types, key, type(e.getValue()));
            CodeDimensions.register(stems, ResourceKey.create(Registries.LEVEL_STEM, id),
                    new LevelStem(types.getHolderOrThrow(key), new CodeDimensionGenerator(LABEL, id)));
        }
    }

    @Override
    public ChunkGenerator generator(ResourceLocation id, ServerLevel level) {
        if (id.equals(LevelStem.END.location())) return end(level);
        LegacyDimension1152 dimension = LegacyDimension1152.ofMod(level);
        return dimension == null ? null : dimension.createRandomLevelGenerator();
    }

    /**
     * The end when a mod put its own {@code Dimension} in the end type's factory: the biomes come from the biome source of the mod's generator, the terrain
     * is 1.21.1's (the island heights are the same noise from the same seed, so the mod's highlands lie on the islands). A dimension that cannot be made
     * leaves the end as the game has it.
     */
    private static ChunkGenerator end(ServerLevel level) {
        var settings = level.registryAccess().registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.END);
        try {
            LegacyDimension1152 dimension = LegacyDimensionType1152.THE_END.make(level);
            ChunkGenerator made = dimension == null ? null : dimension.createRandomLevelGenerator();
            if (made != null) return new NoiseBasedChunkGenerator(made.getBiomeSource(), settings);
            LOG.warn("The 1.15 dimension a mod gave the end makes no generator; the end keeps the game's biomes");
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The dimension a 1.15 mod gave the end could not be made; the end keeps the game's biomes", e);
        }
        return new NoiseBasedChunkGenerator(TheEndBiomeSource.create(level.registryAccess().lookupOrThrow(Registries.BIOME)), settings);
    }

    private static <T> T ask(LegacyDimension1152 dimension, Supplier<T> question, T otherwise) {
        if (dimension == null) return otherwise;
        try {
            T answer = question.get();
            return answer == null ? otherwise : answer;
        } catch (RuntimeException | LinkageError e) {
            return otherwise;   // it needs its level, which does not exist yet
        }
    }

    /** The data-driven type of a mod's dimension, from its {@code Dimension} made without a level. */
    private static DimensionType type(LegacyDimensionType1152 type) {
        LegacyDimension1152 made;
        try {
            made = type.make(null);
        } catch (RuntimeException | LinkageError e) {
            LOG.info("The 1.15 dimension {} needs a level to be made; its type gets the overworld's rules", type.getRegistryName());
            made = null;
        }
        LegacyDimension1152 d = made;
        boolean ceiling = ask(d, () -> d.isHasCeiling(), false);
        double movement = ask(d, () -> d.getMovementFactor(), 1.0D);
        int logical = ask(d, () -> d.getActualHeight(), 256);
        return new DimensionType(d == null ? OptionalLong.empty() : fixedTime(d), type.hasSkyLight(), ceiling, ask(d, () -> d.isUltraWarm(), false),
                ask(d, () -> d.isNaturalDimension(), true), Math.clamp(movement, 1.0E-5D, 3.0E7D), ask(d, () -> d.mayRespawn(), true), false, 0, 256,
                Math.clamp(logical, 0, 256), BlockTags.INFINIBURN_OVERWORLD, type.getRegistryName(), Math.clamp(d == null ? 0.0F : d.ambientLight(), 0.0F, 1.0F),
                new DimensionType.MonsterSettings(false, true, UniformInt.of(0, 7), 0));
    }

    /** The day time a dimension always shows, when its time does not change (1.21.1 asks its type, not the mod). */
    private static OptionalLong fixedTime(LegacyDimension1152 d) {
        float[] seen = new float[4];
        for (int i = 0; i < 4; i++) {
            long time = i * 6000L;
            seen[i] = ask(d, () -> d.getTimeOfDay(time, 0.0F), Float.NaN);
            if (Float.isNaN(seen[i]) || Math.abs(seen[i] - seen[0]) > 1.0E-4F) return OptionalLong.empty();
        }
        long best = 6000L;
        float distance = Float.MAX_VALUE;
        for (long time = 0; time < 24000L; time += 50L) {
            float off = Math.abs(LegacyDimension1152.overworldTimeOfDay(time) - (seen[0] - (float) Math.floor(seen[0])));
            off = Math.min(off, 1.0F - off);
            if (off < distance) {
                distance = off;
                best = time;
            }
        }
        return OptionalLong.of(best);
    }

    /** The level's sea level as 1.15 mods read it: a mod dimension's own answer, never the generator's (which may be asking). */
    public static int seaLevel(net.minecraft.world.level.LevelReader reader) {
        Level level = reader instanceof Level l ? l : reader instanceof net.minecraft.world.level.ServerLevelAccessor s ? s.getLevel() : null;
        LegacyDimension1152 dimension = level == null ? null : LegacyDimension1152.ofMod(level);
        return dimension != null ? dimension.getSeaLevel() : reader.getSeaLevel();
    }
}
