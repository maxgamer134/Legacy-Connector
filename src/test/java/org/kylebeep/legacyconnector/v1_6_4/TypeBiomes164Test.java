package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_6_4.facade.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayer;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.GenLayerBiome;
import legacyconnector.v1_7_10.net.minecraft.world.gen.layer.IntCache;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Before 1.7 each world type had its own list of biomes: what a mod does to one type leaves the others alone. */
class TypeBiomes164Test {
    private static final String FACADE = "legacyconnector.v1_6_4.facade.net.minecraft.world.WorldType", HELPER = "org.kylebeep.legacyconnector.v1_6_4.bridge.TypeBiomes";
    private static BiomeGenBase[] game;
    private static BiomeGenBase own;
    private final List<List<BiomeManager.BiomeEntry>> kept = new ArrayList<>();
    private final boolean[] wasModded = new boolean[4];
    private final List<WorldType> made = new ArrayList<>();

    @BeforeAll
    static void bootstrap() throws Exception {
        WorldTypeBaseBiomes164Test.bootstrap();
        game = new BiomeGenBase[] {BiomeGenBase.desert, BiomeGenBase.forest, BiomeGenBase.extremeHills, BiomeGenBase.swampland, BiomeGenBase.plains,
                BiomeGenBase.taiga, BiomeGenBase.jungle};
        own = new BiomeGenBase(238, false) { };
    }

    @BeforeEach
    void keep() {
        for (var climate : BiomeManager.BiomeType.values()) wasModded[climate.ordinal()] = BiomeManager.isTypeListModded(climate);
        for (var climate : BiomeManager.BiomeType.values()) kept.add(new ArrayList<>(BiomeManager.getBiomes(climate)));
    }

    @AfterEach
    void putBack() throws Exception {
        for (WorldType type : made) WorldType.worldTypes[type.getWorldTypeID()] = null;
        for (WorldType type : WorldType.worldTypes) if (type != null) forget(type);
        var lists = List.of(BiomeManager.desertBiomes, BiomeManager.warmBiomes, BiomeManager.coolBiomes, BiomeManager.icyBiomes);
        for (int i = 0; i < 4; i++) {
            lists.get(i).clear();
            lists.get(i).addAll(kept.get(i));
            var modded = lists.get(i).getClass().getDeclaredField("modded"); // other tests read the game's own lists
            modded.setAccessible(true);
            modded.setBoolean(lists.get(i), wasModded[i]);
        }
        var f = BiomeManager.class.getDeclaredField("MCC_NOT_IN_DESERT");
        f.setAccessible(true);
        ((Set<?>) f.get(null)).clear();
    }

    private static void forget(WorldType type) throws Exception {
        try {
            WorldType.class.getField("mcc$biomes").set(type, null);
        } catch (NoSuchFieldException e) {
            // before the types had lists
        }
    }

    /** As a mod's type: {@code super(id, name)}. */
    private static final class Mods extends WorldType {
        Mods(String name) {
            super(12, name);
        }
    }

    private WorldType type(String name) {
        WorldType type = new Mods(name);
        made.add(type);
        return type;
    }

    /** What the loader makes of {@code type.addNewBiome(biome)} in a mod from before 1.7. */
    private static void call(String method, WorldType type, BiomeGenBase biome) throws Exception {
        try {
            Class.forName(HELPER).getMethod(method, Object.class, BiomeGenBase.class).invoke(null, type, biome);
        } catch (ClassNotFoundException e) {
            WorldType.class.getMethod(method, BiomeGenBase.class).invoke(type, biome);
        }
    }

    private static BiomeGenBase[] biomes(WorldType type) throws Exception {
        return (BiomeGenBase[]) Class.forName(FACADE).getMethod("getBiomesForWorldType", WorldType.class).invoke(null, type);
    }

    private static void assign(WorldType type, BiomeGenBase... biomes) throws Exception {
        Class.forName(FACADE).getMethod("mcc$set$biomesForWorldType", WorldType.class, BiomeGenBase[].class).invoke(null, type, biomes);
    }

    private static int weight(BiomeGenBase biome) {
        int out = 0;
        for (var climate : BiomeManager.BiomeType.values()) for (var e : BiomeManager.getBiomes(climate)) if (e.biome == biome) out += e.itemWeight;
        return out;
    }

    private static BiomeGenBase[] with(BiomeGenBase[] list, BiomeGenBase more) {
        BiomeGenBase[] out = Arrays.copyOf(list, list.length + 1);
        out[list.length] = more;
        return out;
    }

    private static final class Land extends GenLayer {
        private final int climate;

        Land(int climate) {
            super(1L);
            this.climate = climate;
        }

        @Override
        public int[] getInts(int x, int z, int w, int h) {
            int[] out = IntCache.getIntCache(w * h);
            Arrays.fill(out, 0, w * h, climate);
            return out;
        }
    }

    /** The biomes on 64 by 64 places of one climate. */
    private static Set<Integer> land(WorldType type, int climate) {
        IntCache.resetIntCache();
        GenLayerBiome layer = new GenLayerBiome(200L, new Land(climate), type);
        layer.initWorldGenSeed(1711L);
        int[] ids = layer.getInts(0, 0, 64, 64);
        Set<Integer> out = new TreeSet<>();
        for (int i = 0; i < 64 * 64; i++) out.add(ids[i]);
        return out;
    }

    private static Set<Integer> ids(BiomeGenBase... biomes) {
        Set<Integer> out = new TreeSet<>();
        for (BiomeGenBase b : biomes) out.add(b.biomeID);
        return out;
    }

