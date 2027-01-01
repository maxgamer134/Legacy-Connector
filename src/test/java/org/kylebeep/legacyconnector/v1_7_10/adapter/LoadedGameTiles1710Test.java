package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.LoadedLand;
import org.kylebeep.legacyconnector.core.StoppedTickers;

/** 1.7.10's {@code World.loadedTileEntityList} and {@code WorldServer.func_147486_a} had the game's chests and furnaces beside the mods' tile entities. */
class LoadedGameTiles1710Test {
    private static final BlockPos CHEST = new BlockPos(1, 64, 2), FURNACE = new BlockPos(3, 64, 2), LATER = new BlockPos(5, 64, 2);
    private final ChestBlockEntity chest = new ChestBlockEntity(CHEST, Blocks.CHEST.defaultBlockState());
    private final FurnaceBlockEntity furnace = new FurnaceBlockEntity(FURNACE, Blocks.FURNACE.defaultBlockState());
    private BlocksLevel level;
    private World world;
    private List<?> list;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void land() throws Exception {
        level = BlocksLevel.of(Map.of(CHEST, Blocks.CHEST.defaultBlockState(), FURNACE, Blocks.FURNACE.defaultBlockState(), LATER, Blocks.CHEST.defaultBlockState())).withServer();
        chest.setItem(4, new ItemStack(Items.DIAMOND, 7));
        LoadedLand.of(level, chest, furnace);
        world = World.mcc$wrap(level);
        list = World.mcc$get$loadedTileEntityList(world);
    }

    private TileEntity one(Class<?> type) {
        return (TileEntity) list.stream().filter(type::isInstance).findFirst().orElseThrow();
    }

    @Test
    void theGamesOwnAreListedAsTheWorldHandsThemOut() {
        assertEquals(2, list.size());
        TileEntity listed = one(TileEntityChest.class);
        assertEquals(7, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(((IInventory) listed).getStackInSlot(4)));
        assertEquals(1, listed.xCoord);
        assertSame(world.getTileEntity(1, 64, 2), listed);
        assertTrue(list.contains(listed));
    }

    @Test
    void aListAModKeepsShowsALaterOneAtOnce() {
        assertEquals(2, list.size());
        LoadedLand.put(level, new ChestBlockEntity(LATER, Blocks.CHEST.defaultBlockState()));
        assertEquals(3, list.size());
    }

    @Test
    void oneTakenOffTheListStandsStillInItsChunk() {
        TileEntity listed = one(TileEntityFurnace.class);
        assertTrue(list.remove(listed));
        assertFalse(list.contains(listed));
        assertEquals(1, list.size());
        assertFalse(StoppedTickers.allowed(furnace), "the game ticks it on");
        assertSame(furnace, level.getBlockEntity(FURNACE));
        StoppedTickers.placed(furnace); // no chunk of the game gives it a ticker here
        world.addTileEntity(listed);
        assertTrue(list.contains(listed));
        assertEquals(2, list.size());
    }

    @Test
    void oneMarkedForRemovalLeavesTheList() {
        TileEntity listed = one(TileEntityChest.class);
        world.markTileEntityForRemoval(listed);
        assertEquals(2, list.size());
        world.mcc$dropMarked();
        assertEquals(1, list.size());
        assertSame(chest, level.getBlockEntity(CHEST));
        assertEquals(7, chest.getItem(4).getCount());
    }

    @Test
    void aBoxHasThoseInside() {
        assertEquals(1, LegacyBlockEntity.mcc$inBox(level, 0, 0, 0, 2, 255, 15).size());
        assertEquals(2, LegacyBlockEntity.mcc$inBox(level, 1, 64, 2, 3, 64, 2).size());
        assertEquals(0, LegacyBlockEntity.mcc$inBox(level, 0, 65, 0, 15, 255, 15).size());
        assertEquals(2, LegacyBlockEntity.mcc$inBox(level, -100000, 0, -100000, 100000, 255, 100000).size());
    }
}
