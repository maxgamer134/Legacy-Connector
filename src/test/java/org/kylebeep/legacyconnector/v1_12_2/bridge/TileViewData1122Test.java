package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's own tile entities have their 1.12.2 ids, and what a mod keeps on one can be saved and read back (#133: AbyssalCraft's spirit altar). */
class TileViewData1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void gameTilesHaveTheirIds() {
        assertEquals("minecraft:chest", String.valueOf(TileEntity.getKey(TileEntityChest.class)));
        assertSame(TileEntityChest.class, TileEntityBridge1122.classOf("minecraft:chest"));
    }

    @Test
    void tileDataComesBack() {
        TileEntityChest chest = new TileEntityChest();
        chest.getTileData().setInteger("route", 7);
        NBTTagCompound saved = chest.mcc$saveAttached();
        TileEntityChest again = new TileEntityChest();
        again.mcc$loadAttached(saved);
        assertEquals(7, again.getTileData().getInteger("route"));
        assertEquals(true, new TileEntityChest().mcc$saveAttached().getKeySet().isEmpty());
    }

    @Test
    void theLastThingAModTakesOffAChestDoesNotComeBack() throws Exception {
        TileViewData1122.install();
        var level = BlocksLevel.of(Map.of()).withWorldData();
        BlockPos pos = new BlockPos(5, 64, 5);
        var chest = new ChestBlockEntity(pos, Blocks.CHEST.defaultBlockState());
        chest.setLevel(level);
        CompoundTag route = new CompoundTag(), forge = new CompoundTag();
        route.putInt("route", 7);
        forge.put("ForgeData", route);
        chest.getPersistentData().put("legacyconnector:tile_1122", forge);
        var view = TileViews1122.view(WorldBridge1122.wrap(level), chest);
        assertEquals(7, view.getTileData().getInteger("route"));
        TileViewData1122.save(chest);
        assertTrue(chest.getPersistentData().contains("legacyconnector:tile_1122"));
        view.getTileData().removeTag("route");
        TileViewData1122.save(chest);
        assertFalse(chest.getPersistentData().contains("legacyconnector:tile_1122"));
    }
}
