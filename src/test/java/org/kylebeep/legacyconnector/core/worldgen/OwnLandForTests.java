package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressStructure;
import net.minecraft.world.level.levelgen.structure.structures.NetherFossilStructure;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;

/** The mark of a mod's land, which only a running game registers, and a level to ask for spawns in. */
public final class OwnLandForTests {
    private OwnLandForTests() {}

    public static synchronized void register() {
        if (OwnLand.type != null) return;
        ((MappedRegistry<?>) NeoForgeRegistries.ATTACHMENT_TYPES).unfreeze();
        AttachmentType<Boolean> type = Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES, ResourceLocation.fromNamespaceAndPath("legacyconnector", "own_land"), OwnLand.newType());
        OwnLand.type = () -> type;
        AttachmentType<NetherAdditions.Waiting> waiting = Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES,
                ResourceLocation.fromNamespaceAndPath("legacyconnector", "nether_additions"), NetherAdditions.newType());
        NetherAdditions.type = () -> waiting;
    }

    /** What a chunk made without its constructor lacks to be marked and to be asked for its structures. */
    public static <C extends ChunkAccess> C ready(C chunk) throws ReflectiveOperationException {
        Allocated.set(chunk, ChunkAccess.class, "attachmentHolder", new net.neoforged.neoforge.attachment.AttachmentHolder.AsField(chunk));
        Allocated.set(chunk, ChunkAccess.class, "structuresRefences", new java.util.HashMap<>());
        return chunk;
    }

    public static Structure fortress(Holder<net.minecraft.world.level.biome.Biome> biome) {
        return new NetherFortressStructure(new Structure.StructureSettings(HolderSet.direct(java.util.List.of(biome)), java.util.Map.of(),
                GenerationStep.Decoration.UNDERGROUND_DECORATION, TerrainAdjustment.NONE));
    }

    /** A structure that is no fortress. */
    public static Structure fossil(Holder<net.minecraft.world.level.biome.Biome> biome, java.util.Map<MobCategory, StructureSpawnOverride> mobs) {
        return new NetherFossilStructure(new Structure.StructureSettings(HolderSet.direct(java.util.List.of(biome)), mobs, GenerationStep.Decoration.UNDERGROUND_DECORATION,
                TerrainAdjustment.NONE), ConstantHeight.of(VerticalAnchor.absolute(40)));
    }

    /** The game's Nether biome with the mobs 1.21.1 gives it, and one that a modifier added to it. */
    public static Holder<net.minecraft.world.level.biome.Biome> netherMobs(SpawnerData added) throws ReflectiveOperationException {
        var made = new net.minecraft.world.level.biome.MobSpawnSettings.Builder[] {new net.minecraft.world.level.biome.MobSpawnSettings.Builder(), new net.minecraft.world.level.biome.MobSpawnSettings.Builder()};
        for (var b : made) {
            b.addSpawn(MobCategory.MONSTER, new SpawnerData(EntityType.GHAST, 50, 4, 4)).addSpawn(MobCategory.MONSTER, new SpawnerData(EntityType.ZOMBIFIED_PIGLIN, 100, 4, 4))
                    .addSpawn(MobCategory.MONSTER, new SpawnerData(EntityType.MAGMA_CUBE, 2, 4, 4)).addSpawn(MobCategory.MONSTER, new SpawnerData(EntityType.ENDERMAN, 1, 4, 4))
                    .addSpawn(MobCategory.MONSTER, new SpawnerData(EntityType.PIGLIN, 15, 4, 4)).addSpawn(MobCategory.CREATURE, new SpawnerData(EntityType.STRIDER, 60, 1, 2));
        }
        made[1].addSpawn(MobCategory.MONSTER, added);
        var info = new net.neoforged.neoforge.common.world.ModifiableBiomeInfo(new net.neoforged.neoforge.common.world.ModifiableBiomeInfo.BiomeInfo(null, null, null, made[0].build()));
        Allocated.set(info, net.neoforged.neoforge.common.world.ModifiableBiomeInfo.class, "modifiedBiomeInfo",
                new net.neoforged.neoforge.common.world.ModifiableBiomeInfo.BiomeInfo(null, null, null, made[1].build()));
        var biome = Allocated.of(net.minecraft.world.level.biome.Biome.class);
        Allocated.set(biome, net.minecraft.world.level.biome.Biome.class, "modifiableBiomeInfo", info);
        return Holder.direct(biome);
    }

    public static NetherAdditions additions(Holder<net.minecraft.world.level.biome.Biome> biome) {
        return new NetherAdditions(biome, false);
    }

    /** Gives the level the game's three plain biomes, whose last step lists the generators as the layer's pack does; the first of them twice. */
    public static void listing(BlocksLevel level, java.util.Map<String, Object> generators, java.util.function.Consumer<String> runs) throws ReflectiveOperationException {
        var made = new java.util.LinkedHashMap<String, LegacyGenerators.Generator>();
        generators.forEach((name, generator) -> made.put(name, new LegacyGenerators.Generator(generator, "listed", (region, x, z) -> runs.accept(name + " " + x + "," + z))));
        listing(level, made);
    }

    /** The same for generators that run as they do in the game. */
    public static void listing(BlocksLevel level, java.util.Map<String, LegacyGenerators.Generator> generators) throws ReflectiveOperationException {
        var byId = LegacyGenerators.class.getDeclaredField("BY_ID");
        byId.setAccessible(true);
        @SuppressWarnings("unchecked")
        var known = (java.util.Map<ResourceLocation, LegacyGenerators.Generator>) byId.get(null);
        var last = GenerationStep.Decoration.TOP_LAYER_MODIFICATION;
        var settings = new net.minecraft.world.level.biome.BiomeGenerationSettings.PlainBuilder();
        for (int pass = 0; pass < 2; pass++) {
            for (var e : generators.entrySet()) {
                var id = ResourceLocation.fromNamespaceAndPath("listed", "legacy_worldgen/" + e.getKey());
                known.put(id, e.getValue());
                settings.addFeature(last, Holder.direct(new net.minecraft.world.level.levelgen.placement.PlacedFeature(Holder.direct(
                        new net.minecraft.world.level.levelgen.feature.ConfiguredFeature<>(new LegacyGeneratorFeature(), new LegacyGeneratorFeature.Config(id))), List.of())));
                if (pass == 1) break;
            }
        }
        var registry = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        for (var key : List.of(net.minecraft.world.level.biome.Biomes.PLAINS, net.minecraft.world.level.biome.Biomes.NETHER_WASTES, net.minecraft.world.level.biome.Biomes.THE_END)) {
            var biome = Allocated.of(net.minecraft.world.level.biome.Biome.class);
            Allocated.set(biome, net.minecraft.world.level.biome.Biome.class, "generationSettings", settings.build());
            Allocated.set(biome, net.minecraft.world.level.biome.Biome.class, "modifiableBiomeInfo", new net.neoforged.neoforge.common.world.ModifiableBiomeInfo(
                    new net.neoforged.neoforge.common.world.ModifiableBiomeInfo.BiomeInfo(null, null, settings.build(), null)));
            registry.register(key, biome, net.minecraft.core.RegistrationInfo.BUILT_IN);
        }
        Allocated.set(level, BlocksLevel.class, "registries", new net.minecraft.core.RegistryAccess.ImmutableRegistryAccess(List.of(registry)).freeze());
    }

    /** Lets a structure that names blazes as its mobs reach over the level's one chunk. */
    public static void insideAStructure(BlocksLevel level) throws ReflectiveOperationException {
        var structure = fossil(biome(), java.util.Map.of(MobCategory.MONSTER, new StructureSpawnOverride(StructureSpawnOverride.BoundingBoxType.PIECE,
                WeightedRandomList.create(List.of(new SpawnerData(EntityType.BLAZE, 10, 2, 3))))));
        level.getChunkSource().getChunkNow(0, 0).addReferenceForStructure(structure, 0L);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "structureManager", new StructureManager(level, null, null) {
            @Override
            public void fillStartsForStructure(Structure asked, it.unimi.dsi.fastutil.longs.LongSet at, java.util.function.Consumer<StructureStart> out) {
                if (asked == structure) out.accept(StructureStart.INVALID_START);
            }

            @Override
            public boolean structureHasPieceAt(BlockPos pos, StructureStart start) {
                return pos.getY() < 100;
            }
        });
    }

    public static boolean marked(ChunkAccess chunk) {
        return chunk.hasData(OwnLand.type);
    }

    /** Some biome that says nothing. */
    public static Holder<net.minecraft.world.level.biome.Biome> biome() throws ReflectiveOperationException {
        return Holder.direct(Allocated.of(net.minecraft.world.level.biome.Biome.class));
    }

    /** A Nether of {@code generator}; its one chunk is the game's until {@link OwnLand#made} is told of it. */
    public static BlocksLevel nether(ChunkGenerator generator) throws ReflectiveOperationException {
        register();
        var level = BlocksLevel.of(java.util.Map.of()).withServer();
        Allocated.set(level, Level.class, "dimension", Level.NETHER);
        var biome = biome();
        Allocated.set(level, Level.class, "biomeManager", new BiomeManager((x, y, z) -> biome, 0));
        level.generator = generator;
        ready(level.getChunkSource().getChunkNow(0, 0));
        return level;
    }

    /** The spawner's question for monsters, answered by the game with blazes. */
    public static LevelEvent.PotentialSpawns blazes(BlocksLevel level) {
        return new LevelEvent.PotentialSpawns(level, MobCategory.MONSTER, new BlockPos(3, 60, 3),
                WeightedRandomList.create(List.of(new SpawnerData(EntityType.BLAZE, 10, 2, 3))));
    }
}
