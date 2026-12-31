package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFurnace;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SwappedTiles;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/**
 * A mod's furnace under the names of the game's two (FastFurnace's shape: the game's block class with a tile entity of the mod's) runs in the world's
 * furnace: today that is one block for both names, and it holds the mod's tile entity.
 */
class SwappedFurnace1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(1, 64, 2);

    static class QuickTile extends TileEntityFurnace {
        int ticks;

        @Override
        public void update() {
            ticks++;
        }
    }

    static class QuickFurnace extends BlockFurnace {
        int broken;

        QuickFurnace(boolean lit, String name) {
            super(lit);
            setRegistryName("minecraft", name);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new QuickTile();
        }

        /** Drops nothing and does not pass the call on. */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            broken++;
        }
    }

    private static java.lang.reflect.Field type;
    private static Object before;
    private static Block furnace, litFurnace;
    private static QuickFurnace quick, quickLit;
    private static net.minecraft.world.level.block.Block modern;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        GameForTests.entities();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        modern = net.minecraft.world.level.block.Blocks.FURNACE;
        furnace = Blocks.FURNACE;
        litFurnace = Blocks.LIT_FURNACE;
        quick = new QuickFurnace(false, "furnace");
        quickLit = new QuickFurnace(true, "lit_furnace");
        assertTrue(VanillaSwap1122.adoptBlock(furnace, quick));
        assertTrue(VanillaSwap1122.adoptBlock(litFurnace, quickLit));
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, VanillaSwap1122.tileBlocks().toArray(new net.minecraft.world.level.block.Block[0])).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        if (type != null) type.set(null, before);
        VanillaSwap1122.forget(modern);
        org.kylebeep.legacyconnector.core.StaticFields.set(Blocks.class.getField("FURNACE"), furnace);
        org.kylebeep.legacyconnector.core.StaticFields.set(Blocks.class.getField("LIT_FURNACE"), litFurnace);
    }

    private static net.minecraft.world.level.block.state.BlockState state(boolean lit) {
        return modern.defaultBlockState().setValue(BlockStateProperties.LIT, lit);
    }

    @Test
    void eachNameRunsInItsStatesOfTheOneBlock() {
        assertSame(quick, VanillaSwap1122.swapOf(modern, state(false)).replacement());
        assertSame(quickLit, VanillaSwap1122.swapOf(modern, state(true)).replacement());
        assertSame(quick, StatesBridge1122.toLegacy(state(false)).getBlock());
        assertSame(quickLit, StatesBridge1122.toLegacy(state(true)).getBlock());
        assertEquals(state(true).getBlock(), StatesBridge1122.toModern(quickLit.getDefaultState()).getBlock());
        assertTrue(StatesBridge1122.toModern(quickLit.getDefaultState()).getValue(BlockStateProperties.LIT));
        // the game's furnace opens and empties its own block entity: here the old block's code does it
        assertTrue(VanillaSwap1122.swapOf(modern, state(false)).activated);
        assertTrue(VanillaSwap1122.swapOf(modern, state(false)).broken);
        assertNull(SwappedTiles.of(net.minecraft.world.level.block.Blocks.SMOKER.defaultBlockState()));
    }

    @Test
    void theVanillaBlockHoldsAndTicksTheModsTile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, state(false)), false);
        var host = assertInstanceOf(Legacy1122BlockEntity.class, level.getBlockEntity(AT));
        var tile = assertInstanceOf(QuickTile.class, host.legacy());
        assertSame(tile, WorldBridge1122.wrap((Level) level).getTileEntity(new BlockPos(1, 64, 2)));
        SwappedTiles.in(modern).ticker().tick(level, AT, state(false), host);
        assertEquals(1, tile.ticks);
        // it is lit: another block for the old game, whose furnace put its tile entity back
        host.setBlockState(state(true));
        assertSame(tile, host.legacy());
        assertTrue(SwappedTiles.of(state(true)).comparator(state(true)));
        assertEquals(0, SwappedTiles.of(state(true)).comparator(state(true), level, AT));
    }

    @Test
    void theGamesFurnaceDataGoOnInTheModsTile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, state(false)), false);
        var game = new FurnaceBlockEntity(AT, state(false));
        var tag = game.saveWithFullMetadata(level.registryAccess());
        // written as the furnace writes them: putting an ore in asks the level for its recipes
        var items = net.minecraft.core.NonNullList.withSize(3, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.IRON_ORE, 40));
        items.set(1, new ItemStack(Items.COAL, 7));
        net.minecraft.world.ContainerHelper.saveAllItems(tag, items, level.registryAccess());
        tag.putShort("BurnTime", (short) 300);
        tag.putString("CustomName", net.minecraft.network.chat.Component.Serializer.toJson(net.minecraft.network.chat.Component.literal("Forge One"), level.registryAccess()));
        var host = assertInstanceOf(Legacy1122BlockEntity.class, SwappedTiles.load(SwappedTiles.of(state(false)), AT, state(false), tag, level.registryAccess()));
        host.setLevel(level);
        var tile = assertInstanceOf(QuickTile.class, host.legacy());
        assertEquals(40, tile.getStackInSlot(0).getCount());
        assertSame(Items.IRON_ORE, Stacks1122.toModern(tile.getStackInSlot(0)).getItem());
        assertEquals(7, tile.getStackInSlot(1).getCount());
        assertTrue(tile.getStackInSlot(2).isEmpty());
        assertEquals(300, tile.getField(0));
        assertEquals("Forge One", tile.getName());

        // saved as the host's from then on: the game's own way of loading reads it
        // the test's type has no registry name, with which the game writes the id
        var saved = host.saveWithoutMetadata(level.registryAccess());
        saved.putString("id", String.valueOf(BlockEntityType.getKey(host.getType())));
        assertNull(SwappedTiles.load(SwappedTiles.of(state(false)), AT, state(false), saved, level.registryAccess()));
        var again = new Legacy1122BlockEntity(AT, state(false));
        again.loadWithComponents(saved, level.registryAccess());
        again.setLevel(level);
        assertEquals(40, ((QuickTile) again.legacy()).getStackInSlot(0).getCount());
    }

    @Test
    void theTileGoesWithItsBlockAlsoWhenTheModKeepsTheCall() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, state(false)), false);
        assertNotNull(level.getBlockEntity(AT));
        var swap = VanillaSwap1122.swapOf(modern, state(false));
        int broken = quick.broken;
        assertFalse(VanillaSwap1122.onRemove(swap, state(false), level, AT, state(true), () -> {}), "only lit");
        assertEquals(broken, quick.broken);
        var removed = new java.util.ArrayList<net.minecraft.core.BlockPos>();
        level.removedTiles = removed;
        assertTrue(VanillaSwap1122.onRemove(swap, state(false), level, AT, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), () -> {}));
        assertEquals(broken + 1, quick.broken);
        assertEquals(java.util.List.of(AT), removed);
    }
}
