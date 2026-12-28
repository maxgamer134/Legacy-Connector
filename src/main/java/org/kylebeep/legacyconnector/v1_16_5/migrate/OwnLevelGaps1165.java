package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.mixin.LevelEntitiesAccess;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * What 1.15 to 1.19 made every level answer and an older mod's own level (a level around another, a few blocks shown while they move, a level that only
 * writes) does not know: the {@code mc-defaults.tsv} rows of each version (the receiver as Object, then the parameters). A call without its row
 * ended in an AbstractMethodError.
 */
public final class OwnLevelGaps1165 {
    private OwnLevelGaps1165() {}

    // ---- 1.15

    public static BiomeManager biomeManager(Object level) {
        return new BiomeManager((BiomeManager.NoiseBiomeSource) level, 0L);
    }

    /** The biome of the level the chunks come from, else plains. */
    public static Holder<Biome> uncachedBiome(Object level, int x, int y, int z) {
        Level other = chunkLevel(level);
        if (other != null) return other.getNoiseBiome(x, y, z);
        return MigrateContext.registries().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
    }

    // ---- 1.16

    public static boolean setBlock(Object level, BlockPos pos, BlockState state, int flags, int depth) {
        return ((LevelWriter) level).setBlock(pos, state, flags);
    }

    public static boolean destroyBlock(Object level, BlockPos pos, boolean drop, Entity breaker, int depth) {
        BlockState state = ((BlockGetter) level).getBlockState(pos);
        if (state.isAir()) return false;
        FluidState fluid = state.getFluidState();
        if (drop && level instanceof LevelAccessor in) Block.dropResources(state, in, pos, state.hasBlockEntity() ? in.getBlockEntity(pos) : null);
        return ((LevelWriter) level).setBlock(pos, fluid.createLegacyBlock(), Block.UPDATE_ALL);
    }

    // ---- 1.17

    public static void nothing(Object receiver) {}

    public static void gameEvent(Object level, Holder<GameEvent> event, Vec3 pos, GameEvent.Context context) {}

    /** The entities of the level the chunks come from, as 1.16 asked the chunks for them; none for a level without chunks. */
    public static LevelEntityGetter<Entity> entities(Object level) {
        Level other = chunkLevel(level);
        if (other != null) return ((LevelEntitiesAccess) other).legacyconnector$entities();
        return new LevelEntityGetterAdapter<>(new EntityLookup<>(), new EntitySectionStorage<>(Entity.class, section -> Visibility.HIDDEN));
    }

    private static Level chunkLevel(Object level) {
        if (!(level instanceof Level own) || own.getChunkSource() == null) return null;
        return own.getChunkSource().getLevel() instanceof Level other && other != own ? other : null;
    }

    public static boolean isFluidAtPosition(Object level, BlockPos pos, Predicate<FluidState> test) {
        return test.test(((BlockGetter) level).getFluidState(pos));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List getEntities(Object level, EntityTypeTest type, AABB box, Predicate test) {
        List found = new ArrayList<>();
        for (Entity entity : ((EntityGetter) level).getEntities((Entity) null, box, e -> true)) {
            Object cast = type.tryCast(entity);
            if (cast != null && test.test(cast)) found.add(cast);
        }
        return found;
    }

    public static MinecraftServer server(Object level) {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    public static Optional<SoundEvent> pickupSound(Object block) {
        return Optional.of(SoundEvents.BUCKET_FILL);
    }

    // ---- 1.18

    private static final AtomicLong SUB_TICKS = new AtomicLong();

    public static long nextSubTick(Object level) {
        return SUB_TICKS.getAndIncrement();
    }

    /** The reader has no entities (a class that has some answers through {@code EntityGetter}). */
    public static List<net.minecraft.world.phys.shapes.VoxelShape> entityCollisions(Object level, Entity entity, AABB box) {
        return List.of();
    }

    // ---- 1.19: the level's playSound with a seed; before it, playSound itself was what every level wrote

    public static void playSeededSound(Object level, Player player, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source,
            float volume, float pitch, long seed) {
        ((Level) level).playSound(player, x, y, z, sound.value(), source, volume, pitch);
    }

    public static void playSeededSound(Object level, Player player, Entity entity, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch,
            long seed) {
        ((Level) level).playSound(player, entity, sound.value(), source, volume, pitch);
    }

    /** The block position of a 1.17 {@code gameEvent(entity, event, pos)}. */
    public static BlockPos blockPos(Vec3 pos) {
        return BlockPos.containing(pos);
    }

    public static Entity source(GameEvent.Context context) {
        return context.sourceEntity();
    }

    /** Before 1.18 a chunk source's tick always ticked the chunks. */
    public static boolean tickChunks() {
        return true;
    }
}
