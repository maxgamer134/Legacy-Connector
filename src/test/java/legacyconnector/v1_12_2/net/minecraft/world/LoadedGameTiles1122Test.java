package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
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

/** {@code World.loadedTileEntityList} and {@code tickableTileEntities} held the game's chests and furnaces beside the mods' tile entities. */
class LoadedGameTiles1122Test {
    private static final BlockPos CHEST = new BlockPos(1, 64, 2), FURNACE = new BlockPos(3, 64, 2), LATER = new BlockPos(5, 64, 2);
    private final ChestBlockEntity chest = new ChestBlockEntity(CHEST, Blocks.CHEST.defaultBlockState());
    private final FurnaceBlockEntity furnace = new FurnaceBlockEntity(FURNACE, Blocks.FURNACE.defaultBlockState());
    private BlocksLevel level;
    private World world;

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
        world = new World(level) {};
    }

    private List<TileEntity> loaded() {
        return World.mcc$get$loadedTileEntityList(world);
    }

    private List<TileEntity> ticked() {
        return World.mcc$get$tickableTileEntities(world);
    }

    private static TileEntity one(List<TileEntity> list, Class<?> type) {
        return list.stream().filter(type::isInstance).findFirst().orElseThrow();
    }

    @Test
    void theGamesOwnAreListedAsTheWorldHandsThemOut() {
        assertEquals(2, loaded().size());
        TileEntity listed = one(loaded(), TileEntityChest.class);
        assertEquals(7, ((IInventory) listed).getStackInSlot(4).getCount());
        assertEquals(1, listed.getPos().getX());
        assertSame(world.getTileEntity(listed.getPos()), listed);
        assertEquals(2, ticked().size());
    }

    @Test
    void oneSetInTheSameTickIsThereAtOnce() {
        assertEquals(2, loaded().size());
        LoadedLand.put(level, new ChestBlockEntity(LATER, Blocks.CHEST.defaultBlockState()));
        assertEquals(3, loaded().size());
    }

    @Test
    void oneTakenOffTheListStaysInTheWorldAndTicks() {
        TileEntity listed = one(loaded(), TileEntityFurnace.class);
        loaded().remove(listed);
        LoadedLand.put(level, chest); // the lists are made again
        assertFalse(loaded().contains(listed));
        assertSame(furnace, level.getBlockEntity(FURNACE));
        assertTrue(ticked().contains(listed));
        assertTrue(StoppedTickers.allowed(furnace));
        loaded().add(listed);
        LoadedLand.put(level, chest);
        assertTrue(loaded().contains(listed));
    }

    @Test
    void oneTakenOffAWalkThroughTheListIsGone() {
        for (var it = loaded().iterator(); it.hasNext();) if (it.next() instanceof TileEntityChest) it.remove();
        LoadedLand.put(level, chest);
        assertEquals(1, loaded().size());
        loaded().removeIf(te -> true);
        LoadedLand.put(level, chest);
        assertTrue(loaded().isEmpty());
    }

    @Test
    void oneTakenOffTheTickedStandsStill() {
        TileEntity listed = one(ticked(), TileEntityFurnace.class);
        ticked().remove(listed);
        assertFalse(StoppedTickers.allowed(furnace), "the game ticks it on");
        assertFalse(ticked().contains(listed));
        assertTrue(loaded().contains(listed));
        StoppedTickers.placed(furnace); // no chunk of the game gives it a ticker here
        ticked().add(listed);
        assertTrue(ticked().contains(listed));
    }

    @Test
    void oneMarkedForRemovalLeavesBothLists() {
        TileEntity listed = one(loaded(), TileEntityChest.class);
        world.markTileEntityForRemoval(listed);
        assertTrue(loaded().contains(listed));
        world.mcc$dropMarked();
        assertFalse(loaded().contains(listed));
        assertFalse(ticked().contains(listed));
        assertSame(chest, level.getBlockEntity(CHEST));
        assertEquals(7, chest.getItem(4).getCount());
    }
}
