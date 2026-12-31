package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.io.File;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.Proxy;
import java.net.URL;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.SharedConstants;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ParticleArgument;
import net.minecraft.core.Registry;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.tags.TagKey;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.kylebeep.legacyconnector.v1_16_5.migrate.HttpUtil1165;

/**
 * 1.19.2 members the offline probe of the top Forge 1.19.2 mods found missing on 1.21.1 that no other stage answers (stage C rows,
 * {@code forward/1.19.2/mc-calls.tsv}). Client-only members are in {@link ProbeClientGaps1192}.
 */
public final class ProbeGaps1192 {
    private ProbeGaps1192() {
    }

    /**
     * {@code PackCompatibility.forMetadata(metadata, type)}: 1.20.2 made it {@code forVersion(range, current)}; the range is the pack's supported formats,
     * else its one format.
     */
    public static PackCompatibility packCompatibility(PackMetadataSection metadata, PackType type) {
        InclusiveRange<Integer> range = metadata.supportedFormats().orElseGet(() -> new InclusiveRange<>(metadata.packFormat()));
        return PackCompatibility.forVersion(range, SharedConstants.getCurrentVersion().getPackVersion(type));
    }

    /**
     * {@code ClientboundRespawnPacket.shouldKeepAllPlayerData()}: 1.19.4 split the flag into what to keep; the server sets the attribute flag where it
     * used to set this one (a respawn that keeps everything).
     */
    public static boolean keepAllPlayerData(ClientboundRespawnPacket packet) {
        return packet.shouldKeep(ClientboundRespawnPacket.KEEP_ATTRIBUTE_MODIFIERS);
    }

