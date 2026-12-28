package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Beta block replacements: ModLoader mods replaced a block by clearing {@code Block.blocksList[id]} and constructing their own on that id, or by
 * storing a block there. Mods load before the bridge registers anything, so the block that holds the id then is the one that becomes the modern
 * block; the replaced one is left out. A block constructed on a taken id threw, as in Beta.
 */
class BlockSwapB173Test {
    private static final int ID = 251;

    static class ModBlock extends Block {
        ModBlock(int id) {
            super(id, Material.STONE);
            mcc$owner = new Object();
        }
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        VanillaB173.init();
    }

    @AfterEach
    void freeTheId() {
        Block.BLOCKS[ID] = null;
    }

    @Test
    void aBlockConstructedOnAClearedIdRegistersInsteadOfTheBlockItReplaced() {
        ModBlock original = new ModBlock(ID);
        assertTrue(BridgeB173.holdsItsId(original));
        Block.BLOCKS[ID] = null; // the other mod clears the id
        ModBlock replacement = new ModBlock(ID);
        assertFalse(BridgeB173.holdsItsId(original));
        assertTrue(BridgeB173.holdsItsId(replacement));
    }

    @Test
    void aBlockStoredIntoTheTableRegistersInsteadOfTheBlockItReplaced() {
        ModBlock original = new ModBlock(ID);
        Block.BLOCKS[ID] = null;
        ModBlock replacement = new ModBlock(ID);
        Block.BLOCKS[ID] = original; // stored back by hand: the table decides
        assertTrue(BridgeB173.holdsItsId(original));
        assertFalse(BridgeB173.holdsItsId(replacement));
    }

    /** A mod's farmland as one Beta mod has it: dries by its own rule, is not trampled, drops dirt; it says nothing about clicks. */
    static class OwnFarmland extends ModBlock {
        int ticks;

        OwnFarmland() {
            super(60);
        }

        @Override
        public void onTick(legacyconnector.vb1_7_3.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
            ticks++;
        }

        @Override
        public void onSteppedOn(legacyconnector.vb1_7_3.net.minecraft.world.World world, int x, int y, int z, legacyconnector.vb1_7_3.net.minecraft.entity.Entity entity) {}

        @Override
        public int getDroppedItemId(int meta, java.util.Random random) {
            return 3;
        }
    }

    @Test
    void aReplacedVanillaBlockRunsTheHooksOfTheModsClass() {
        Block vanilla = Block.BLOCKS[60];
        try {
            var state = net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState();
            org.junit.jupiter.api.Assertions.assertNull(VanillaSwapB173.of(state));
            Block.BLOCKS[60] = null;
            new OwnFarmland();
            VanillaSwapB173.replaced(net.minecraft.world.level.block.Blocks.FARMLAND, Block.BLOCKS[60]);
            VanillaSwapB173 swap = VanillaSwapB173.of(state);
            org.junit.jupiter.api.Assertions.assertNotNull(swap);
            assertTrue(swap.stepped());
            assertFalse(swap.uses());
            org.junit.jupiter.api.Assertions.assertSame(swap, VanillaSwapB173.of(state.setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7)));
            org.junit.jupiter.api.Assertions.assertNull(VanillaSwapB173.of(net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()));
            var drops = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
            LegacyB173Block.dropsOf(Block.BLOCKS[60], 0, 1.0F, new java.util.Random(1), drops);
            org.junit.jupiter.api.Assertions.assertEquals(net.minecraft.world.item.Items.DIRT, drops.get(0).getItem());
        } finally {
            Block.BLOCKS[60] = vanilla;
            VanillaSwapB173.clear();
        }
    }

    /** Bedrock that can be dug and glows. */
    static class SoftBedrock extends ModBlock {
        SoftBedrock(float hardness, float resistance, float light) {
            super(7);
            setHardness(hardness);
            setResistance(resistance);
            setLuminance(light);
        }
    }

    @Test
    void aReplacedVanillaBlockTakesTheNumbersTheModSetOtherwise() {
        Block vanilla = Block.BLOCKS[7];
        int light = Block.BLOCKS_LIGHT_LUMINANCE[7];
        var bedrock = net.minecraft.world.level.block.Blocks.BEDROCK;
        var state = bedrock.defaultBlockState();
        float destroy = state.destroySpeed, resists = bedrock.getExplosionResistance();
        try {
            Block.BLOCKS[7] = null;
            org.junit.jupiter.api.Assertions.assertEquals("", VanillaSwapB173.replaced(bedrock, new SoftBedrock(-1.0F, 6000000.0F, 0)), "Beta's own numbers");
            Block.BLOCKS[7] = null;
            org.junit.jupiter.api.Assertions.assertEquals(" hardness 2.0 resistance 6.0 light 15", VanillaSwapB173.replaced(bedrock, new SoftBedrock(2.0F, 10.0F, 1.0F)));
            org.junit.jupiter.api.Assertions.assertEquals(2.0F, state.destroySpeed);
            org.junit.jupiter.api.Assertions.assertEquals(15, state.getLightEmission());
        } finally {
            state.destroySpeed = destroy;
            state.lightEmission = 0;
            bedrock.explosionResistance = resists;
            bedrock.properties().destroyTime = destroy;
            bedrock.properties().explosionResistance = resists;
            Block.BLOCKS[7] = vanilla;
            Block.BLOCKS_LIGHT_LUMINANCE[7] = light;
            VanillaSwapB173.clear();
        }
    }

    @Test
    void aBlockConstructedOnATakenIdThrowsAsInBeta() {
        new ModBlock(ID);
        assertThrows(IllegalArgumentException.class, () -> new ModBlock(ID));
    }
}
