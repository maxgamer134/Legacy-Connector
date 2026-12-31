package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.EntityRegistry;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** FML's addSpawn and removeSpawn change the lists of the named biomes only, those of the game's mobs too, and the world's data says so. */
class SpawnRegistry1710Test {
    static class ModMob {}

    private static final EnumCreatureType MONSTER = EnumCreatureType.monster;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void restore() {
        for (BiomeGenBase b : new BiomeGenBase[] {BiomeGenBase.plains, BiomeGenBase.desert, BiomeGenBase.hell}) {
            var list = b.getSpawnableList(MONSTER);
            list.clear();
            for (var e : b.mcc$firstSpawnableList(MONSTER)) list.add(new BiomeGenBase.SpawnListEntry(e.entityClass, e.itemWeight, e.minGroupCount, e.maxGroupCount));
        }
        EntityRegistry.removeSpawn(ModMob.class, MONSTER, BiomeGenBase.plains, BiomeGenBase.desert, BiomeGenBase.hell);
    }

    private static List<EntityRegistry.Spawn> modSpawns() {
        return EntityRegistry.mcc$spawns().stream().filter(s -> s.entityClass() == ModMob.class).toList();
    }

    private static List<Integer> weights(BiomeGenBase biome) {
        return modSpawns().stream().filter(s -> s.biomes().contains(biome)).map(EntityRegistry.Spawn::weight).toList();
    }

    private static String entries(BiomeGenBase biome, Class<?> mob) {
        StringBuilder out = new StringBuilder();
        for (var e : biome.getSpawnableList(MONSTER)) if (e.entityClass == mob) out.append(e.itemWeight).append('/').append(e.minGroupCount).append('/').append(e.maxGroupCount).append(' ');
        return out.toString().trim();
    }

    @Test
    void aModsMobIsTakenOffTheNamedBiomesOnly() {
        EntityRegistry.addSpawn(ModMob.class, 7, 1, 2, MONSTER, BiomeGenBase.plains, BiomeGenBase.desert);
        EntityRegistry.removeSpawn(ModMob.class, MONSTER, BiomeGenBase.desert);
        assertEquals(1, modSpawns().size());
        assertEquals(List.of(BiomeGenBase.plains), modSpawns().get(0).biomes());
    }

    @Test
    void addingAgainChangesTheFirstEntryAndAddsAnother() {
        EntityRegistry.addSpawn(ModMob.class, 7, 1, 2, MONSTER, BiomeGenBase.plains, BiomeGenBase.desert);
        EntityRegistry.addSpawn(ModMob.class, 9, 3, 4, MONSTER, BiomeGenBase.plains);
        assertEquals(List.of(7), weights(BiomeGenBase.desert));
        assertEquals(List.of(9, 9), weights(BiomeGenBase.plains));
        EntityRegistry.addSpawn(ModMob.class, 2, 1, 1, MONSTER, BiomeGenBase.plains);
        assertEquals(List.of(2, 9, 2), weights(BiomeGenBase.plains), "only the first one changes");
        EntityRegistry.addSpawn(EntityZombie.class, 5, 1, 1, MONSTER, BiomeGenBase.plains);
        assertEquals("5/1/1 5/1/1", entries(BiomeGenBase.plains, EntityZombie.class));
        assertEquals("100/4/4", entries(BiomeGenBase.desert, EntityZombie.class));
    }

    @Test
    void addSpawnPutsItsEntriesIntoTheBiomesList() {
        EntityRegistry.addSpawn(ModMob.class, 7, 1, 2, MONSTER, BiomeGenBase.plains);
        BiomeGenBase.plains.getSpawnableList(MONSTER).add(new BiomeGenBase.SpawnListEntry(ModMob.class, 5, 1, 1));
        EntityRegistry.addSpawn(ModMob.class, 9, 3, 4, MONSTER, BiomeGenBase.plains);
        assertEquals("9/3/4 5/1/1 9/3/4", entries(BiomeGenBase.plains, ModMob.class), "only the first one changes");
        assertEquals(List.of(9, 9), weights(BiomeGenBase.plains), "the mod's own entry is not one of addSpawn's");
    }

    @Test
    void aMobTakenOffTheListByHandSpawnsNoMore() {
        EntityRegistry.addSpawn(ModMob.class, 7, 1, 2, MONSTER, BiomeGenBase.plains, BiomeGenBase.desert);
        assertEquals("7/1/2", entries(BiomeGenBase.desert, ModMob.class));
        BiomeGenBase.desert.getSpawnableList(MONSTER).removeIf(e -> e.entityClass == ModMob.class);
        assertEquals(List.of(), weights(BiomeGenBase.desert));
        for (var e : BiomeGenBase.plains.getSpawnableList(MONSTER)) if (e.entityClass == ModMob.class) e.itemWeight = 3;
        assertEquals(List.of(3), weights(BiomeGenBase.plains));
    }

    /** A world of a mod's own dimension: its provider names the mobs. */
    static final class Provided extends legacyconnector.v1_7_10.net.minecraft.world.WorldServer {
        legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider asked;

