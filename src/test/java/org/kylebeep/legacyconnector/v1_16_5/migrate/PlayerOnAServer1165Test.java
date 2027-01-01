package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import java.util.List;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Chunks1165;
import org.kylebeep.legacyconnector.v1_17_1.world.RegistryLookupCodec1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182;

/** A player on a dedicated server has no server of its own: what an old mod asks of the world's registries comes from those the server sent. */
class PlayerOnAServer1165Test {
    private static final ResourceLocation FIRST = ResourceLocation.parse("playerserver:aaa"), LAST = ResourceLocation.parse("playerserver:zzz");

    private RunningGame game;
    private Registry<Biome> biomes;
    private MappedRegistry<BannerPattern> patterns;
    private Biome first;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Connection extends ClientPacketListener {
        RegistryAccess.Frozen sent;

        private Connection() {
            super(null, null, null);
        }

        @Override
        public RegistryAccess.Frozen registryAccess() {
            return sent;
        }
    }

    private static Biome biome() {
        return new Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.4F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build();
    }

    @BeforeEach
    void join() throws ReflectiveOperationException {
        var own = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        first = biome();
        Registry.register(own, LAST, biome());
        Registry.register(own, FIRST, first);
        biomes = own.freeze();
        patterns = new MappedRegistry<>(Registries.BANNER_PATTERN, Lifecycle.stable());
        VanillaRegistries.createLookup().lookupOrThrow(Registries.BANNER_PATTERN).listElements().forEach(p -> Registry.register(patterns, p.key(), p.value()));
        patterns.freeze();
        var connection = Allocated.of(Connection.class);
        connection.sent = new RegistryAccess.ImmutableRegistryAccess(List.of(biomes, patterns)).freeze();
        game = new RunningGame();
        var player = Allocated.of(LocalPlayer.class);
        Allocated.set(player, LocalPlayer.class, "connection", connection);
        game.minecraft.player = player;
    }

    @AfterEach
    void leave() throws ReflectiveOperationException {
        LegacyBiomeIds1165.loading(null);
        game.close();
    }

    @Test
    void aNewChunkHasTheServersBiomes() {
        assertSame(biomes, Chunks1165.protoBiomes());
    }

    @Test
    void aMapIsReadWithTheServersRegistries() {
        assertSame(biomes, ((RegistryAccess) MapData1165.registries()).registryOrThrow(Registries.BIOME));
    }

    @Test
    void theRaidersBannerHasTheServersPatterns() {
        var layers = LinkGaps1165.leaderBanner().get(DataComponents.BANNER_PATTERNS).layers();
        assertEquals(8, layers.size());
        for (var layer : layers) assertTrue(layer.pattern().canSerializeIn(patterns.holderOwner()), layer.toString());
    }

    /** As on the server: by name, whichever a mod asks for first. */
    @Test
    void biomesHaveTheServersNumbers() throws ReflectiveOperationException {
        var seeded = LegacyBiomeIds1165.class.getDeclaredField("seeded");
        seeded.setAccessible(true);
        boolean before = seeded.getBoolean(null);
        seeded.setBoolean(null, false);
        try {
            int last = LegacyBiomeIds1165.id(LAST);
            assertEquals(last - 1, LegacyBiomeIds1165.id(FIRST));
            assertEquals(ResourceKey.create(Registries.BIOME, FIRST), LegacyBiomeIds1165.key(last - 1));
        } finally {
            seeded.setBoolean(null, before);
        }
    }

    @Test
    void aBiomeOfTheServerKnowsItsName() {
        assertEquals(FIRST, RegistryNames1182.getRegistryName(first));
    }

    @Test
    void theCodecReadsTheServersRegistry() {
        var read = RegistryLookupCodec1171.create(Registries.BIOME).decode(JsonOps.INSTANCE, JsonOps.INSTANCE.getMap(new JsonObject()).getOrThrow());
        assertSame(biomes, read.getOrThrow());
    }
}
