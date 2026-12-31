package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntitySign;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A tile entity a mod carries to another place (RedPower's frames, #310): the modern block there takes over what it holds. */
class CarriedTile1710Test {
    private static RegistryAccess registries;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static ChestBlockEntity chest(int x) {
        return new ChestBlockEntity(new BlockPos(x, 64, 0), Blocks.CHEST.defaultBlockState());
    }

    @Test
    void aCarriedChestKeepsItsContents() {
        ChestBlockEntity from = chest(0), to = chest(1);
        from.setItem(5, new ItemStack(Items.DIAMOND, 7));
        TileEntity carried = TileEntityBridge.viewOf(from);
        assertTrue(TileEntityBridge.fill(to, carried, registries));
        assertEquals(Items.DIAMOND, to.getItem(5).getItem());
        assertEquals(7, to.getItem(5).getCount());
        assertEquals(1, to.getBlockPos().getX());
        assertTrue(TileEntityBridge.fill(from, carried, registries), "back where it came from");
        assertEquals(7, from.getItem(5).getCount());
    }

    @Test
    void aContainerWithoutALegacyClassIsCarriedToo() {
        var from = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        var to = new BarrelBlockEntity(BlockPos.ZERO.above(), Blocks.BARREL.defaultBlockState());
        from.setItem(26, new ItemStack(Items.APPLE, 3));
        assertTrue(TileEntityBridge.fill(to, TileEntityBridge.viewOf(from), registries));
        assertEquals(3, to.getItem(26).getCount());
    }

    @Test
    void aTileAModMadeFillsTheBlock() {
        TileEntitySign own = new TileEntitySign();
        own.signText[1] = "To the mine";
        var to = new net.minecraft.world.level.block.entity.SignBlockEntity(BlockPos.ZERO, Blocks.OAK_SIGN.defaultBlockState());
        assertTrue(TileEntityBridge.fill(to, own, registries));
        assertEquals("To the mine", to.getFrontText().getMessage(1, false).getString());
    }

    @Test
    void anotherKindOfTileLeavesTheBlockAlone() {
        var hopper = new HopperBlockEntity(BlockPos.ZERO, Blocks.HOPPER.defaultBlockState());
        hopper.setItem(0, new ItemStack(Items.APPLE));
        ChestBlockEntity to = chest(3);
        to.setItem(0, new ItemStack(Items.STICK, 9));
        assertFalse(TileEntityBridge.fill(to, TileEntityBridge.viewOf(hopper), registries));
        assertFalse(TileEntityBridge.fill(to, new TileEntitySign(), registries));
        assertFalse(TileEntityBridge.fill(to, new TileEntityChest() {}, registries), "a mod's own class");
        assertEquals(9, to.getItem(0).getCount());
    }

    @Test
    void aViewReadEarlierDoesNotPutOldContentsBack() {
        ChestBlockEntity chest = chest(4);
        chest.setItem(0, new ItemStack(Items.APPLE, 2));
        TileEntityChest view = (TileEntityChest) TileEntityBridge.viewOf(chest);
        chest.setItem(0, ItemStack.EMPTY); // a player took it
        chest.setItem(1, new ItemStack(Items.STICK, 5)); // and put another thing in
        view.mcc$flush();
        assertTrue(chest.getItem(0).isEmpty());
        assertEquals(5, chest.getItem(1).getCount());
    }
}