        private Provided() {
            super((net.minecraft.server.level.ServerLevel) null);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider getChunkProvider() {
            return asked;
        }

        @Override
        public BiomeGenBase getBiomeGenForCoords(int x, int z) {
            return BiomeGenBase.desert;
        }
    }

    @Test
    void aRandomCreatureComesFromTheChunkProvider() throws Exception {
        var world = org.kylebeep.legacyconnector.Allocated.of(Provided.class);
        world.rand = new java.util.Random(1);
        var provider = new testmod1710.OwnMobs1710();
        var entry = new BiomeGenBase.SpawnListEntry(ModMob.class, 1, 1, 1);
        provider.mobs = List.of(entry);
        world.asked = provider;
        for (int i = 0; i < 20; i++) org.junit.jupiter.api.Assertions.assertSame(entry, world.spawnRandomCreature(MONSTER, 0, 64, 0));
        provider.mobs = null;
        org.junit.jupiter.api.Assertions.assertNull(world.spawnRandomCreature(MONSTER, 0, 64, 0));

        var server = new legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer(world);
        legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer.mcc$set$currentChunkProvider(server, provider);
        org.junit.jupiter.api.Assertions.assertNull(server.getPossibleCreatures(MONSTER, 0, 64, 0), "the mod's generator names none");
        var plain = org.kylebeep.legacyconnector.Allocated.of(GeneratorProviders1710.Overworld.class);
        legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer.mcc$set$currentChunkProvider(server, plain);
        org.junit.jupiter.api.Assertions.assertSame(BiomeGenBase.desert.getSpawnableList(MONSTER), server.getPossibleCreatures(MONSTER, 0, 64, 0));
    }

    @Test
    void noBiomesNamedAddsNowhere() {
        EntityRegistry.addSpawn(ModMob.class, 7, 1, 2, MONSTER);
        assertTrue(modSpawns().isEmpty());
    }

    @Test
    void editsOfTheGamesMobsReachTheWorldData() {
        EntityRegistry.removeSpawn(EntityCreeper.class, MONSTER, BiomeGenBase.desert);
        EntityRegistry.addSpawn(EntityZombie.class, 5, 1, 1, MONSTER, BiomeGenBase.desert);
        EntityRegistry.addSpawn(EntityWitch.class, 3, 0, 0, MONSTER, BiomeGenBase.hell);
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        LegacyEntitySpawns.contribute(out);
        String all = String.join("\n", out.entrySet().stream().filter(e -> e.getKey().contains("/spawns/game_"))
                .map(e -> new String(e.getValue().get(), StandardCharsets.UTF_8)).toList());
        assertTrue(all.contains("\"biomes\":[\"minecraft:desert\"],\"families\":[\"c:is_desert\"],\"category\":\"monster\",\"entity\":\"minecraft:creeper\",\"spawners\":[]"), all);
        assertTrue(all.contains("\"entity\":\"minecraft:zombie\",\"spawners\":[{\"weight\":5,\"minCount\":1,\"maxCount\":1},{\"weight\":5,\"minCount\":1,\"maxCount\":1}]"), all);
        assertTrue(all.contains("\"minecraft:nether_wastes\"") && all.contains("\"entity\":\"minecraft:witch\",\"spawners\":[{\"weight\":3,\"minCount\":1,\"maxCount\":1}]"), all);
        assertEquals(3, all.lines().count(), all);
    }

    @Test
    void theGamesOwnListsAreThoseOf1710() {
        assertEquals("", entries(BiomeGenBase.hell, EntityZombie.class));
        assertEquals("", entries(BiomeGenBase.hell, EntityBlaze.class));
        assertEquals(3, BiomeGenBase.hell.getSpawnableList(MONSTER).size());
        assertTrue(BiomeGenBase.icePlains.getSpawnableList(EnumCreatureType.creature).isEmpty());
        assertEquals(5, BiomeGenBase.jungle.getSpawnableList(EnumCreatureType.creature).size());
        assertEquals(5, BiomeGenBase.jungleEdge.getSpawnableList(EnumCreatureType.creature).size());
        assertEquals("2/1/1", entries(BiomeGenBase.jungle, EntityOcelot.class));
        assertEquals("", entries(BiomeGenBase.jungleEdge, EntityOcelot.class));
        assertEquals(1, BiomeGenBase.mushroomIsland.getSpawnableList(EnumCreatureType.creature).size());
    }

    @Test
    void theSnowyForestIsFrozen() {
        assertTrue(BiomeDictionary.isBiomeOfType(BiomeGenBase.coldTaiga, BiomeDictionary.Type.FROZEN));
        assertTrue(BiomeDictionary.isBiomeOfType(BiomeGenBase.coldTaiga, BiomeDictionary.Type.FOREST));
        assertTrue(BiomeDictionary.isBiomeOfType(BiomeGenBase.mesa, BiomeDictionary.Type.DESERT));
        assertFalse(BiomeDictionary.isBiomeOfType(BiomeGenBase.forest, BiomeDictionary.Type.FROZEN));
    }
}