    /**
     * The public no-argument {@code getConnection()} of a listener class (both 1.21.1 base classes declare one), else its field of that type: the
     * handshake, login and status listeners keep theirs private. Null without either.
     */
    private static final ClassValue<MethodHandle> CONNECTION = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(Class<?> type) {
            try {
                return MethodHandles.publicLookup().findVirtual(type, "getConnection", MethodType.methodType(Connection.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                // a listener class that is not public: its own method, opened
                org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.Own own =
                        org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type, c -> true, "getConnection", Connection.class);
                return own != null ? own.handle() : field(type);
            }
        }

        private static MethodHandle field(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (f.getType() != Connection.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    try {
                        f.setAccessible(true);
                        return MethodHandles.lookup().unreflectGetter(f);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return null;
                    }
                }
            }
            return null;
        }
    };

    /**
     * {@code PacketListener.getConnection()}: 1.20.2 moved it from the interface to the client and server base classes; the other listeners' own
     * connection is read (a hook on every received packet asks the handshake's too, and null would end the connection).
     */
    @Nullable
    public static Connection connection(PacketListener listener) {
        MethodHandle getter = listener == null ? null : CONNECTION.get(listener.getClass());
        if (getter == null) return null;
        try {
            return (Connection) getter.invoke(listener);
        } catch (Throwable e) {
            return null;
        }
    }

    /** {@code Registry.isKnownTagName(tag)}: whether the registry holds that tag. */
    public static <T> boolean isKnownTagName(Registry<T> registry, TagKey<T> tag) {
        return registry.getTag(tag).isPresent();
    }

    /** 1.18.2's {@code getRingPositionsFor(placement)}. */
    @Nullable
    public static List<ChunkPos> ringPositions(ChunkGenerator generator, ConcentricRingsStructurePlacement placement) {
        return ringPositions(generator, placement, null);
    }

    /**
     * {@code ChunkGenerator.getRingPositionsFor(placement, randomState)}: 1.19.3 moved the ring positions to the level's structure state; this asks the
     * state of the running server's level that uses this generator (null without one, as 1.19.2 answered for a placement it did not know).
     */
    @Nullable
    public static List<ChunkPos> ringPositions(ChunkGenerator generator, ConcentricRingsStructurePlacement placement, RandomState randomState) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || placement == null) return null;
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getChunkSource().getGenerator() == generator) return level.getChunkSource().getGeneratorState().getRingPositionsFor(placement);
        }
        return null;
    }

    /** {@code HttpUtil.downloadTo(file, url, ...)} with a URL (1.19's form; 1.16's took the address as text). */
    public static CompletableFuture<?> downloadTo(File file, URL url, Map<String, String> headers, int maxSize, ProgressListener progress, Proxy proxy) {
        return HttpUtil1165.downloadTo(file, url.toString(), headers, maxSize, progress, proxy);
    }

    private static volatile ParticleArgument particleArgument;

    /**
     * {@code ParticleArgument.particle()}: 1.19.3 made the argument take the registries; this one reads the built-in ones (particle types are a static
     * registry, so every pack has the same).
     */
    public static ParticleArgument particle() {
        ParticleArgument argument = particleArgument;
        if (argument == null) {
            argument = ParticleArgument.particle(Commands.createValidationContext(VanillaRegistries.createLookup()));
            particleArgument = argument;
        }
        return argument;
    }

    /** {@code LevelChunk.isClientLightReady()}: 1.20 lights a chunk before it is shown, so a chunk the client has is lit. */
    public static boolean clientLightReady(LevelChunk chunk) {
        return true;
    }

    private static volatile java.lang.reflect.Field tagsProviderKey;

    /**
     * {@code TagsProvider.registry} (1.19.2 held the registry; 1.19.3 keeps its key and a lookup future): the built-in registry of that key, or null for a
     * data-driven registry, which has no built-in instance.
     */
    @Nullable
    public static Registry<?> tagsProviderRegistry(net.minecraft.data.tags.TagsProvider<?> provider) {
        try {
            java.lang.reflect.Field f = tagsProviderKey;
            if (f == null) {
                f = net.minecraft.data.tags.TagsProvider.class.getDeclaredField("registryKey");
                f.setAccessible(true);
                tagsProviderKey = f;
            }
            net.minecraft.resources.ResourceKey<?> key = (net.minecraft.resources.ResourceKey<?>) f.get(provider);
            return key == null ? null : net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static volatile com.google.common.collect.ImmutableList<net.minecraft.sounds.SoundEvent> goatHornSounds;

    /** {@code SoundEvents.GOAT_HORN_SOUND_VARIANTS} as 1.19.2 had it: the sound events of the goat horn variants (1.21.1 keeps holders of them). */
    public static com.google.common.collect.ImmutableList<net.minecraft.sounds.SoundEvent> goatHornSounds() {
        com.google.common.collect.ImmutableList<net.minecraft.sounds.SoundEvent> out = goatHornSounds;
        if (out == null) {
            com.google.common.collect.ImmutableList.Builder<net.minecraft.sounds.SoundEvent> b = com.google.common.collect.ImmutableList.builder();
            for (net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> h : net.minecraft.sounds.SoundEvents.GOAT_HORN_SOUND_VARIANTS) b.add(h.value());
            goatHornSounds = out = b.build();
        }
        return out;
    }

    /** {@code TreeFeature.isBlockWater(level, pos)} (to 1.19.2; private in the game, opened by mods' own trees). */
    public static boolean isBlockWater(net.minecraft.world.level.LevelSimulatedReader level, net.minecraft.core.BlockPos pos) {
        return level.isStateAtPosition(pos, state -> state.is(net.minecraft.world.level.block.Blocks.WATER));
    }

    /** {@code LivingEntity.getJumpBoostPower()}: a double up to 1.19.2. */
    public static double jumpBoostPower(net.minecraft.world.entity.LivingEntity entity) {
        return entity.getJumpBoostPower();
    }

    /** {@code HugeFungusFeature.placeStem}/{@code placeHat} (opened by a mod's access transformer): 1.20 narrowed the level's type. */
    public static void fungusPlaceStem(net.minecraft.world.level.levelgen.feature.HugeFungusFeature feature, net.minecraft.world.level.LevelAccessor level,
            net.minecraft.util.RandomSource random, net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration config, net.minecraft.core.BlockPos pos, int height,
            boolean planted) {
        feature.placeStem((net.minecraft.world.level.WorldGenLevel) level, random, config, pos, height, planted);
    }

    public static void fungusPlaceHat(net.minecraft.world.level.levelgen.feature.HugeFungusFeature feature, net.minecraft.world.level.LevelAccessor level,
            net.minecraft.util.RandomSource random, net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration config, net.minecraft.core.BlockPos pos, int height,
            boolean planted) {
        feature.placeHat((net.minecraft.world.level.WorldGenLevel) level, random, config, pos, height, planted);
    }

    /** Forge 43's {@code FMLConfig.runVersionCheck()}. */
    public static boolean runVersionCheck() {
        return net.neoforged.fml.loading.FMLConfig.getBoolConfigValue(net.neoforged.fml.loading.FMLConfig.ConfigValue.VERSION_CHECK);
    }

    /** Forge 41 to 43 {@code pack.init(type)}: the pack listed its namespaces ahead of time; 1.21.1's packs do so themselves. */
    public static void initPack(net.minecraft.server.packs.PackResources pack, net.minecraft.server.packs.PackType type) {
    }

    public static void initPackNamespace(net.minecraft.server.packs.PackResources pack, String namespace) {
    }

    /** Forge 41 to 43 {@code IGlobalLootModifier.getJson(dynamic)}: the value as JSON, whatever form it is read from. */
    public static com.google.gson.JsonElement dynamicJson(com.mojang.serialization.Dynamic<?> input) {
        return input.convert(com.mojang.serialization.JsonOps.INSTANCE).getValue();
    }
}
