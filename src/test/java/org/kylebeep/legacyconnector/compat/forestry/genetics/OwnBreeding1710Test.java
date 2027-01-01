package org.kylebeep.legacyconnector.compat.forestry.genetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeMutation;
import legacyconnector.v1_7_10.forestry.api.core.IClimateProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerGrowthHelper;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerGrowthRule;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerRegistry;
import legacyconnector.v1_7_10.forestry.api.genetics.IGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutationCondition;
import legacyconnector.v1_7_10.forestry.api.genetics.IPollinatable;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a 1.7.10 mod's own code says about breeding, pollen and flowers reaches today's Forestry, and what that one finds out reaches the mod. */
class OwnBreeding1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static <T> T made(Class<T> type, InvocationHandler answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, answers));
    }

    private static IAlleleBeeSpecies species(String uid) {
        return made(IAlleleBeeSpecies.class, (p, m, a) -> m.getName().equals("getUID") ? uid : null);
    }

    private static Mutations.BeeMutation mutation(String result) {
        return new Mutations.BeeMutation(species("test.a"), species("test.b"), new IAllele[] {species(result)}, 50);
    }

    // ---- conditions ----

    /** Built against Forestry 4.2: no climate. */
    private static final class Earlier implements IMutationCondition {
        int asked;

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a, IAllele b, IGenome g, IGenome h) {
            asked++;
            return 0.5F;
        }

        @Override public String getDescription() { return "earlier"; }
    }

    /** Built against a later Forestry 4. */
    private static final class Later implements IMutationCondition {
        @Override
        public float getChance(World w, int x, int y, int z, IAllele a, IAllele b, IGenome g, IGenome h, IClimateProvider climate) {
            return 0.25F;
        }

        @Override public String getDescription() { return "later"; }
    }

    @Test
    void aConditionOfEitherVersionIsAsked() {
        Earlier earlier = new Earlier();
        assertEquals(0.5F, ((IMutationCondition) earlier).getChance(null, 0, 0, 0, null, null, null, null, null));
        assertEquals(1, earlier.asked);
        assertEquals(0.25F, new Later().getChance(null, 0, 0, 0, null, null, null, null, null));
    }

    @Test
    void aModsOwnConditionIsWritten() {
        var mutation = mutation("test.c");
        mutation.requireDay();
        mutation.addMutationCondition(new Earlier());
        var written = OwnCondition.conditions(mutation, "name");
        assertEquals(2, written.size());
        assertEquals("forestry:daytime", written.get(0).getAsJsonObject().get("type").getAsString());
        JsonObject own = written.get(1).getAsJsonObject();
        assertEquals("legacyconnector:own_condition", own.get("type").getAsString());
        assertEquals("name", own.get("mutation").getAsString());
        assertEquals(1, own.get("index").getAsInt());
    }

    @Test
    void whatTodaysForestryCannotSayIsAskedHere() {
        var several = mutation("test.c");
        several.restrictBiomeType(new BiomeDictionary.Type[] {BiomeDictionary.Type.FOREST, BiomeDictionary.Type.SWAMP});
        assertEquals("legacyconnector:own_condition", OwnCondition.conditions(several, "n").get(0).getAsJsonObject().get("type").getAsString());
        var one = mutation("test.c");
        one.restrictBiomeType(new BiomeDictionary.Type[] {BiomeDictionary.Type.FOREST});
        assertEquals("c:is_forest", OwnCondition.conditions(one, "n").get(0).getAsJsonObject().get("biome").getAsString());
        var wool = mutation("test.c");
        wool.requireResource(Blocks.wool, 14);
        assertTrue(OwnCondition.conditions(wool, "n").toString().contains("minecraft:red_wool"), "the kind of the block counts");
    }

    @Test
    void mutationsOfTheSameBeesKeepTheirNames() {
        var names = OwnCondition.names(List.of(mutation("test.c"), mutation("test.d"), mutation("test.c")));
        assertEquals(List.of("test.a-test.b=test.c", "test.a-test.b=test.d", "test.a-test.b=test.c#2"), names);
    }

    @Test
    void aMutationOfItsOwnClassAnswersForItsChance() {
        var own = made(IBeeMutation.class, (p, m, a) -> m.getName().equals("getChance") ? 30F : null);
        assertEquals(OwnCondition.WHOLE, OwnCondition.conditions(own, "n").get(0).getAsJsonObject().get("index").getAsInt());
        assertEquals(0.3F, OwnCondition.whole(own, null, null, null, null, null, 1), 1e-6);
        assertEquals(0.15F, OwnCondition.whole(own, null, null, null, null, null, 2), 1e-6, "the housing's doubling is in the mod's answer already");
        assertEquals(0, OwnCondition.whole(own, null, null, null, null, null, 0));
    }

    // ---- flowers ----

    @Test
    void aGrowthRuleIsAskedAsForestryAskedIt() {
        var registry = new FlowerProviders.Registry();
        List<String> asked = new ArrayList<>();
        registry.registerGrowthRule(new IFlowerGrowthRule() {
            @Override
            public boolean growFlower(IFlowerGrowthHelper helper, String type, World world, int x, int y, int z) {
                asked.add("newer " + x + " " + y + " " + z);
                return x == 1;
            }

            @Override
            public boolean growFlower(IFlowerRegistry flowers, String type, World world, IIndividual bee, int x, int y, int z) {
                asked.add("older");
                return false;
            }
        }, new String[] {"testFlowers"});
        assertTrue(registry.growFlower("testFlowers", null, null, 1, 2, 3));
        assertFalse(registry.growFlower("testFlowers", null, null, 4, 5, 6), "only its rules plant a mod's own type");
        assertEquals(List.of("newer 1 2 3", "newer 4 5 6"), asked);
    }

    @Test
    void aRuleFromBeforeTheNewerMethod() {
        var registry = new FlowerProviders.Registry();
        registry.registerGrowthRule(new IFlowerGrowthRule() {
            @Override
            public boolean growFlower(IFlowerGrowthHelper helper, String type, World world, int x, int y, int z) {
                throw new AbstractMethodError();
            }

            @Override
            public boolean growFlower(IFlowerRegistry flowers, String type, World world, IIndividual bee, int x, int y, int z) {
                return true;
            }
        }, new String[] {"testFlowers"});
        assertTrue(registry.growFlower("testFlowers", null, null, 1, 2, 3));
    }

    // ---- pollen ----

    @Test
    void aModsPlantGivesAndTakesPollen() {
        IIndividual pollen = made(IIndividual.class, (p, m, a) -> null);
        List<Object> mated = new ArrayList<>();
        boolean[] ready = {false};
        IPollinatable plant = made(IPollinatable.class, (p, m, a) -> switch (m.getName()) {
            case "getPlantType" -> EnumSet.of(EnumPlantType.Plains);
            case "canMateWith" -> ready[0];
            case "mateWith" -> {
                mated.add(a[0]);
                yield null;
            }
            default -> null;
        });
        assertFalse(OwnPollen.mate(plant, pollen));
        ready[0] = true;
        assertTrue(OwnPollen.mate(plant, pollen));
        assertEquals(1, mated.size());
        assertSame(pollen, mated.get(0));
        assertFalse(OwnPollen.mate(null, pollen));
        IFlowerProvider refuses = made(IFlowerProvider.class, (p, m, a) -> m.getName().equals("isAcceptedPollinatable") ? (Object) (a[1] != plant) : null);
        assertFalse(OwnPollen.accepted(null, plant, refuses), "the bee's flowers decide");
        assertTrue(OwnPollen.accepted(null, plant, null));
    }

    // ---- trackers ----

    /** Today's Forestry, which knows species c and the mutation to it and has counted. */
    private static final class Modern implements ModernTracker {
        final List<String> told = new ArrayList<>();

        @Override public boolean knows(IAlleleSpecies s) { return s.getUID().equals("test.c"); }
        @Override public boolean knows(IMutation m) { return m.getTemplate()[0].getUID().equals("test.c"); }
        @Override public boolean researched(IMutation m) { return false; }
        @Override public void learn(IAlleleSpecies s) { told.add(s.getUID()); }
        @Override public void learn(IMutation m) { told.add("mutation " + m.getTemplate()[0].getUID()); }
        @Override public void research(IMutation m) { told.add("research " + m.getTemplate()[0].getUID()); }
        @Override public Set<String> species() { return Set.of("test.c"); }
        @Override public int queens() { return 2; }
        @Override public int princesses() { return 3; }
        @Override public int drones() { return 5; }
    }

    @Test
    void whatTodaysHousingsFoundIsKnown() {
        Modern modern = new Modern();
        var tracker = new BeeTrackers(() -> {}, () -> null, player -> modern).of(new GameProfile(new UUID(5, 6), "Keeper"));
        assertTrue(tracker.isDiscovered(species("test.c")));
        assertTrue(tracker.isDiscovered(mutation("test.c")));
        assertFalse(tracker.isDiscovered(species("test.d")));
        assertEquals(List.of(2, 3, 5), List.of(tracker.getQueenCount(), tracker.getPrincessCount(), tracker.getDroneCount()));
        tracker.registerQueen(null);
        assertEquals(3, tracker.getQueenCount(), "the mod's own housings' count beside it");
        tracker.registerSpecies(species("test.c"));
        assertEquals(1, tracker.getSpeciesBred(), "known to both is one");
        assertEquals(List.of(), modern.told);
        tracker.registerSpecies(species("test.d"));
        tracker.researchMutation(mutation("test.d"));
        assertEquals(2, tracker.getSpeciesBred());
        assertEquals(List.of("test.d", "mutation test.d", "research test.d"), modern.told);
    }

    /** An apiary that no player placed: its bees are counted for "common", on the server. A client has only what its own player was sent. */
    @Test
    void aHousingWithoutAnOwnerHasATracker() {
        var someone = new GameProfile(new UUID(5, 6), "Keeper");
        assertEquals(ModernTracker.Side.SERVER, ModernTracker.side(null, true, false));
        assertEquals(ModernTracker.Side.SERVER, ModernTracker.side(someone, true, false));
        assertEquals(ModernTracker.Side.CLIENT, ModernTracker.side(someone, false, true));
        assertEquals(ModernTracker.Side.NONE, ModernTracker.side(null, false, true));
        assertEquals(ModernTracker.Side.NONE, ModernTracker.side(someone, false, false));
    }
}
