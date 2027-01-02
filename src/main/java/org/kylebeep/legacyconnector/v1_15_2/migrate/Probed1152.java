package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.FluidState;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;

/** Single members of Minecraft 1.15 that 1.21.1 has in another shape ({@code forward/1.15.2/mc-calls.tsv}). */
public final class Probed1152 {
    private Probed1152() {}

    /** Forge 31's fluid state took the exploding entity too; 1.21.1 asks without it. */
    public static float explosionResistance(FluidState state, LevelReader level, BlockPos pos, Entity exploder, Explosion explosion) {
        return state.getExplosionResistance(level, pos, explosion);
    }

    /** 1.15's {@code LocationPredicate.Builder.setBiome(Biome)}: today a set of biomes. */
    public static LocationPredicate.Builder setBiome(LocationPredicate.Builder builder, Biome biome) {
        return builder.setBiomes(HolderSet.direct(Biomes1165.holder(biome)));
    }

    /** 1.15's {@code ChunkHolder.getChunkStatusFromLevel}. */
    public static ChunkStatus statusOfLevel(int level) {
        return ChunkLevel.generationStatus(level);
    }

    /** 1.15's {@code AbstractHorseEntity.wearsArmor()}: false but for the vanilla horse. */
    public static boolean wearsArmor(AbstractHorse horse) {
        return horse instanceof Horse;
    }

    /** 1.15's {@code ConfiguredFeature.deserialize}: what a mod's own feature settings hold, read with today's codec. */
    public static ConfiguredFeature<?, ?> configuredFeature(Dynamic<?> dynamic) {
        return parsed(ConfiguredFeature.DIRECT_CODEC, dynamic);
    }

    private static <T, U> T parsed(Codec<T> codec, Dynamic<U> dynamic) {
        return codec.parse(dynamic).getOrThrow();
    }

    /** 1.15's {@code IFeatureConfig.serialize}: today's settings are written by their feature's codec, which a config alone does not know; empty. */
    public static <T> Dynamic<T> serialize(FeatureConfiguration config, DynamicOps<T> ops) {
        return new Dynamic<>(ops, ops.emptyMap());
    }

    /** The dedicated server's player data storage, for a mod's own player list. */
    public static net.minecraft.world.level.storage.PlayerDataStorage playerData(net.minecraft.server.dedicated.DedicatedServer server) {
        return storage(server);
    }

    /** The server's player data storage (the field is protected). */
    static net.minecraft.world.level.storage.PlayerDataStorage storage(net.minecraft.server.MinecraftServer server) {
        try {
            var field = net.minecraft.server.MinecraftServer.class.getDeclaredField("playerDataStorage");
            field.setAccessible(true);
            return (net.minecraft.world.level.storage.PlayerDataStorage) field.get(server);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The server's player data storage cannot be read", e);
        }
    }

    /** 1.15 {@code NetworkPlayerInfo.loadPlayerTextures}: today the first question for the skin starts the load. */
    public static void registerTextures(net.minecraft.client.multiplayer.PlayerInfo info) {
        info.getSkin();
    }

    public static boolean isProbablyModded(net.minecraft.client.Minecraft minecraft) {
        return net.minecraft.client.Minecraft.checkModStatus().shouldReportAsModified();
    }

    /** 1.15 ordered languages by their code, which the entry no longer holds: equal entries are the same language, others by what they show. */
    public static int compareLanguages(net.minecraft.client.resources.language.LanguageInfo one, net.minecraft.client.resources.language.LanguageInfo other) {
        return one.equals(other) ? 0 : (one.name() + one.region()).compareTo(other.name() + other.region());
    }

    /** Whether the selected language reads right to left. */
    public static boolean isBidirectional(net.minecraft.client.resources.language.LanguageManager languages) {
        var selected = languages.getLanguage(languages.getSelected());
        return selected != null && selected.bidirectional();
    }

    /** 1.15 {@code EndPortalTileEntityRenderer.getPasses}: fewer layers the farther the portal is (squared distance). */
    public static int endPortalPasses(net.minecraft.client.renderer.blockentity.TheEndPortalRenderer<?> renderer, double distanceSquared) {
        return passes(distanceSquared);
    }

    static int passes(double distanceSquared) {
        double[] over = {36864, 25600, 16384, 9216, 4096, 1024, 576, 256};
        int[] layers = {1, 3, 5, 7, 9, 11, 13, 14};
        for (int i = 0; i < over.length; i++) if (distanceSquared > over[i]) return layers[i];
        return 15;
    }

    /** 1.14 and 1.15 {@code IResourceManager.addResourcePack}: a manager that can be reloaded takes the pack; any other holds what it was made with. */
    public static void addPack(net.minecraft.server.packs.resources.ResourceManager manager, net.minecraft.server.packs.PackResources pack) {
        if (manager instanceof net.minecraft.server.packs.resources.ReloadableResourceManager reloadable) {
            org.kylebeep.legacyconnector.v1_16_5.migrate.Resources1165.add(reloadable, pack);
        }
    }

    /** 1.15's {@code ThrowableEntity.ignoreEntity}: kept for the mod that reads it back (the game leaves a projectile's owner out itself). */
    public static net.minecraft.world.entity.Entity entityToIgnore(net.minecraft.world.entity.projectile.ThrowableProjectile projectile) {
        return IGNORED.get(projectile);
    }

    public static void entityToIgnore(net.minecraft.world.entity.projectile.ThrowableProjectile projectile, net.minecraft.world.entity.Entity ignored) {
        IGNORED.put(projectile, ignored);
    }

    private static final java.util.Map<net.minecraft.world.entity.Entity, net.minecraft.world.entity.Entity> IGNORED =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** 1.15's {@code AbstractArrow.ticksInAir}: the arrow's age. */
    public static int flightTime(net.minecraft.world.entity.projectile.AbstractArrow arrow) {
        return arrow.tickCount;
    }

    public static void flightTime(net.minecraft.world.entity.projectile.AbstractArrow arrow, int ticks) {}

    /** 1.15's {@code Feature.NOISE_AFFECTING_FEATURES}: the structures the terrain bends to; 1.21.1 names them per structure. */
    public static java.util.List<Object> noiseAffectingFeatures() {
        return new java.util.ArrayList<>();
    }
}
