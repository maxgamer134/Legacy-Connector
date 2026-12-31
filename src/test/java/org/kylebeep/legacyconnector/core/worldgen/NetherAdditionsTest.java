package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.NoOpFeature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** What the land of a mod that replaced the Nether gets of the modern game, and that the mod's own part never meets it. */
class NetherAdditionsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        OwnLandForTests.register();
    }

    private static PlacedFeature feature(Feature<NoneFeatureConfiguration> kind) {
        return new PlacedFeature(Holder.direct(new ConfiguredFeature<>(kind, NoneFeatureConfiguration.INSTANCE)), List.of());
    }

    /** The old Nether's own things stay the mod's; what its version did not have comes, from the game and from modern mods, and no old mod's generator runs twice. */
    @Test
    void onlyWhatTheOldGameDidNotHaveIsAdded() {
        ((MappedRegistry<?>) BuiltInRegistries.FEATURE).unfreeze();
        var layers = Registry.register(BuiltInRegistries.FEATURE, ResourceLocation.fromNamespaceAndPath("legacyconnector", "test_generator"), new NoOpFeature(NoneFeatureConfiguration.CODEC));
        var registry = new MappedRegistry<PlacedFeature>(Registries.PLACED_FEATURE, Lifecycle.stable());
        List<Holder<PlacedFeature>> all = new ArrayList<>();
        for (String id : new String[] {"minecraft:spring_open", "minecraft:patch_fire", "minecraft:glowstone", "minecraft:ore_quartz_nether", "minecraft:ore_magma",
                "minecraft:ore_ancient_debris_large", "minecraft:ore_debris_small", "amodernmod:ore_quartz_nether"}) {
            all.add(registry.register(ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.parse(id)), feature(Feature.NO_OP), RegistrationInfo.BUILT_IN));
        }
        all.add(Holder.direct(feature(Feature.NO_OP)));
        all.add(Holder.direct(feature(layers)));
        List<HolderSet<PlacedFeature>> steps = List.of(HolderSet.direct(List.of()), HolderSet.direct(all));
        assertEquals(List.of(List.of(), List.of(4, 5, 6, 7, 8)), numbers(NetherAdditions.select(steps, false)), "1.7.10");
        assertEquals(List.of(List.of(), List.of(5, 6, 7, 8)), numbers(NetherAdditions.select(steps, true)), "1.12.2 makes the magma itself");
    }

    /** The mobs of the old game's own Nether are the mod's to decide; those that came later walk in its land with the weights they have in the game. */
    @Test
    void theMobsTheOldNetherDidNotHaveCome() throws Exception {
        var biome = OwnLandForTests.netherMobs(new SpawnerData(EntityType.HOGLIN, 7, 1, 1));
        var monsters = net.minecraft.world.entity.MobCategory.MONSTER;
        assertEquals(List.of("enderman 1 4-4", "piglin 15 4-4"), said(new NetherAdditions(biome, false).mobs(monsters)), "1.7.10");
        assertEquals(List.of("piglin 15 4-4"), said(new NetherAdditions(biome, true).mobs(monsters)), "1.12.2");
        for (boolean magma : new boolean[] {false, true}) {
            assertEquals(List.of("strider 60 1-2"), said(new NetherAdditions(biome, magma).mobs(net.minecraft.world.entity.MobCategory.CREATURE)));
        }
        // the spawner looks the chosen entry up again, by identity
        assertSame(new NetherAdditions(biome, true).mobs(monsters).get(0), new NetherAdditions(biome, true).mobs(monsters).get(0));
    }

    private static List<String> said(List<SpawnerData> mobs) {
        return mobs.stream().map(d -> EntityType.getKey(d.type).getPath() + " " + d.getWeight().asInt() + " " + d.minCount + "-" + d.maxCount).toList();
    }

    /** Both versions' generators take what they add from here; without the line in the file it is what the file says by itself. */
    @Test
    void theSettingDecidesWhetherAnythingIsAdded() throws Exception {
        var biomes = new MappedRegistry<Biome>(Registries.BIOME, Lifecycle.stable());
        biomes.register(net.minecraft.world.level.biome.Biomes.NETHER_WASTES, OwnLandForTests.biome().value(), RegistrationInfo.BUILT_IN);
        var values = org.kylebeep.legacyconnector.core.LegacyConfig.class.getDeclaredField("values");
        values.setAccessible(true);
        Object before = values.get(null);
        try {
            for (boolean magma : new boolean[] {false, true}) {
                var file = new java.util.Properties();
                values.set(null, file);
                String written = org.kylebeep.legacyconnector.core.LegacyConfig.entries().stream().filter(e -> e.key().equals("dimensions.replacedNetherAdditions"))
                        .findFirst().orElseThrow().defaultValue();
                assertEquals(Boolean.parseBoolean(written), NetherAdditions.of(biomes, magma) != null, "no line, magma " + magma);
                file.setProperty("dimensions.replacedNetherAdditions", "false");
                org.junit.jupiter.api.Assertions.assertNull(NetherAdditions.of(biomes, magma), "off, magma " + magma);
                file.setProperty("dimensions.replacedNetherAdditions", "true");
                assertSame(biomes.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.NETHER_WASTES), NetherAdditions.of(biomes, magma).biome());
            }
        } finally {
            values.set(null, before);
        }
    }

    /** Two modifiers may add one feature to the biome. Another of the same kind is a feature of its own. */
    @Test
    void aFeatureThatIsListedTwiceComesOnce() {
        var twice = Holder.direct(feature(Feature.NO_OP));
        List<HolderSet<PlacedFeature>> steps = List.of(HolderSet.direct(List.of(twice, Holder.direct(feature(Feature.NO_OP)), twice)), HolderSet.direct(List.of(twice)));
        assertEquals(List.of(List.of(0, 1), List.of(0)), numbers(NetherAdditions.select(steps, false)));
    }

    /** The mixin that lets structures stand on the mod's biomes names a private method of the game. */
    @Test
    void theGameAsksForTheBiomeWhereTheMixinAnswers() throws Exception {
        var asked = Structure.class.getDeclaredMethod("isValidBiome", Structure.GenerationStub.class, Structure.GenerationContext.class);
        assertTrue(java.lang.reflect.Modifier.isStatic(asked.getModifiers()));
        assertSame(boolean.class, asked.getReturnType());
    }

    private static List<List<Integer>> numbers(List<List<NetherAdditions.Numbered>> steps) {
        return steps.stream().map(s -> s.stream().map(NetherAdditions.Numbered::index).toList()).toList();
    }

    /** A population builds in its own chunk and those in +x, +z and both. A chunk gets its additions after all four, once, whichever comes last. */
    @Test
    void aChunkWaitsForTheFourPopulationsThatBuildInIt() throws Exception {
        List<ChunkPos> four = List.of(new ChunkPos(0, 0), new ChunkPos(-1, 0), new ChunkPos(0, -1), new ChunkPos(-1, -1));
        for (List<ChunkPos> order : permutations(four)) {
            var region = GenRegionForTests.empty();
            Set<ChunkAccess> populated = new HashSet<>();
            List<String> placed = new ArrayList<>();
            for (ChunkPos at : order) {
                ChunkAccess own = region.getChunk(at.x, at.z);
                populated.add(own);
                NetherAdditions.step(region, own, List.of(at), populated::contains, List::of,
                        (chunk, starts) -> placed.add(chunk.getPos() + " after " + populated.size()));
            }
            assertEquals(List.of("[0, 0] after 4"), placed, "order " + order);
            NetherAdditions.step(region, region.getChunk(-1, 0), List.of(), populated::contains, List::of, (chunk, starts) -> placed.add("again " + chunk.getPos()));
            assertEquals(1, placed.size(), "only once: " + placed);
        }
    }

    /** One that a neighbour's step populated ahead has its terrain, but what lies around it may not stand yet: its own step comes first. */
    @Test
    void aChunkPopulatedAheadWaitsForItsOwnStep() throws Exception {
        var region = GenRegionForTests.empty();
        List<ChunkPos> placed = new ArrayList<>();
        ChunkAccess other = region.getChunk(-1, -1), own = region.getChunk(0, 0);
        List<ChunkPos> all = List.of(new ChunkPos(-1, 0), new ChunkPos(0, -1), new ChunkPos(0, 0), new ChunkPos(-1, -1));
        NetherAdditions.step(region, other, all, c -> c != null, List::of, (chunk, starts) -> placed.add(chunk.getPos()));
        assertFalse(placed.contains(new ChunkPos(0, 0)), "its own step is still to come: " + placed);
        NetherAdditions.step(region, own, List.of(), c -> c != null, List::of, (chunk, starts) -> placed.add(chunk.getPos()));
        assertTrue(placed.contains(new ChunkPos(0, 0)));
    }

    private static List<List<ChunkPos>> permutations(List<ChunkPos> of) {
        if (of.isEmpty()) return List.of(List.of());
        List<List<ChunkPos>> out = new ArrayList<>();
        for (int i = 0; i < of.size(); i++) {
            List<ChunkPos> rest = new ArrayList<>(of);
            ChunkPos first = rest.remove(i);
            for (List<ChunkPos> tail : permutations(rest)) {
                List<ChunkPos> one = new ArrayList<>(List.of(first));
                one.addAll(tail);
                out.add(one);
            }
        }
        return out;
    }

    /** What an addition sets beside its chunk is there for itself alone: the chunk beside it may still be populated, or be finished. */
    @Test
    void anAdditionWritesIntoItsOwnChunkOnly() throws Exception {
        var held = GenRegionForTests.empty();
        var region = Allocated.of(AdditionRegion.class);
        Allocated.set(region, AdditionRegion.class, "beside", new HashMap<>());
        Allocated.set(region, WorldGenRegion.class, "cache", held.cache);
        Allocated.set(region, WorldGenRegion.class, "generatingStep", held.generatingStep);
        Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(0, 0));
        Allocated.set(region, WorldGenRegion.class, "level", held.getLevel());
        BlockPos beside = new BlockPos(-1, 40, 5), far = new BlockPos(-17, 40, 5);
        assertFalse(region.ensureCanWrite(beside), "an ore vein asks this and writes into the chunk itself");
        assertTrue(region.setBlock(beside, Blocks.BLACKSTONE.defaultBlockState(), 2, 512));
        assertFalse(region.setBlock(far, Blocks.BLACKSTONE.defaultBlockState(), 2, 512));
        assertSame(Blocks.BLACKSTONE, region.getBlockState(beside).getBlock(), "the feature finds what it built");
        assertTrue(held.getChunk(-1, 0).getBlockState(beside).isAir(), "the chunk itself");
        region.next(null);
        assertTrue(region.getBlockState(beside).isAir(), "the next feature starts from the land");
    }

    /** The mod builds the fortresses. The game still chooses between a fortress and a bastion, so the bastions keep their distance. */
    @Test
    void theFortressIsTheModsTheOthersAreTheGames() throws Exception {
        Holder<Biome> nether = OwnLandForTests.biome();
        Structure fortress = OwnLandForTests.fortress(nether), other = OwnLandForTests.fossil(nether, Map.of());
        var sets = new MappedRegistry<StructureSet>(Registries.STRUCTURE_SET, Lifecycle.stable());
        var spread = new RandomSpreadStructurePlacement(27, 4, RandomSpreadType.LINEAR, 1);
        Map<String, StructureSet> named = Map.of("alone", new StructureSet(Holder.direct(fortress), spread), "elsewhere",
                new StructureSet(Holder.direct(OwnLandForTests.fossil(OwnLandForTests.biome(), Map.of())), spread), "shared",
                new StructureSet(List.of(StructureSet.entry(Holder.direct(fortress), 2), StructureSet.entry(Holder.direct(other), 3)), spread));
        named.forEach((id, set) -> sets.register(ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.withDefaultNamespace(id)), set, RegistrationInfo.BUILT_IN));
        var state = new NetherAdditions(nether, false).structures(sets.asLookup(), null, 1L);
        assertEquals(List.of(named.get("shared")), state.possibleStructureSets().stream().map(Holder::value).toList());

        ChunkAccess chunk = GenRegionForTests.empty().getChunk(0, 0);
        for (Structure s : new Structure[] {fortress, other}) chunk.setStartForStructure(s, new StructureStart(s, new ChunkPos(0, 0), 0, new PiecesContainer(List.of())));
        NetherAdditions.withoutFortress(chunk);
        assertEquals(Set.of(other), chunk.getAllStarts().keySet());

        assertEquals(List.of(other), NetherAdditions.locatable(HolderSet.direct(List.of(Holder.direct(fortress), Holder.direct(other)))).stream().map(Holder::value).toList());
    }
}
