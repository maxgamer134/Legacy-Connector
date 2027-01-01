package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.*;

import example.tiles.KindTiles.Kept;
import example.tiles.KindTiles.Research;
import example.tiles.KindTiles.Table;
import example.tiles.KindTiles.Totem;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's tile entity goes when its block's new state has one of another class or none (#721); it stays while the class is the same. */
class TileKindOfState1122Test {
    @BeforeAll static void start() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Tables extends Block {
        static final PropertyInteger KIND = PropertyInteger.create("kind", 0, 15);

        Tables() {
            super(Material.WOOD);
        }

        @Override public BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, KIND);
        }

        IBlockState of(int kind) {
            return getDefaultState().withProperty(KIND, kind);
        }

        @Override public boolean hasTileEntity(IBlockState state) {
            return state.getValue(KIND) < 10;
        }

        @Override public TileEntity createTileEntity(World world, IBlockState state) {
            return state.getValue(KIND) < 6 ? new Table() : new Research();
        }
    }

    @Test void onlyAnotherKindReplacesTheTile() {
        var t = new Tables();
        assertFalse(Legacy1122BlockEntity.replaces(new Table(), null, BlockPos.ORIGIN, t.of(0), t.of(3)));
        assertTrue(Legacy1122BlockEntity.replaces(new Table(), null, BlockPos.ORIGIN, t.of(0), t.of(7)));
        assertTrue(Legacy1122BlockEntity.replaces(new Research(), null, BlockPos.ORIGIN, t.of(7), t.of(12)));
        assertFalse(Legacy1122BlockEntity.replaces(new Kept(), null, BlockPos.ORIGIN, t.of(0), t.of(7)));
        assertTrue(Legacy1122BlockEntity.replaces(new Kept(), null, BlockPos.ORIGIN, t.of(0), new Tables().of(0)));
    }

    /** A world nothing is asked of. */
    private static World world() throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (World) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(World.class);
    }

    /** A tile whose constructor gives itself to a mod's scheduler, which asks its world at the next tick whether it still stands. */
    @Test void aTileMadeToBeComparedKnowsItsWorldAndPlace() throws ReflectiveOperationException {
        World world = world();
        var at = new BlockPos(4, 70, -9);
        var made = new java.util.ArrayList<TileEntity>();
        var fire = new Totems() {
            @Override public TileEntity createTileEntity(World w, IBlockState state) {
                var tile = super.createTileEntity(w, state);
                made.add(tile);
                return tile;
            }
        };
        assertFalse(Legacy1122BlockEntity.replaces(new Totem(1), world, at, fire.of(2), fire.of(3)));
        assertFalse(made.isEmpty());
        for (TileEntity tile : made) {
            assertSame(world, tile.getWorld());
            assertEquals(at, tile.getPos());
        }
    }

    @Test void aTileMadeWithOtherValuesIsAnotherKind() {
        var totems = new Totems();
        assertTrue(Legacy1122BlockEntity.replaces(new Totem(1), null, BlockPos.ORIGIN, totems.of(2), totems.of(4)), "carved into another totem");
        assertFalse(Legacy1122BlockEntity.replaces(new Totem(1), null, BlockPos.ORIGIN, totems.of(2), totems.of(3)), "turned: only its serial number would change");
    }

    /** The kind in the upper bits, a direction in the lowest. */
    private static class Totems extends Block {
        Totems() {
            super(Material.WOOD);
        }

        @Override public BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, Tables.KIND);
        }

        IBlockState of(int kind) {
            return getDefaultState().withProperty(Tables.KIND, kind);
        }

        @Override public boolean hasTileEntity(IBlockState state) {
            return true;
        }

        @Override public TileEntity createTileEntity(World world, IBlockState state) {
            return new Totem(state.getValue(Tables.KIND) / 2);
        }
    }

    @Test void forgesDefault() {
        var t = new Tables();
        assertTrue(new Table().shouldRefresh(null, BlockPos.ORIGIN, t.of(0), t.of(1)));
        assertFalse(new Table().shouldRefresh(null, BlockPos.ORIGIN, t.of(1), t.of(1)));
        var own = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest();
        assertFalse(own.shouldRefresh(null, BlockPos.ORIGIN, t.of(0), t.of(1)));
        assertTrue(own.shouldRefresh(null, BlockPos.ORIGIN, t.of(0), new Tables().of(0)));
    }
}
