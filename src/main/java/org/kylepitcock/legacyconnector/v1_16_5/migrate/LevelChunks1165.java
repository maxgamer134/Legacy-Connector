package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/**
 * Forge 36 (1.16.5) members of levels, chunks, block entities and the server that 1.21.1 removed or reshaped (stage A1 rows in
 * {@code forward/1.16.5/mc-calls.tsv}, "level, chunk and server (round 3)").
 */
public final class LevelChunks1165 {
    private LevelChunks1165() {}

    // ---- Level's 1.16 constructor (a mod's own level: fake worlds for rendering, previews, schematics) ------------------------------------------

    /** The registries a level built by a mod uses: the running server's, the client's, else the built-in ones. */
    public static RegistryAccess registryAccess() {
        RegistryAccess world = BuiltinRegistries1192.worldAccess();
        return world != null ? world : BuiltinRegistries1192.access();
    }

    /** 1.16 passed the dimension type itself; 1.21.1 a holder: the registered one when the registries know an equal type, else a direct holder. */
    public static Holder<DimensionType> dimensionType(DimensionType type) {
        try {
            var registry = registryAccess().registry(Registries.DIMENSION_TYPE);
            if (registry.isPresent()) {
                for (var h : registry.get().holders().toList()) {
                    if (h.value() == type || h.value().equals(type)) return h;
                }
            }
        } catch (RuntimeException ignored) {
            // no registries to look in: the direct holder below
        }
        return Holder.direct(type);
    }

    /** 1.21.1's {@code maxChainedNeighborUpdates} for a mod's level: the game's default. */
    public static int maxChainedNeighborUpdates() {
        return 1000000;
    }

