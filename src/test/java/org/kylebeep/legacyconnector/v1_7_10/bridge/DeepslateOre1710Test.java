package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

class DeepslateOre1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static final class CustomRenderOreBlock extends Block {
        private final boolean opaque;
        private final boolean normal;

        CustomRenderOreBlock(boolean opaque, boolean normal) {
            super(Material.rock);
            this.opaque = opaque;
            this.normal = normal;
        }

        @Override
        public int getRenderType() {
            return 66;
        }

        @Override
        public boolean isOpaqueCube() {
            return opaque;
        }

        @Override
        public boolean renderAsNormalBlock() {
            return normal;
        }
    }

    private static LevelAccessor levelReturning(BlockState host) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(),
                new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState")) return host;
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == int.class) return 0;
                    return null;
                });
    }

    @Test
    void isOreAcceptsOpaqueCustomRendererOreAndRejectsNonCube() {
        assertTrue(BlockBridge.isOre(new CustomRenderOreBlock(true, true), "tiered_ore"));
        assertFalse(BlockBridge.isOre(new CustomRenderOreBlock(false, true), "tiered_ore"));
        assertTrue(BlockBridge.isOre(new CustomRenderOreBlock(true, false), "tiered_ore"), "a full cube drawn by the mod's own renderer (#721)");
    }

    /** A mod with a world generator: its plain rock may be a hidden ore, its stone hearth is none (#763). */
    @Test
    void aHearthOfStoneIsNoHiddenOre() {
        for (boolean cube : new boolean[] {true, false}) {
            Block block = new Block(Material.rock) {
                @Override
                public boolean isOpaqueCube() {
                    return cube;
                }
            };
            block.setHardness(2.0F);
            LegacyBlockAdapter adapter = LegacyBlockAdapter.create(block);
            block.mcc$modern = adapter.block();
            net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.BLOCK,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("hearthtest", cube ? "apatite" : "hearth"), adapter.block());
            BlockBridge.considerHiddenOre(block, "hearthtest");
            assertEquals(cube, adapter.deepVariant() != null);
        }
    }

    @Test
    void oreNamesEndingInBlockAreNotStorageBlocks() {
        Block b = new CustomRenderOreBlock(true, true);
        for (String n : new String[] {"orespawn_oreredanttrollblock", "orespawn_oresaltblock", "orespawn_oretermitetrollblock"})
            assertFalse(BlockBridge.storageNamed(b, n), n);
        for (String n : new String[] {"tinblock", "blockuraniumblock", "copper_block", "storage_crate", "blockTin"})
            assertTrue(BlockBridge.storageNamed(b, n), n);
    }

    @Test
    void mixedStoneAndNetherOreDictBlockRemainsStoneHost() {
        Block shared = new CustomRenderOreBlock(true, true);
        ItemBlock sharedItem = new ItemBlock(shared);
        BlockBridge.oreRegisteredInOreDict(sharedItem, 0, "oreCopper");
        BlockBridge.oreRegisteredInOreDict(sharedItem, 1, "oreNetherCopper");
        assertFalse(BlockBridge.nonStoneHost(shared));

        Block netherOnly = new CustomRenderOreBlock(true, true);
        ItemBlock netherItem = new ItemBlock(netherOnly);
        BlockBridge.oreRegisteredInOreDict(netherItem, 0, "oreNetherCopper");
        assertTrue(BlockBridge.nonStoneHost(netherOnly));
    }

    @Test
    void deepslateOreSubstitutesForDeepslateTuffAndDeepOres() {
        Block legacyOre = new CustomRenderOreBlock(true, true);
        LegacyBlockAdapter base = LegacyBlockAdapter.create(legacyOre);
        LegacyBlockAdapter twin = LegacyBlockAdapter.create(legacyOre);
        base.linkDeepVariant(twin);

        BlockState stoneOre = base.stateForMeta(3);
        BlockState deepOre = twin.stateForMeta(3);
        BlockPos above = new BlockPos(0, 4, 0);
        BlockPos below = new BlockPos(0, -32, 0);

        // above y=0: depends on host rock (deepslate/tuff/deep ore -> deep; stone/air -> stone)
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(Blocks.DEEPSLATE.defaultBlockState()), stoneOre, above, true));
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(Blocks.TUFF.defaultBlockState()), stoneOre, above, true));
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState()), stoneOre, above, true));
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(twin.stateForMeta(1)), stoneOre, above, true));
        assertEquals(stoneOre, World.mcc$deepslateOre(levelReturning(Blocks.STONE.defaultBlockState()), stoneOre, above, true));
        assertEquals(stoneOre, World.mcc$deepslateOre(levelReturning(Blocks.AIR.defaultBlockState()), stoneOre, above, true));

        // below y=0 during worldgen: always deepslate variant regardless of replaced block (granite, diorite, stone, gravel, air)
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(Blocks.GRANITE.defaultBlockState()), stoneOre, below, true));
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(Blocks.STONE.defaultBlockState()), stoneOre, below, true));
        assertEquals(deepOre, World.mcc$deepslateOre(levelReturning(Blocks.AIR.defaultBlockState()), stoneOre, below, true));

        // non-worldgen placement into air below y=0 keeps the stone ore
        assertEquals(stoneOre, World.mcc$deepslateOre(levelReturning(Blocks.AIR.defaultBlockState()), stoneOre, below, false));

        // deepslate variant block name wraps the ore name with block.legacyconnector.deepslate_ore
        assertTrue(twin.block().getName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                && "block.legacyconnector.deepslate_ore".equals(tc.getKey()));
    }

    /** A level of one chunk whose section below y=0 holds {@code ground}, and {@code host} where the ore goes. */
    private static LevelAccessor levelOn(BlockState host, BlockState... ground) {
        var biomes = new net.minecraft.core.MappedRegistry<net.minecraft.world.level.biome.Biome>(net.minecraft.core.registries.Registries.BIOME,
                com.mojang.serialization.Lifecycle.stable());
        net.minecraft.core.Registry.register(biomes, net.minecraft.world.level.biome.Biomes.PLAINS, new net.minecraft.world.level.biome.Biome.BiomeBuilder()
                .hasPrecipitation(false).temperature(0.5F).downfall(0.5F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY)
                .generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build());
        var chunk = new net.minecraft.world.level.chunk.ProtoChunk(new net.minecraft.world.level.ChunkPos(0, 0), net.minecraft.world.level.chunk.UpgradeData.EMPTY,
                net.minecraft.world.level.LevelHeightAccessor.create(-64, 384), biomes, null);
        for (int i = 0; i < ground.length; i++) chunk.getSection(chunk.getSectionIndex(-32)).setBlockState(i, 0, 0, ground[i], false);
        chunk.getSection(chunk.getSectionIndex(4)).setBlockState(0, 0, 0, Blocks.DEEPSLATE.defaultBlockState(), false); // above y=0: says nothing about the ground
        LevelAccessor plain = levelReturning(host);
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) ->
                method.getName().equals("getChunk") ? chunk : method.invoke(plain, args));
    }

    /** A dimension or a flat world of plain stone below y=0 keeps the ore's stone form; one with deepslate there gets the deepslate form everywhere. */
    @Test
    void belowZeroTheDeepslateFormNeedsDeepslateGround() {
        Block legacyOre = new CustomRenderOreBlock(true, true);
        LegacyBlockAdapter base = LegacyBlockAdapter.create(legacyOre);
        LegacyBlockAdapter twin = LegacyBlockAdapter.create(legacyOre);
        base.linkDeepVariant(twin);
        BlockState ore = base.stateForMeta(0), iron = Blocks.IRON_ORE.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        BlockState deepslate = Blocks.DEEPSLATE.defaultBlockState(), tuff = Blocks.TUFF.defaultBlockState();
        BlockPos below = new BlockPos(0, -32, 0);

        for (LevelAccessor none : new LevelAccessor[] {levelOn(stone), levelOn(stone, stone), levelOn(stone, stone, tuff)}) {
            assertEquals(ore, World.mcc$deepslateOre(none, ore, below, true));
            assertEquals(iron, World.mcc$deepslateOre(none, iron, below, true));
        }
        assertEquals(twin.stateForMeta(0), World.mcc$deepslateOre(levelOn(stone, stone, deepslate), ore, below, true));
        assertEquals(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), World.mcc$deepslateOre(levelOn(stone, stone, deepslate), iron, below, true));
    }

    @Test
    void vanillaOreSubstitutesIntoDeepslateAndTuffAndAlwaysBelowZeroInWorldgen() {
        BlockPos above = new BlockPos(0, 4, 0);
        BlockPos below = new BlockPos(0, -16, 0);
        assertEquals(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(),
                World.mcc$deepslateOre(levelReturning(Blocks.DEEPSLATE.defaultBlockState()), Blocks.IRON_ORE.defaultBlockState(), above, true));
        assertEquals(Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState(),
                World.mcc$deepslateOre(levelReturning(Blocks.TUFF.defaultBlockState()), Blocks.COPPER_ORE.defaultBlockState(), above, true));
        assertEquals(Blocks.IRON_ORE.defaultBlockState(),
                World.mcc$deepslateOre(levelReturning(Blocks.STONE.defaultBlockState()), Blocks.IRON_ORE.defaultBlockState(), above, true));
        assertEquals(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(),
                World.mcc$deepslateOre(levelReturning(Blocks.GRANITE.defaultBlockState()), Blocks.IRON_ORE.defaultBlockState(), below, true));
        assertEquals(Blocks.IRON_ORE.defaultBlockState(),
                World.mcc$deepslateOre(levelReturning(Blocks.AIR.defaultBlockState()), Blocks.IRON_ORE.defaultBlockState(), below, false));
    }
}
