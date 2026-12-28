package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_20_1.migrate.GapCompat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Loss rows 46, 49, 69, 70, 71, 74 and 82: 1.16 block, spawner, fish, banner and villager members answered as 1.16 did. */
class BlockMembers1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A 1.16 mod's light block: not air to the chunk, but air to Forge's question. */
    static class FakeAir extends net.minecraft.world.level.block.Block {
        FakeAir(BlockBehaviour.Properties properties) {
            super(properties);
        }

        public boolean isAir(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
            return pos.getY() > 0 || Misc1165.plainAir(this, state, level, pos);
        }
    }

    @Test
    void aBlocksOwnIsAirIsAsked() {
        var registry = (net.minecraft.core.MappedRegistry<net.minecraft.world.level.block.Block>) net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        registry.unfreeze();
        BlockState own = new FakeAir(BlockBehaviour.Properties.of()).defaultBlockState();
        assertFalse(own.isAir());
        assertTrue(Misc1165.isAir(own, null, BlockPos.ZERO.above()));
        assertFalse(Misc1165.isAir(own, null, BlockPos.ZERO), "its super call answers without asking it again");
        assertTrue(Misc1165.isAir(Blocks.AIR.defaultBlockState(), null, BlockPos.ZERO));
    }

    /** Row 70: XYZ is told from XZ by the offset function. */
    @Test
    void offsetTypes() {
        assertEquals(BlockBehaviour.OffsetType.XYZ, Blocks1165.offsetType(Blocks.SHORT_GRASS));
        assertEquals(BlockBehaviour.OffsetType.XZ, Blocks1165.offsetType(Blocks.DANDELION));
        assertEquals(BlockBehaviour.OffsetType.NONE, Blocks1165.offsetType(Blocks.STONE));
    }

    /** A block whose state answers {@code getOffset} the way a mod's hook in it does: with a question for the block's offset type. */
    static class HookedOffset extends net.minecraft.world.level.block.Block {
        HookedOffset(BlockBehaviour.Properties properties) {
            super(properties);
            registerDefaultState(new BlockState(this, new it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap<>(), null) {
                @Override
                public net.minecraft.world.phys.Vec3 getOffset(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
                    return Blocks1165.offsetType(HookedOffset.this) == BlockBehaviour.OffsetType.NONE ? net.minecraft.world.phys.Vec3.ZERO : super.getOffset(level, pos);
                }
            });
        }
    }

    /** The question for the offset type does not go through the method that asks it. */
    @Test
    void offsetTypeInsideAHookOfGetOffset() {
        ((net.minecraft.core.MappedRegistry<net.minecraft.world.level.block.Block>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).unfreeze();
        var block = new HookedOffset(BlockBehaviour.Properties.of().offsetType(BlockBehaviour.OffsetType.XYZ));
        assertEquals(BlockBehaviour.OffsetType.XYZ, Blocks1165.offsetType(block));
        BlockPos pos = new BlockPos(7, 64, 13);
        var plain = Blocks.SHORT_GRASS.defaultBlockState().getOffset(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, pos);
        assertEquals(plain, block.defaultBlockState().getOffset(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, pos));
    }

    /** Row 69: the enchantment levels of a 1.16 experience question ride on a tool. */
    @Test
    void experienceQuestionsCarryTheEnchantmentLevels() {
        var registries = VanillaRegistries.createLookup();
        assertTrue(GapCompat.toolWith(registries, 0, 0).isEmpty(), "no levels: bare hand");
        ItemStack tool = GapCompat.toolWith(registries, 3, 1);
        var enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
        assertEquals(3, tool.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.FORTUNE)));
        assertEquals(1, tool.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH)));
    }

    /** Row 74: a 1.16 spawner entry keeps the weight it was made with. */
    @Test
    void spawnerEntriesKeepTheirWeight() {
        CompoundTag pig = new CompoundTag();
        pig.putString("id", "minecraft:pig");
        SpawnData heavy = Misc1165.spawnData(7, pig);
        SpawnData light = Misc1165.spawnData(2, pig.copy());
        assertEquals(7, Misc1165.spawnDataWeight(heavy));
        assertEquals(2, Misc1165.spawnDataWeight(light), "entries are told apart by identity, not by their entity");
        assertEquals(7, Misc1165.spawnDataSave(heavy).getIntOr("Weight", 0));
        assertEquals(7, Misc1165.spawnDataWeight(Misc1165.spawnDataFrom(Misc1165.spawnDataSave(heavy))));
        assertEquals(0, Misc1165.spawnDataWeight(Misc1165.spawnData(-3, pig)), "1.16 never drew a negative or zero weight");
    }

    /** Row 82: 1.16's fish rule, water at the position and above it, without 1.17's height band. */
    @Test
    void fishSpawnInWaterTwoDeep() {
        BlockPos pos = new BlockPos(0, -40, 0);
        assertTrue(Entities1165.checkFishSpawnRules(null, level(Map.of(pos, Blocks.WATER, pos.above(), Blocks.WATER)), null, pos, null));
        assertFalse(Entities1165.checkFishSpawnRules(null, level(Map.of(pos, Blocks.WATER)), null, pos, null), "air above");
        assertFalse(Entities1165.checkFishSpawnRules(null, level(Map.of(pos.above(), Blocks.WATER)), null, pos, null));
    }

    /** Row 71: a block's own canCreatureSpawn answers 1.16's question; without one (and as the super call) the state's spawn predicate does. */
    @Test
    void creatureSpawnAsksTheBlocksOwnRule() throws Exception {
        testentries.SpawnRuleBlock1165 block = unregistered(testentries.SpawnRuleBlock1165::new);
        BlockState state = block.defaultBlockState();
        BlockPos pos = BlockPos.ZERO;
        LevelAccessor level = level(Map.of());
        assertTrue(Blocks1165.canCreatureSpawn(state, level, pos, SpawnPlacementTypes.IN_WATER, EntityType.ZOMBIE));
        assertEquals(SpawnPlacementTypes.IN_WATER, block.asked, "the placement type is passed through");
        assertTrue(Blocks1165.canCreatureSpawn(block, state, level, pos, SpawnPlacementTypes.ON_GROUND, EntityType.ZOMBIE));
        assertFalse(Blocks1165.canCreatureSpawnDefault(block, state, level, pos, SpawnPlacementTypes.ON_GROUND, EntityType.ZOMBIE), "Forge 36's default");
        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        assertFalse(Blocks1165.canCreatureSpawn(barrier, level, pos, SpawnPlacementTypes.NO_RESTRICTIONS, EntityType.ZOMBIE),
                "a block without an override answers its predicate, not the placement type's test");
        assertFalse(GapCompat.stateIsValidSpawn(barrier, level, pos, SpawnPlacementTypes.NO_RESTRICTIONS, EntityType.ZOMBIE));
    }

    /** Row 46: a profession's job site type, read through the record's own predicate (what a subclass's super call answers). */
    @Test
    void professionJobSiteType() {
        var armorer = net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE.getValueOrThrow(net.minecraft.world.entity.ai.village.poi.PoiTypes.ARMORER);
        var profession = net.minecraft.world.entity.npc.villager.VillagerProfession.ARMORER;
        assertEquals(armorer, org.kylebeep.legacyconnector.v1_18_2.migrate.Villagers1182.jobPoiType(profession));
        assertEquals(armorer, org.kylebeep.legacyconnector.v1_18_2.migrate.Villagers1182.jobPoiTypeDefault(profession));
        assertEquals(null, org.kylebeep.legacyconnector.v1_18_2.migrate.Villagers1182.jobPoiTypeDefault(net.minecraft.world.entity.npc.villager.VillagerProfession.NONE));
    }

    /** Row 49: a mod pattern's 1.16 code names its id for the world upgrade; other codes are left to vanilla's table. */
    @Test
    void bannerCodesOfModPatterns() {
        BannerData1165.create("LC_TEST", "lc_test_rune", "lctr", true);
        assertEquals("minecraft:lc_test_rune", BannerData1165.idOfHash("lctr"));
        assertEquals(null, BannerData1165.idOfHash("cre"), "vanilla's codes are the upgrade's own");
        assertEquals(null, BannerData1165.idOfHash(null));
    }

    /** A block made outside registration (the block registry is frozen once bootstrap is over). */
    private static <T> T unregistered(java.util.function.Supplier<T> make) throws Exception {
        java.lang.reflect.Field frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        java.lang.reflect.Field intrusive = net.minecraft.core.MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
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

    private static LevelAccessor level(Map<BlockPos, net.minecraft.world.level.block.Block> blocks) {
        return (LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (p, m, a) -> {
            if (m.getName().equals("getBlockState")) {
                var b = blocks.get(a[0]);
                BlockState s = b == null ? Blocks.AIR.defaultBlockState() : b.defaultBlockState();
                return s;
            }
            throw new UnsupportedOperationException(m.getName());
        });
    }
}