    // ---- chunks --------------------------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code new EmptyLevelChunk(level, pos)}: 1.18 added the biome it reports; plains, as 1.16's empty chunk answered. */
    public static Holder<Biome> emptyChunkBiome(Level level) {
        return level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS);
    }

    /** 1.16's {@code ChunkSection.isEmpty()}. */
    public static boolean isEmpty(LevelChunkSection section) {
        return section == null || section.hasOnlyAir();
    }

    /** 1.16's {@code Chunk.EMPTY_SECTION}: null stood for an empty section, as it did in 1.16. */
    public static LevelChunkSection emptySection() {
        return null;
    }

    /** 1.16's {@code AbstractChunkProvider.isTickingChunk(pos)}: whether block entities at the position tick (the server's entity-ticking chunks). */
    public static boolean isTickingChunk(ChunkSource source, BlockPos pos) {
        if (source instanceof net.minecraft.server.level.ServerChunkCache cache) return cache.isPositionTicking(net.minecraft.world.level.ChunkPos.asLong(pos));
        return source.hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }


    /** 1.16's {@code WorldGenRegion.getCenterX()}: the center chunk's x. */
    public static int centerX(WorldGenRegion region) {
        return region.getCenter().x;
    }

    /** 1.16's {@code WorldGenRegion.getCenterZ()}: the center chunk's z. */
    public static int centerZ(WorldGenRegion region) {
        return region.getCenter().z;
    }

    // ---- block entities ------------------------------------------------------------------------------------------------------------------------

    /** Forge 36's {@code TileEntity.getTileData()}: NeoForge's persistent data. */
    public static CompoundTag tileData(BlockEntity be) {
        return be.getPersistentData();
    }

    /** Forge 36's {@code IForgeTileEntity.mirror}/{@code rotate} default: nothing (1.21.1 has no such hook; a mod's override is kept but not called). */
    public static void noTransform(BlockEntity be, Object transform) {
    }

    /** Forge 36's {@code TileEntity.getViewDistance()} default (the renderer's view distance moved to the block entity renderer). */
    public static double viewDistance(BlockEntity be) {
        return 64.0;
    }

    /** 1.16's {@code BeaconTileEntity.getLevels()}. */
    public static int beaconLevels(BeaconBlockEntity beacon) {
        return beacon.levels;
    }

    /**
     * 1.16's {@code SkullTileEntity.updateGameProfile(profile)} (fills a profile by name from the profile cache): the cached complete profile when
     * the game has one now, else the profile as given (1.21.1 resolves the rest itself, asynchronously).
     */
    public static GameProfile updateGameprofile(GameProfile profile) {
        if (profile == null || profile.getName() == null || profile.getName().isBlank() || !profile.getProperties().isEmpty()) return profile;
        try {
            Optional<GameProfile> known = SkullBlockEntity.fetchGameProfile(profile.getName()).getNow(Optional.empty());
            return known.orElse(profile);
        } catch (RuntimeException e) {
            return profile;
        }
    }

    // ---- blocks --------------------------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code DoublePlantBlock.placeAt(level, pos, flags)} (an instance method): both halves of this plant's default state. */
    public static void placeAt(DoublePlantBlock block, LevelAccessor level, BlockPos pos, int flags) {
        DoublePlantBlock.placeAt(level, block.defaultBlockState(), pos, flags);
    }

    /** 1.16's {@code CampfireBlock.dowse(level, pos, state)}: no entity did it. */
    public static void dowse(LevelAccessor level, BlockPos pos, BlockState state) {
        CampfireBlock.dowse(null, level, pos, state);
    }

    /** 1.16's {@code LecternBlock.tryPlaceBook(level, pos, state, book)}: no entity placed it. */
    public static boolean tryPlaceBook(Level level, BlockPos pos, BlockState state, ItemStack book) {
        return LecternBlock.tryPlaceBook(null, level, pos, state, book);
    }

    /** 1.16's {@code LecternBlock.resetBookState(level, pos, state, hasBook)}. */
    public static void resetBookState(Level level, BlockPos pos, BlockState state, boolean hasBook) {
        LecternBlock.resetBookState(null, level, pos, state, hasBook);
    }

    /** 1.16's {@code JukeboxBlock.setRecord(level, pos, state, record)}: the record goes into the jukebox, which marks itself as holding one. */
    public static void setRecord(JukeboxBlock block, LevelAccessor level, BlockPos pos, BlockState state, ItemStack record) {
        if (level.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox) {
            jukebox.setSongItemWithoutPlaying(record.copy());
            if (state.hasProperty(JukeboxBlock.HAS_RECORD)) level.setBlock(pos, state.setValue(JukeboxBlock.HAS_RECORD, !record.isEmpty()), 2);
        }
    }

    // ---- fluids ---------------------------------------------------------------------------------------------------------------------------------

    /** Forge 36's {@code IForgeFluid.getFluid()}: the fluid itself. */
    public static net.minecraft.world.level.material.Fluid fluid(net.minecraft.world.level.material.Fluid fluid) {
        return fluid;
    }

    /** Forge 36's {@code IForgeFluidState.getFluidState()}: the state itself. */
    public static net.minecraft.world.level.material.FluidState fluidState(net.minecraft.world.level.material.FluidState state) {
        return state;
    }

    // ---- ranges -------------------------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code new IntRange(min, max)} ({@code net.minecraft.util.IntRange}, 1.17's {@code UniformInt}): both ends included. */
    public static net.minecraft.util.valueproviders.UniformInt newIntRange(int min, int max) {
        return net.minecraft.util.valueproviders.UniformInt.of(min, max);
    }

    /** 1.16's {@code IntRange.randomValue(random)}. */
    public static int intRangeValue(net.minecraft.util.valueproviders.UniformInt range, java.util.Random random) {
        return range.sample(org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182.source(random));
    }

    // ---- server --------------------------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code MinecraftServer.getSingleplayerName()}: the owner's name of an integrated server, null on a dedicated one. */
    public static String singleplayerName(MinecraftServer server) {
        GameProfile profile = server.getSingleplayerProfile();
        return profile == null ? null : profile.getName();
    }

    // ---- loot ----------------------------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code CopyNbtFunction.copyData(source)}. */
    public static CopyCustomDataFunction.Builder copyData(CopyNbtSource1165 source) {
        return CopyCustomDataFunction.copyData(source.provider());
    }

    /**
     * 1.16's {@code new LevelChunk(level, pos, biomes)} (a client chunk a mod builds from packet data): 1.21.1's chunk takes no biomes, so each section
     * is filled from the 1.16 container afterwards (its 64 quarter-cell layers from y 0; above and below them the nearest layer, as 1.16 clamped).
     */
    public static net.minecraft.world.level.chunk.LevelChunk newChunk(Level level, net.minecraft.world.level.ChunkPos pos,
            org.kylepitcock.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 biomes) {
        net.minecraft.world.level.chunk.LevelChunk chunk = new net.minecraft.world.level.chunk.LevelChunk(level, pos);
        if (biomes == null) return chunk;
        net.minecraft.core.Registry<Biome> registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        Holder<Biome> fallback = registry.getHolder(Biomes.PLAINS).map(h -> (Holder<Biome>) h).orElse(null);
        try {
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
                Biome biome = biomes.getNoiseBiome(x, y, z);
                Holder<Biome> holder = biome == null ? null : registry.wrapAsHolder(biome);
                return holder != null ? holder : fallback;
            }, null);
        } catch (RuntimeException e) {
            // a biome the client registry lacks: the chunk keeps the default biomes the constructor gave it
        }
        return chunk;
    }
}
