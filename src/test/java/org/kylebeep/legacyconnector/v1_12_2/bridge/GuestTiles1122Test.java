package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFurnace;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/** {@code World.setTileEntity} with a mod's own furnace on the game's furnace block: 1.12.2 took it, ticked it and saved it under its own id. */
class GuestTiles1122Test {
    private static final net.minecraft.core.BlockPos AT = new net.minecraft.core.BlockPos(1, 64, 2);

    public static class ModFurnace extends TileEntityFurnace {
        public int ticks, mark;

        @Override
        public void update() {
            ticks++;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            mark = tag.getInteger("Mark");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            tag.setInteger("Mark", mark);
            return super.writeToNBT(tag);
        }
    }

    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        GameRegistry.registerTileEntity(ModFurnace.class, "legacytest:guest_furnace");
        ((net.minecraft.core.MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        BlockEntityType<Legacy1122BlockEntity> host = BlockEntityType.Builder.of(Legacy1122BlockEntity::new).build(null);
        GuestTiles1122.letIn(host);
        type.set(null, host);
    }

    @AfterAll
    static void putBack() throws Exception {
        if (type != null) type.set(null, before);
    }

    private static BlockState furnace(boolean lit) {
        return Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, lit);
    }

    private static BlockPos at() {
        return new BlockPos(1, 64, 2);
    }

    private static ModFurnace put(BlocksLevel level) {
        World world = WorldBridge1122.wrap((Level) level);
        var tile = new ModFurnace();
        tile.mark = 9;
        tile.setInventorySlotContents(0, Stacks1122.fromModern(new ItemStack(Items.IRON_ORE, 5)));
        world.setTileEntity(at(), tile);
        return tile;
    }

    @Test
    void theModsTileStandsInTheGamesBlockAndIsRead() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        var tile = put(level);
        var host = assertInstanceOf(Legacy1122BlockEntity.class, level.getBlockEntity(AT));
        assertSame(tile, host.legacy());
        assertSame(tile, WorldBridge1122.wrap((Level) level).getTileEntity(at()));
        assertSame(tile, GuestTiles1122.in(furnace(false), level, AT));
        host.tick();
        assertEquals(1, tile.ticks);
        assertEquals(1, GuestTiles1122.signal(tile), "five of 64 in one of three slots");
    }

    @Test
    void itIsLitAndPutOutWithTheSameTile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        var tile = put(level);
        BlockFurnace.setState(true, WorldBridge1122.wrap((Level) level), at());
        assertTrue(level.getBlockState(AT).getValue(BlockStateProperties.LIT));
        ((Legacy1122BlockEntity) level.getBlockEntity(AT)).setBlockState(furnace(true));
        BlockFurnace.setState(false, WorldBridge1122.wrap((Level) level), at());
        assertSame(tile, ((Legacy1122BlockEntity) level.getBlockEntity(AT)).legacy());
        assertFalse(tile.isInvalid());
        assertEquals(5, tile.getStackInSlot(0).getCount());
    }

    public static class Burning extends TileEntityFurnace {}

    /** {@code TileEntityFurnace.update} puts the block out itself when the fire ends. */
    @Test
    void aFurnaceThatStopsBurningGoesDark() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(true)), false);
        var tile = new Burning();
        WorldBridge1122.wrap((Level) level).setTileEntity(at(), tile);
        tile.setField(0, 2);
        tile.update();
        assertTrue(level.getBlockState(AT).getValue(BlockStateProperties.LIT), "one tick left");
        tile.update();
        assertFalse(level.getBlockState(AT).getValue(BlockStateProperties.LIT));
        assertSame(tile, ((Legacy1122BlockEntity) level.getBlockEntity(AT)).legacy());
    }

    @Test
    void itComesBackFromTheSaveAsTheModsTile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        put(level);
        var saved = level.getBlockEntity(AT).saveWithoutMetadata(level.registryAccess());
        var again = new Legacy1122BlockEntity(AT, furnace(false));
        again.loadWithComponents(saved, level.registryAccess());
        again.setLevel(level);
        var tile = assertInstanceOf(ModFurnace.class, again.legacy());
        assertEquals(9, tile.mark);
        assertEquals(5, tile.getStackInSlot(0).getCount());
        assertSame(Items.IRON_ORE, Stacks1122.toModern(tile.getStackInSlot(0)).getItem());
    }

    /** The game's own class goes into the game's block entity as before, and a block without one takes none. */
    @Test
    void onlyAModsClassInABlockThatHasATile() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false);
        World world = WorldBridge1122.wrap((Level) level);
        assertFalse(GuestTiles1122.put(world, level, AT, new TileEntityFurnace()));
        assertInstanceOf(FurnaceBlockEntity.class, level.getBlockEntity(AT));
        var stone = BlocksLevel.withTiles(Map.of(AT, Blocks.STONE.defaultBlockState()), false);
        assertFalse(GuestTiles1122.put(WorldBridge1122.wrap((Level) stone), stone, AT, new ModFurnace()));
        assertNull(GuestTiles1122.in(furnace(false), level, AT), "the game's own is no guest");
    }

    @Test
    void theContentsFallOutWhenTheBlockGoes() throws Exception {
        var level = BlocksLevel.withTiles(Map.of(AT, furnace(false)), false).withWorldData();
        var tile = put(level);
        GuestTiles1122.broken(level, AT, tile);
        int ore = 0;
        for (var e : level.added) if (e instanceof net.minecraft.world.entity.item.ItemEntity item && item.getItem().is(Items.IRON_ORE)) ore += item.getItem().getCount();
        assertEquals(5, ore);
        TileEntity left = tile;
        assertTrue(((TileEntityFurnace) left).isEmpty());
    }
}