    @Test
    void whatAModAddsToItsTypeIsInThatTypeOnly() throws Exception {
        WorldType type = type("added");
        call("addNewBiome", type, own);
        assertArrayEquals(with(game, own), biomes(type));
        assertArrayEquals(game, biomes(WorldType.DEFAULT));
        assertEquals(0, weight(own));
    }

    @Test
    void whatAModTakesFromItsTypeStaysInTheOthers() throws Exception {
        WorldType type = type("taken");
        int forest = weight(BiomeGenBase.forest);
        call("removeBiome", type, BiomeGenBase.forest);
        assertEquals(forest, weight(BiomeGenBase.forest));
        assertFalse(List.of(biomes(type)).contains(BiomeGenBase.forest));
        assertTrue(List.of(biomes(WorldType.DEFAULT)).contains(BiomeGenBase.forest));
    }

    /** A type that takes the default one's list and then empties its own. */
    @Test
    void aTypeWithTheDefaultListAndWithoutTheGamesBiomes() throws Exception {
        WorldType type = type("own");
        assign(type, biomes(WorldType.DEFAULT));
        for (BiomeGenBase b : game) call("removeBiome", type, b);
        call("addNewBiome", type, own);
        assertArrayEquals(new BiomeGenBase[] {own}, biomes(type));
        assertArrayEquals(game, biomes(WorldType.DEFAULT));
        for (int climate = 1; climate <= 3; climate++) assertEquals(ids(own), land(type, climate));
        assertEquals(ids(BiomeGenBase.icePlains), land(type, 4));
        assertFalse(land(WorldType.DEFAULT, 3).contains(own.biomeID));
    }

    @Test
    void aBiomeOfTwoTypesCountsOnce() throws Exception {
        call("addNewBiome", WorldType.DEFAULT, own);
        call("addNewBiome", WorldType.LARGE_BIOMES, own);
        call("addNewBiome", WorldType.DEFAULT, own);
        assertEquals(10, weight(own));
        assertTrue(land(WorldType.LARGE_BIOMES, 2).contains(own.biomeID));
        assertTrue(land(WorldType.DEFAULT, 2).contains(own.biomeID));
    }

    @Test
    void theGameRegistryChangesTheDefaultTypeOnly() throws Exception {
        WorldType type = type("other");
        GameRegistry.addBiome(own);
        assertArrayEquals(with(game, own), biomes(WorldType.DEFAULT));
        assertArrayEquals(game, biomes(WorldType.LARGE_BIOMES));
        assertArrayEquals(Arrays.copyOf(game, 6), biomes(WorldType.DEFAULT_1_1));
        assertTrue(land(WorldType.DEFAULT, 2).contains(own.biomeID));
        for (WorldType t : new WorldType[] {WorldType.LARGE_BIOMES, WorldType.DEFAULT_1_1, type}) {
            for (int climate = 1; climate <= 4; climate++) assertFalse(land(t, climate).contains(own.biomeID), t.getWorldTypeName() + climate);
        }
        GameRegistry.removeBiome(own);
        assertArrayEquals(game, biomes(WorldType.DEFAULT));
        assertEquals(0, weight(own));
    }

    /** 1.7 has the ice plains among the cold biomes of every type: adding them to the default type, or taking them back, leaves the others their snow. */
    @Test
    void aBiomeOf17sOwnListsStaysInThem() throws Exception {
        int ice = weight(BiomeGenBase.icePlains);
        Set<Integer> snow = land(WorldType.LARGE_BIOMES, 4);
        assertTrue(snow.contains(BiomeGenBase.icePlains.biomeID));
        GameRegistry.addBiome(BiomeGenBase.icePlains);
        assertArrayEquals(with(game, BiomeGenBase.icePlains), biomes(WorldType.DEFAULT));
        assertEquals(snow, land(WorldType.LARGE_BIOMES, 4));
        GameRegistry.removeBiome(BiomeGenBase.icePlains);
        assertArrayEquals(game, biomes(WorldType.DEFAULT));
        assertEquals(ice, weight(BiomeGenBase.icePlains));
    }

    /** The ice plains were in no list. */
    @Test
    void takingWhatIsNotThereDoesNothing() throws Exception {
        int ice = weight(BiomeGenBase.icePlains);
        GameRegistry.removeBiome(BiomeGenBase.icePlains);
        assertEquals(ice, weight(BiomeGenBase.icePlains));
    }

    /** GenLayerBiome of 1.6.4: any biome of the list on land, in the snow taiga or else the ice plains. */
    @Test
    void aTypeFromBefore17DrawsAsItDid() throws Exception {
        WorldType type = type("untouched");
        for (int climate = 1; climate <= 3; climate++) assertEquals(ids(game), land(type, climate));
        assertEquals(ids(BiomeGenBase.taiga, BiomeGenBase.icePlains), land(type, 4));
        assertEquals(ids(BiomeGenBase.ocean), land(type, 0));
        assign(type, own, BiomeGenBase.taiga);
        assertEquals(ids(own, BiomeGenBase.taiga), land(type, 2));
        assertEquals(0, weight(own));
    }

    /** 1.7's own types keep its lists by climate. */
    @Test
    void theTypesOf17StayAsTheyWere() {
        assertTrue(land(WorldType.LARGE_BIOMES, 2).contains(BiomeGenBase.roofedForest.biomeID));
        assertTrue(land(WorldType.DEFAULT, 1).contains(BiomeGenBase.savanna.biomeID));
    }
}
