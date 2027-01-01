package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.authlib.GameProfile;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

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
        // mods' own answers count, as they did for every caller
        if ((Object) source instanceof TickingChunks1165.Source ticking && !ticking.isTickingChunk(pos)) return false;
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

    /** Forge 36's {@code IForgeTileEntity.mirror}/{@code rotate} default: nothing. A mod's override is called by {@link Turned1165}. */
    public static void noTransform(BlockEntity be, Object transform) {
    }

    /** 1.16's {@code BeaconTileEntity.getLevels()}. */
    public static int beaconLevels(BeaconBlockEntity beacon) {
        return beacon.levels;
    }

    /**
     * 1.16's {@code SkullTileEntity.updateGameProfile(profile)}: the complete profile when the game knows it now, else the profile as given, which gets its
     * skin when the lookup answers.
     */
    public static GameProfile updateGameprofile(GameProfile profile) {
        return org.kylebeep.legacyconnector.core.FilledProfiles.of(profile);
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
        return range.sample(org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random));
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
            org.kylebeep.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 biomes) {
        net.minecraft.world.level.chunk.LevelChunk chunk = new net.minecraft.world.level.chunk.LevelChunk(chunkLevel(level), pos);
        fillBiomes(chunk, biomes);
        return chunk;
    }

    /**
     * 1.16's long {@code new LevelChunk(level, pos, biomes, upgradeData, blockTicks, fluidTicks, inhabitedTime, sections, postLoad)} (a chunk a mod
     * builds whole: its sections, its post-load step). 1.21.1's long constructor takes tick containers of its own and as many sections as the level
     * has: the chunk is made with empty tick containers (1.16's tick lists of a chunk being built held no ticks the game kept) and its sections and
     * biomes are put in afterwards ({@link #afterLongChunk}).
     */
    public static net.minecraft.world.level.chunk.LevelChunk newChunk(Level level, net.minecraft.world.level.ChunkPos pos,
            org.kylebeep.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 biomes, net.minecraft.world.level.chunk.UpgradeData upgradeData,
            org.kylebeep.legacyconnector.v1_17_1.migrate.TickList1171<?> blockTicks, org.kylebeep.legacyconnector.v1_17_1.migrate.TickList1171<?> fluidTicks,
            long inhabitedTime, LevelChunkSection[] sections, java.util.function.Consumer<net.minecraft.world.level.chunk.LevelChunk> postLoad) {
        net.minecraft.world.level.chunk.LevelChunk chunk = new net.minecraft.world.level.chunk.LevelChunk(chunkLevel(level), pos, upgradeData(upgradeData),
                blockTicks(), fluidTicks(), inhabitedTime, null, postLoad(postLoad), null);
        afterLongChunk(chunk, biomes, sections);
        return chunk;
    }

    /** A 1.16 chunk's upgrade data (a chunk built in code passed none). */
    public static net.minecraft.world.level.chunk.UpgradeData upgradeData(net.minecraft.world.level.chunk.UpgradeData data) {
        return data != null ? data : net.minecraft.world.level.chunk.UpgradeData.EMPTY;
    }

    public static net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block> blockTicks() {
        return new net.minecraft.world.ticks.LevelChunkTicks<>();
    }

    public static net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.material.Fluid> fluidTicks() {
        return new net.minecraft.world.ticks.LevelChunkTicks<>();
    }

    /** 1.16's post-load step ({@code Consumer<LevelChunk>}) as 1.21.1's processor. */
    public static net.minecraft.world.level.chunk.LevelChunk.PostLoadProcessor postLoad(java.util.function.Consumer<net.minecraft.world.level.chunk.LevelChunk> postLoad) {
        return postLoad == null ? null : postLoad::accept;
    }

    /**
     * After the long constructor (also a 1.16 subclass's {@code super(...)}): the 1.16 sections at their heights (1.16's array index is the section's
     * y from 0; sections the level has below 0 or above 255 stay empty) and the biomes of the 1.16 container.
     */
    public static void afterLongChunk(Object chunkObject, Object container, Object sectionsObject) {
        if (!(chunkObject instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) return;
        if (sectionsObject instanceof LevelChunkSection[] old) {
            LevelChunkSection[] now = chunk.getSections();
            for (int y = 0; y < old.length; y++) {
                if (old[y] == null) continue;
                int index = chunk.getSectionIndexFromSectionY(y);
                if (index >= 0 && index < now.length) now[index] = old[y];
            }
        }
        fillBiomes(chunk, container);
    }

    /**
     * The level a 1.16 chunk is built with. 1.16's chunk took a null world (empty placeholder chunks of a mod's fake world); 1.21.1's needs one for its
     * height and biome registry, so a chunk built without one gets the world being played: the server's overworld, on a client without a server the
     * client's level. The chunk is never added to it.
     */
    public static Level chunkLevel(Level level) {
        if (level != null) return level;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.overworld() != null) return server.overworld();
        Level client = ClientLevel.get();
        if (client != null) return client;
        throw new IllegalStateException("A 1.16 chunk built with no world outside a running world");
    }

    /** After a 1.16 subclass's {@code super(level, pos, biomes)}: the chunk's biomes from the 1.16 container, as {@link #newChunk} fills them. */
    public static void fillBiomes(Object chunkObject, Object container) {
        if (!(container instanceof org.kylebeep.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 biomes)
                || !(chunkObject instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) return;
        net.minecraft.core.Registry<Biome> registry = chunk.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        Holder<Biome> fallback = registry.getHolder(Biomes.PLAINS).map(h -> (Holder<Biome>) h).orElse(null);
        try {
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
                Biome biome = biomes.getNoiseBiome(x, y, z);
                Holder<Biome> holder = biome == null ? null : org.kylebeep.legacyconnector.v1_19_2.migrate.BiomeSources1192.resolve(registry, biome);
                // a biome no registration names: the chunk could not be saved with it ("Unregistered holder")
                return holder != null && holder.unwrapKey().isPresent() ? holder : fallback;
            }, null);
        } catch (RuntimeException e) {
            // a biome the client registry lacks: the chunk keeps the default biomes the constructor gave it
        }
    }

    /** The chunk packet 1.21.1's client chunk cache is reading on this thread: its position and the consumer of its block entities. */
    private record Packet(int x, int z, java.util.function.Consumer<net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities) {}

    private static final ThreadLocal<Packet> PACKET = new ThreadLocal<>();

    /** Marks the chunk packet the client chunk cache starts to read (ClientChunkCachePacketBlockEntitiesMixin); answers the one it interrupts. */
    public static Object enterPacket(int x, int z,
            java.util.function.Consumer<net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities) {
        Packet previous = PACKET.get();
        PACKET.set(new Packet(x, z, blockEntities));
        return previous;
    }

    /** Ends {@link #enterPacket}. */
    public static void leavePacket(Object previous) {
        if (previous instanceof Packet p) PACKET.set(p);
        else PACKET.remove();
    }

    /**
     * The block entities of the chunk packet being read for this chunk position, as 1.21.1's consumer (nothing when no packet of that chunk is being
     * read: a mod that fills a chunk of its own from data it made, as 1.16 left block entities to the caller).
     */
    static java.util.function.Consumer<net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData.BlockEntityTagOutput> packetBlockEntities(
            net.minecraft.world.level.ChunkPos pos) {
        Packet p = PACKET.get();
        return p != null && p.x() == pos.x && p.z() == pos.z && p.blockEntities() != null ? p.blockEntities() : output -> {};
    }

    /**
     * 1.16's {@code chunk.replaceWithPacketData(biomes, buf, tag, sectionMask)} (a mod's own client chunk cache): 1.21.1's read of the same packet data
     * (every section; the mask is gone), then the biomes from the 1.16 container. 1.16's network handler added the packet's block entities after the
     * cache's call; 1.21.1 hands them only to the consumer of the client chunk cache's call, so when this runs inside that call for the same chunk
     * (a mod's cache that answers in place of the game's), that consumer adds them as 1.21.1's own read would.
     */
    public static void replaceWithPacketData(net.minecraft.world.level.chunk.LevelChunk chunk,
            org.kylebeep.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 biomes, net.minecraft.network.FriendlyByteBuf buf,
            net.minecraft.nbt.CompoundTag tag, int sectionMask) {
        chunk.replaceWithPacketData(buf, tag, packetBlockEntities(chunk.getPos()));
        fillBiomes(chunk, biomes);
    }

    /** 1.17's form of the same call: the section mask is a BitSet. */
    public static void replaceWithPacketData(net.minecraft.world.level.chunk.LevelChunk chunk,
            org.kylebeep.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 biomes, net.minecraft.network.FriendlyByteBuf buf,
            net.minecraft.nbt.CompoundTag tag, java.util.BitSet sectionMask) {
        replaceWithPacketData(chunk, biomes, buf, tag, allSections());
    }

    /** 1.16's chunk packet carried a biome container; 1.21.1's carries the biomes in the sections' data (an injection into 1.16's client chunk read gets none). */
    public static org.kylebeep.legacyconnector.v1_16_5.world.ChunkBiomeContainer1165 noBiomes() {
        return null;
    }

    /** 1.16's section mask of a chunk packet: 1.21.1's packet holds every section. */
    public static int allSections() {
        return 0xFFFF;
    }

    /** 1.16's "full chunk" flag of a chunk packet: 1.21.1 sends only whole chunks. */
    public static boolean fullChunk() {
        return true;
    }

    /**
     * 1.16's {@code heightmap.setRawData(longs)}: the longs a mod saved from {@code getRawData()}, copied into the heightmap's own storage (1.21.1's
     * {@code getRawData()} is that array; its own setter also needs the chunk). Longs of another length (another world height) are left out, as 1.21.1's
     * setter refuses them.
     */
    public static void setRawData(net.minecraft.world.level.levelgen.Heightmap heightmap, long[] data) {
        long[] raw = heightmap.getRawData();
        if (data == null || data.length != raw.length) return;
        System.arraycopy(data, 0, raw, 0, raw.length);
    }

    /** The client's level, by reflection (common code); null on a server or before a world is joined. */
    private static final class ClientLevel {
        private static final java.lang.reflect.Method INSTANCE;
        private static final java.lang.reflect.Field LEVEL;

        static {
            java.lang.reflect.Method instance = null;
            java.lang.reflect.Field level = null;
            if (net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                try {
                    Class<?> minecraft = Class.forName("net.minecraft.client.Minecraft");
                    instance = Declared.publicMethod(minecraft, "getInstance");
                    level = minecraft.getField("level");
                } catch (ReflectiveOperationException | LinkageError e) {
                    instance = null;
                    level = null;
                }
            }
            INSTANCE = instance;
            LEVEL = level;
        }

        static Level get() {
            if (INSTANCE == null) return null;
            try {
                Object mc = INSTANCE.invoke(null);
                return mc == null ? null : (Level) LEVEL.get(mc);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }

    /**
     * 1.16's {@code protoChunk.addLight(pos)}: a light source placed during generation, for the light engine to start from. Since 1.20 the engine finds the
     * light sources of a chunk in its blocks itself, so the block placed there is already one; nothing to record.
     */
    public static void addLight(net.minecraft.world.level.chunk.ProtoChunk chunk, net.minecraft.core.BlockPos pos) {
    }
    // ------------------------------------------------------------------ sections and their height (1.16 sections knew their bottom y)

    /** The bottom y of each section a 1.16 mod was handed (1.21.1 sections do not know theirs): weak, by identity. */
    private static volatile boolean unknownSectionNoted;

    private static LevelChunkSection noted(LevelChunkSection section, int bottomY) {
        if (section != null) org.kylebeep.legacyconnector.core.SectionBottoms.set(section, bottomY);
        return section;
    }

    /**
     * 1.16's {@code chunk.getSections()}: sixteen sections, section y 0 to 15 (1.16's world height), each knowing its bottom y; a section y outside
     * the chunk's height is null (1.16's empty section).
     */
    public static LevelChunkSection[] sections(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        LevelChunkSection[] out = new LevelChunkSection[16];
        LevelChunkSection[] all = chunk.getSections();
        for (int sy = 0; sy < 16; sy++) {
            int index = chunk.getSectionIndexFromSectionY(sy);
            if (index >= 0 && index < all.length) out[sy] = noted(all[index], sy << 4);
        }
        return out;
    }

    /** 1.16's {@code protoChunk.getOrCreateSection(sectionY)}: the section at that section y (1.17 took an index from the chunk's bottom instead). */
    public static LevelChunkSection section(net.minecraft.world.level.chunk.ChunkAccess chunk, int sectionY) {
        int index = chunk.getSectionIndexFromSectionY(sectionY);
        LevelChunkSection[] all = chunk.getSections();
        if (index >= 0 && index < all.length) return noted(all[index], sectionY << 4);
        // outside the chunk's height: a detached section (the game discards blocks out of the world too)
        return noted(new LevelChunkSection(biomeRegistry()), sectionY << 4);
    }

    /** 1.16's {@code chunk.getHighestSection()}: the highest section with blocks (null, 1.16's empty section, when there is none). */
    public static LevelChunkSection highestSection(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        LevelChunkSection[] view = sections(chunk);
        for (int sy = view.length - 1; sy >= 0; sy--) {
            if (view[sy] != null && !view[sy].hasOnlyAir()) return view[sy];
        }
        return null;
    }

    /** 1.16's {@code new ChunkSection(yBase)}: an empty section that knows its bottom y. */
    public static LevelChunkSection newSection(int bottomY) {
        return noted(new LevelChunkSection(biomeRegistry()), bottomY);
    }

    /**
     * 1.16's {@code new ChunkSection(bottomY, nonEmptyBlocks, tickingBlocks, tickingFluids)}: the counts follow the section's states in 1.21.1 (each
     * placed block counts, a read section recounts), so a fresh section starts empty, as a 1.16 one did before its states were read.
     */
    public static LevelChunkSection newSection(int bottomY, short nonEmptyBlocks, short tickingBlocks, short tickingFluids) {
        return newSection(bottomY);
    }

    /** The biome registry 1.21.1's section constructor takes, for a 1.16 subclass's {@code super(bottomY)} call. */
    public static net.minecraft.core.Registry<Biome> sectionBiomes() {
        return biomeRegistry();
    }

    /** After a 1.16 subclass's {@code super(bottomY)}: the section knows its bottom y, as a 1.16 section did. */
    public static void noteBottom(Object section, int bottomY) {
        if (section instanceof LevelChunkSection s) noted(s, bottomY);
    }

    /**
     * Legacy {@code section.bottomBlockY()} (1.16 to 1.19): the bottom y its chunk or the legacy constructor gave it; 0 for a section no chunk owns, as a
     * fresh legacy section at y 0.
     */
    public static int bottomBlockY(LevelChunkSection section) {
        int y = org.kylebeep.legacyconnector.core.SectionBottoms.get(section);
        if (y != Integer.MIN_VALUE) return y;
        if (!unknownSectionNoted) {
            unknownSectionNoted = true;
            org.slf4j.LoggerFactory.getLogger(LevelChunks1165.class).warn("A legacy mod asked a chunk section that no chunk owns for its height; it gets 0");
        }
        return 0;
    }

    /** The biomes of the world being played: a player on a dedicated server has no server of their own, the connection's count there. */
    private static net.minecraft.core.Registry<Biome> biomeRegistry() {
        RegistryAccess world = BuiltinRegistries1192.worldAccess();
        if (world != null) return world.registryOrThrow(Registries.BIOME);
        throw new IllegalStateException("A 1.16 chunk section made outside a running world (no biome registry yet)");
    }
}
