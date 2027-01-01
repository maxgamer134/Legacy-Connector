package org.kylebeep.legacyconnector;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

/** A server level that has all the game's own {@code ChunkSerializer} asks for: the plains, one structure, a server. */
public final class SavedLand {
    private SavedLand() {}

    public static BlocksLevel level() throws ReflectiveOperationException {
        var level = BlocksLevel.of(java.util.Map.of()).withServer().withWorldData();
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        Registry.register(biomes, Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(true).temperature(.8F).downfall(.4F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build());
        var structures = new MappedRegistry<Structure>(Registries.STRUCTURE, Lifecycle.stable());
        Registry.register(structures, ResourceKey.create(Registries.STRUCTURE, ResourceLocation.withDefaultNamespace("ruin")), Allocated.of(JigsawStructure.class));
        List<Registry<?>> all = new ArrayList<>(List.of(biomes.freeze(), structures.freeze()));
        level.registryAccess().registries().forEach(entry -> all.add(entry.value()));
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(all));
        var server = level.getServer();
        Allocated.set(server, MinecraftServer.class, "running", true);
        Allocated.set(server, MinecraftServer.class, "registries", new LayeredRegistryAccess<>(List.of("data"))
                .replaceFrom("data", new RegistryAccess.ImmutableRegistryAccess(List.of(biomes, structures)).freeze()));
        Allocated.set(server, MinecraftServer.class, "resources", Allocated.of(Class.forName("net.minecraft.server.MinecraftServer$ReloadableResources")));
        level.places = Allocated.of(NoPlaces.class);
        return level;
    }

    /** The one structure. */
    public static Structure structure(BlocksLevel level) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE).iterator().next();
    }

    private static final class NoPlaces extends PoiManager {
        private NoPlaces() {
            super(null, null, null, false, null, null, null);
        }

        @Override
        public void checkConsistencyWithBlocks(SectionPos pos, LevelChunkSection section) {}
    }
}
