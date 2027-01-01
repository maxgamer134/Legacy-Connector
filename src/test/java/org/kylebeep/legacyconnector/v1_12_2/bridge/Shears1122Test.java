package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemShears;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import testmod1122.Twigs1122;

/** Forge 1.12.2's shears asked by a mod's own for more than the block being broken. */
class Shears1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(3, 70, -5);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static final class View extends EntityPlayer {
        View(Player modern) {
            super(modern);
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    /** A mod's shears that take the block beside the broken one along, asking the game's shears for each. */
    public static class Wide extends ItemShears {
        @Override
        public boolean onBlockStartBreak(ItemStack stack, BlockPos pos, EntityPlayer player) {
            super.onBlockStartBreak(stack, pos.east(), player);
            return super.onBlockStartBreak(stack, pos, player);
        }
    }

    @Test
    void wideShearsTakeOneDropFromEachBlock() throws Exception {
        var hedge = new Twigs1122();
        hedge.setRegistryName(new ResourceLocation("shearstest", "hedge"));
        var modern = new Legacy1122PlainBlock(hedge, BlockBehaviour.Properties.of());
        hedge.mcc$modern = modern;
        var state = modern.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state, AT.east(), state)).withServer().writable();
        var user = new View(AServerPlayer.source(level));
        var tool = new ItemStack(Items.SHEARS);
        var shears = Allocated.of(Wide.class);
        var pos = new BlockPos(AT.getX(), AT.getY(), AT.getZ());

        assertTrue(shears.onBlockStartBreak(tool, pos, user), "the block is gone: the break ends");
        assertEquals(2, level.added.size());
        assertEquals(AT.east(), level.added.get(0).blockPosition());
        assertEquals(AT, level.added.get(1).blockPosition());
        for (var drop : level.added) assertEquals("2 minecraft:stick", ((ItemEntity) drop).getItem().toString());
        assertTrue(level.getBlockState(AT).isAir());
        assertTrue(level.getBlockState(AT.east()).isAir());
        assertEquals(2, tool.getItemDamage());

        assertFalse(shears.onBlockStartBreak(tool, pos, user), "nothing is left to shear");
        assertEquals(2, level.added.size());
    }

    private static net.minecraft.world.level.block.state.BlockState shorn(net.minecraft.world.level.block.state.BlockState plant) throws Exception {
        var level = BlocksLevel.of(Map.of(AT, plant)).withDrops(plant.getBlock(), net.minecraft.world.item.Items.STICK).writable();
        assertTrue(Allocated.of(ItemShears.class).onBlockStartBreak(new ItemStack(Items.SHEARS), new BlockPos(AT.getX(), AT.getY(), AT.getZ()),
                new View(AServerPlayer.source(level))), plant.toString());
        return level.getBlockState(AT);
    }

    @Test
    void whatIsShornUnderWaterLeavesTheWater() throws Exception {
        var water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState();
        var leaves = net.minecraft.world.level.block.Blocks.CHERRY_LEAVES.defaultBlockState();
        assertEquals(water, shorn(net.minecraft.world.level.block.Blocks.SEAGRASS.defaultBlockState()));
        assertEquals(water, shorn(leaves.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true)));
        assertTrue(shorn(leaves).isAir());
    }

    @Test
    void aModsOwnWaterPlantLeavesAir() throws Exception {
        var weed = new Twigs1122(legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER);
        weed.setRegistryName(new ResourceLocation("shearstest", "weed"));
        var modern = new Legacy1122PlainBlock(weed, BlockBehaviour.Properties.of());
        weed.mcc$modern = modern;
        var state = modern.defaultBlockState();
        state.initCache();
        assertTrue(state.getFluidState().isSource(), "it holds water while it stands");
        assertTrue(shorn(state).isAir());
    }
}
