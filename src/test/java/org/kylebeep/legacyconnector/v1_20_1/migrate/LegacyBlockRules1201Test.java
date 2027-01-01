package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Villagers1182;

/** Follow-ups of the 1.16.5 loss rows: Forge 40-47 block spawn rules, super calls of experience overrides, 1.16-1.18 point type predicates. */
class LegacyBlockRules1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** F1: a block's own isValidSpawn answers the 1.20.1 calls; its super call and blocks without one answer the state's predicate. */
    @Test
    void forgeSpawnRuleOverride() throws Exception {
        var block = unregistered(testentries.SpawnRuleBlock1201::new);
        var state = block.defaultBlockState();
        LevelAccessor level = level();
        assertTrue(GapCompat.stateIsValidSpawn(state, level, BlockPos.ZERO, SpawnPlacementTypes.ON_GROUND, EntityType.ZOMBIE));
        assertTrue(GapCompat.blockIsValidSpawn(block, state, level, BlockPos.ZERO, SpawnPlacementTypes.ON_GROUND, EntityType.ZOMBIE));
        assertFalse(GapCompat.blockIsValidSpawnDefault(block, state, level, BlockPos.ZERO, SpawnPlacementTypes.ON_GROUND, EntityType.ZOMBIE));
        assertFalse(GapCompat.stateIsValidSpawn(Blocks.BARRIER.defaultBlockState(), level, BlockPos.ZERO, SpawnPlacementTypes.NO_RESTRICTIONS, EntityType.ZOMBIE));
    }

    /** F2: a plain experience call asks the block (its override); a super call answers the game class above it, never the override again. */
    @Test
    void experienceSuperCallsAnswerTheGameClass() throws Exception {
        var ore = unregistered(testentries.XpOre1201::new);
        var state = ore.defaultBlockState();
        LevelAccessor level = level();
        assertEquals(99, GapCompat.blockExpDrop(ore, state, level, level.getRandom(), BlockPos.ZERO, 0, 0));
        assertEquals(5, GapCompat.blockExpDropDefault(ore, state, level, level.getRandom(), BlockPos.ZERO, 0, 0), "the ore's own range");
        assertEquals(0, GapCompat.expDropAbove(Blocks.STONE, Blocks.STONE.defaultBlockState(), level, BlockPos.ZERO, 0, 0), "a plain block drops none");
    }

    /** F3: a profession's job site follows its type's 1.16 predicate; a four-argument type takes only itself. */
    @Test
    void pointTypePredicates() {
        var armorer = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolderOrThrow(PoiTypes.ARMORER);
        var butcher = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getHolderOrThrow(PoiTypes.BUTCHER);
        PoiType anySmith = Villagers1182.newPoiType("smith", Set.of(), 1, (java.util.function.Predicate<PoiType>) t -> t == armorer.value(), 1);
        assertTrue(Villagers1182.jobSite(anySmith).test(armorer));
        assertFalse(Villagers1182.jobSite(anySmith).test(butcher));
        PoiType plain = Villagers1182.newPoiType("plain", Set.of(), 1, 1);
        // before it is registered: mods register a type under new ResourceLocation(type.toString())
        assertEquals("plain", org.kylebeep.legacyconnector.v1_18_2.migrate.Members1182.poiName(plain));
        assertEquals("smith", org.kylebeep.legacyconnector.v1_18_2.migrate.Members1182.poiName(anySmith));
        assertEquals("armorer", org.kylebeep.legacyconnector.v1_18_2.migrate.Members1182.poiName(armorer.value()));
        assertTrue(Villagers1182.predicate(plain).test(plain));
        assertFalse(Villagers1182.jobSite(plain).test(armorer));
        PoiType twin = Villagers1182.newPoiType("twin", Set.of(), 1, 1);
        assertFalse(Villagers1182.predicate(plain).test(twin), "the predicate is the type's own, by identity");
        // a subclass's super(.., predicate, ..) call: the loader's post hook keeps it against the new object
        Villagers1182.keepPredicate(twin, (java.util.function.Predicate<PoiType>) t -> t == butcher.value());
        assertTrue(Villagers1182.jobSite(twin).test(butcher));
        assertFalse(Villagers1182.jobSite(twin).test(armorer));
        assertTrue(Villagers1182.predicate(plain).test(plain), "an equal record keeps its own");
    }

    private static LevelAccessor level() {
        RandomSource random = RandomSource.create(1);
        return (LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "getBlockState": return Blocks.AIR.defaultBlockState();
                case "getBlockEntity": return null;
                case "registryAccess": return RegistryAccess.EMPTY;
                case "getRandom": return random;
                default: throw new UnsupportedOperationException(m.getName());
            }
        });
    }

    private static <T> T unregistered(java.util.function.Supplier<T> make) throws Exception {
        java.lang.reflect.Field frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        java.lang.reflect.Field intrusive = net.minecraft.core.MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        var blocks = BuiltInRegistries.BLOCK;
        boolean wasFrozen = frozen.getBoolean(blocks);
        Object before = intrusive.get(blocks);
        frozen.setBoolean(blocks, false);
        intrusive.set(blocks, new java.util.IdentityHashMap<>());
        try {
            return make.get();
        } finally {
            intrusive.set(blocks, before);
            frozen.setBoolean(blocks, wasFrozen);
        }
    }
}
