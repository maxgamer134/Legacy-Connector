package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.forestry.api.apiculture.IHiveDrop;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveDescription;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveGen;
import legacyconnector.v1_7_10.forestry.api.apiculture.hives.IHiveRegistry;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.OriginalTrees;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** A mod's wild hives stand in new chunks, where and as often as Forestry 4 put them. */
class HivesTest {
    private double amount = 1;
    private final Hives.Registry registry = new Hives.Registry(() -> amount);
    private final Hives.GenHelper helper = new Hives.GenHelper();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void close() {
        registry.close();
    }

    /** A hive of glowstone that likes every place, and notes where it was put. */
    private static class Hive implements IHiveDescription {
        final IHiveGen gen;
        final List<BlockPos> placed = new ArrayList<>();
        float chance = 100;

        Hive(IHiveGen gen) {
            this.gen = gen;
        }

        @Override public IHiveGen getHiveGen() { return gen; }
        @Override public Block getBlock() { return Blocks.glowstone; }
        @Override public int getMeta() { return 0; }
        @Override public boolean isGoodBiome(BiomeGenBase biome) { return true; }
        @Override public boolean isGoodHumidity(EnumHumidity humidity) { return true; }
        @Override public boolean isGoodTemperature(EnumTemperature temperature) { return true; }
        @Override public float getGenChance() { return chance; }
        @Override public void postGen(World world, int x, int y, int z) { placed.add(new BlockPos(x, y, z)); }
    }

    /** Chunk (2, -3): {@code ground} up to 63, and above it, when asked, a roof of leaves from 70 to 72. */
    private static Map<BlockPos, BlockState> chunk(Block ground, boolean leaves) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (int x = 32; x < 48; x++) {
            for (int z = -48; z < -32; z++) {
                blocks.put(new BlockPos(x, 63, z), BlockBridge.toModern(ground, 0));
                for (int y = 70; leaves && y < 73; y++) blocks.put(new BlockPos(x, y, z), BlockBridge.toModern(Blocks.leaves, 0));
            }
        }
        return blocks;
    }

    /** Populates the chunk; where glowstone stands afterwards. */
    private static List<BlockPos> populate(Map<BlockPos, BlockState> blocks, int top, long seed) {
        World world = new World(OriginalTrees.level(blocks)) {
            @Override
            public boolean setBlock(int x, int y, int z, Block block, int meta, int flags) {
                blocks.put(new BlockPos(x, y, z), BlockBridge.toModern(block, meta));
                return true;
            }

            @Override public int getHeightValue(int x, int z) { return top; }
            @Override public BiomeGenBase getBiomeGenForCoords(int x, int z) { return BiomeGenBase.plains; }
            @Override public void markBlockForUpdate(int x, int y, int z) { }
        };
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(null, world, new Random(seed), 2, -3, false));
        List<BlockPos> out = new ArrayList<>();
        blocks.forEach((pos, state) -> {
            if (state.is(net.minecraft.world.level.block.Blocks.GLOWSTONE)) out.add(pos);
        });
        return out;
    }

    @Test
    void oneHiveAChunkOnTheGround() {
        Hive one = new Hive(helper.ground(new Block[] {Blocks.grass, Blocks.dirt})), two = new Hive(one.gen);
        registry.registerHive("test:one", one);
        registry.registerHive("test:two", two);
        for (long seed = 0; seed < 20; seed++) {
            one.placed.clear();
            two.placed.clear();
            var there = populate(chunk(Blocks.grass, false), 64, seed);
            assertEquals(1, there.size());
            BlockPos at = there.get(0);
            assertEquals(64, at.getY());
            assertTrue(at.getX() >= 32 && at.getX() < 48 && at.getZ() >= -48 && at.getZ() < -32, at::toString);
            one.placed.addAll(two.placed);
            assertEquals(there, one.placed);
        }
        assertEquals(List.of(), populate(chunk(Blocks.stone, false), 64, 1)); // no ground of its own
    }

    @Test
    void underTheLeavesOfATree() {
        Hive hive = new Hive(helper.tree());
        registry.registerHive("test:hive", hive);
        var there = populate(chunk(Blocks.grass, true), 73, 1);
        assertEquals(1, there.size());
        assertEquals(69, there.get(0).getY());
        assertEquals(List.of(), populate(chunk(Blocks.grass, false), 64, 1)); // no tree
    }

    /** One in four chunks for 25 percent, twice that when the player asks for twice as many hives, and none for none. */
    @Test
    void asOftenAsItsChanceSays() {
        Hive hive = new Hive(helper.ground(new Block[] {Blocks.grass}));
        hive.chance = 25;
        registry.registerHive("test:hive", hive);
        int once = chunksWith();
        amount = 2;
        int twice = chunksWith();
        amount = 0;
        assertEquals(0, chunksWith());
        assertTrue(once > 60 && once < 140, once + " of 400");
        assertTrue(twice > 150 && twice < 250, twice + " of 400");
    }

    private static int chunksWith() {
        int chunks = 0;
        var blocks = chunk(Blocks.grass, false);
        for (long seed = 0; seed < 400; seed++) chunks += populate(new HashMap<>(blocks), 64, seed * 7919).size();
        return chunks;
    }

    @Test
    void theHiveDecidesWhereItLives() {
        List<Object> asked = new ArrayList<>();
        Hive hive = new Hive(helper.ground(new Block[] {Blocks.grass})) {
            @Override public boolean isGoodBiome(BiomeGenBase biome) { asked.add(biome); return true; }
            @Override public boolean isGoodHumidity(EnumHumidity humidity) { asked.add(humidity); return true; }
            @Override public boolean isGoodTemperature(EnumTemperature temperature) { asked.add(temperature); return false; }
        };
        registry.registerHive("test:hive", hive);
        assertEquals(List.of(), populate(chunk(Blocks.grass, false), 64, 1));
        // plains: humidity 0.4, temperature 0.8; the place is tried four times
        assertEquals(List.of(BiomeGenBase.plains, EnumHumidity.NORMAL, EnumTemperature.NORMAL, EnumTemperature.NORMAL, EnumTemperature.NORMAL, EnumTemperature.NORMAL), asked);
    }

    @Test
    void dropsBelongToAHiveThatIsThere() {
        IHiveDrop drop = new org.kylebeep.legacyconnector.compat.forestry.base.IHiveDropBase() { };
        registry.addDrops(IHiveRegistry.forest, new IHiveDrop[] {drop});
        registry.addDrops(IHiveRegistry.forest, List.of(drop));
        assertEquals(2, registry.drops(IHiveRegistry.forest).size());
        assertSame(drop, registry.drops(IHiveRegistry.forest).get(1));
        assertEquals(List.of(), registry.drops(IHiveRegistry.end));
        assertThrows(IllegalArgumentException.class, () -> registry.addDrops("test:hive", List.of(drop)));
        registry.registerHive("test:hive", new Hive(helper.tree()));
        registry.addDrops("test:hive", List.of(drop));
        assertEquals(1, registry.drops("test:hive").size());
        assertThrows(IllegalArgumentException.class, () -> registry.registerHive("test:hive", new Hive(helper.tree())));
        assertThrows(IllegalArgumentException.class, () -> registry.registerHive(IHiveRegistry.forest, new Hive(helper.tree())));
        assertThrows(IllegalArgumentException.class, () -> registry.registerHive("test:null", null));
    }
}
