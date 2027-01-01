package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.net.minecraft.block.BlockContainer;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityDropper;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod asks the block itself for a tile entity to know how to draw it on the move (RedPower's frames, #889): every block that has one answers. */
class AnsweredTile1710Test {
    /** A mod's block that has a tile entity for some metadata only. */
    public static class Refuses extends BlockContainer {
        public Refuses() {
            super(Material.rock);
        }

        @Override
        public TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
            return null;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static legacyconnector.v1_7_10.net.minecraft.block.Block legacy(Block block) {
        return BlockBridge.legacyBlock(block.defaultBlockState());
    }

    private static Class<?> answer(Block block) {
        TileEntity made = legacy(block).createTileEntity(null, 0);
        return made == null ? null : made.getClass();
    }

    @Test
    void theGamesBlocksAnswerWithTheTileEntityTheyHad() {
        assertEquals(TileEntityChest.class, answer(Blocks.CHEST));
        assertEquals(TileEntityChest.class, answer(Blocks.TRAPPED_CHEST));
        assertEquals(TileEntityFurnace.class, answer(Blocks.FURNACE));
        assertEquals(TileEntityHopper.class, answer(Blocks.HOPPER));
        assertEquals(TileEntityDropper.class, answer(Blocks.DROPPER));
        var chest = legacy(Blocks.CHEST);
        assertNotSame(chest.createTileEntity(null, 0), chest.createTileEntity(null, 0), "a new one each time, as before");
    }

    @Test
    void aModernBlockWithABlockEntityAnswersToo() {
        assertNotNull(answer(Blocks.BARREL));
    }

    @Test
    void aBlockWithoutOneAnswersNothing() {
        assertNull(answer(Blocks.STONE));
        assertNull(answer(Blocks.MOVING_PISTON), "1.7.10's moving piston made none either");
        assertNull(new Refuses().createTileEntity(null, 0), "a mod's own block may refuse");
    }

    /** The layer's own questions (a place a populator writes to early, the list of stations) still learn that the block entity is the game's. */
    @Test
    void theLayerIsToldThatItIsNotTheRealOne() {
        assertNull(legacy(Blocks.CHEST).mcc$ownTile(null, 0));
        assertNull(legacy(Blocks.BARREL).mcc$ownTile(null, 0));
        assertNotNull(legacy(Blocks.ENDER_CHEST).mcc$ownTile(null, 0), "that shim has a factory of its own");
    }

    /** The plain answer for a modern block, should a mod put it there, changes nothing in the block entity that stands there. */
    @Test
    void theAnswerTakesNothingOutOfTheBlock() {
        var barrel = new BarrelBlockEntity(new BlockPos(0, 64, 0), Blocks.BARREL.defaultBlockState());
        barrel.setItem(3, new ItemStack(Items.APPLE, 5));
        TileEntity made = legacy(Blocks.BARREL).createTileEntity(null, 0);
        assertFalse(TileEntityBridge.fill(barrel, made, RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)));
        assertEquals(5, barrel.getItem(3).getCount());
    }
}
