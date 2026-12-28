package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.EmptyBlocks;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.12.2's snapshot of a block: what restore() asks first, how it is saved, and the event of several blocks placed by no player. */
class BlockSnapshot1122Test {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos OLD = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(AT);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlocksLevel stone() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState())).withServer().writable();
    }

    @Test
    void anotherBlockIsOnlyReplacedByForce() throws ReflectiveOperationException {
        var level = stone();
        var snapshot = BlockSnapshot.getBlockSnapshot(WorldBridge1122.wrap(level), OLD);
        assertTrue(snapshot.restore(), "nothing changed");
        level.put(AT, Blocks.GOLD_BLOCK.defaultBlockState());
        assertFalse(snapshot.restore());
        assertTrue(level.getBlockState(AT).is(Blocks.GOLD_BLOCK));
        assertTrue(snapshot.restore(true, false));
        assertTrue(level.getBlockState(AT).is(Blocks.STONE));
    }

    @Test
    void aRejectedWriteDoesNotTouchTheDestinationTile() {
        var access = (net.minecraft.world.level.LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "setBlock" -> false;
                    case "getBlockState" -> Blocks.GOLD_BLOCK.defaultBlockState();
                    case "getBlockEntity" -> throw new AssertionError("must not restore into the wrong block");
                    default -> null;
                });
        var land = new legacyconnector.v1_12_2.net.minecraft.world.World(EmptyBlocks.level()) {
            @Override
            public net.minecraft.world.level.LevelAccessor mcc$access() {
                return access;
            }
        };
        var state = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
        var snapshot = new BlockSnapshot(land, OLD, state, new NBTTagCompound());
        assertFalse(snapshot.restore(true));
    }

    @Test
    void itIsSavedAndReadAgain() throws ReflectiveOperationException {
        var snapshot = BlockSnapshot.getBlockSnapshot(WorldBridge1122.wrap(stone()), OLD);
        var tag = new NBTTagCompound();
        snapshot.writeToNBT(tag);
        var read = BlockSnapshot.readFromNBT(tag);
        assertEquals("minecraft:stone", read.getRegistryName().toString());
        assertSame(snapshot.getReplacedBlock().getBlock(), read.getReplacedBlock().getBlock());
        assertEquals(snapshot, read);
        assertEquals(snapshot.hashCode(), read.hashCode());
        assertNull(read.getTileEntity(), "it had none");
    }

    /** An event's snapshot stands for the modern one, whose own restore answers false when nothing changed. */
    @Test
    void anEventsSnapshotIsRestoredWhereItStillStands() throws ReflectiveOperationException {
        var level = stone();
        var snapshot = BlockSnapshot.mcc$of(net.neoforged.neoforge.common.util.BlockSnapshot.create(net.minecraft.world.level.Level.OVERWORLD, level, AT));
        assertTrue(snapshot.restore());
        level.put(AT, Blocks.GOLD_BLOCK.defaultBlockState());
        assertFalse(snapshot.restore());
        assertTrue(snapshot.restore(true));
        assertTrue(level.getBlockState(AT).is(Blocks.STONE));
    }

    /** The data of a mod's tile entity is the mod's own, not that of the block entity the layer keeps it in. */
    @Test
    void aModsTileEntityComesBackFromAnEventsSnapshot() throws ReflectiveOperationException {
        TileEntityBridge1122.registerClass(testmod1122.MoreOverrides1122.Machine.class, "snapshots:machine");
        var own = new net.minecraft.nbt.CompoundTag();
        own.putString("id", "snapshots:machine");
        own.putInt("side", 4);
        var full = new net.minecraft.nbt.CompoundTag();
        full.putString("id", "legacyconnector:legacy_tile_1_12_2");
        full.put("legacy", own);
        var modern = net.neoforged.neoforge.common.util.BlockSnapshot.create(net.minecraft.world.level.Level.OVERWORLD, stone(), AT);
        org.kylebeep.legacyconnector.Allocated.set(modern, net.neoforged.neoforge.common.util.BlockSnapshot.class, "nbt", full);
        var snapshot = BlockSnapshot.mcc$of(modern);
        assertEquals("snapshots:machine", snapshot.getNbt().getString("id"));
        assertEquals(EnumFacing.WEST, assertInstanceOf(testmod1122.MoreOverrides1122.Machine.class, snapshot.getTileEntity()).side);
    }

    /** Restored where the block still stands: the mod's data goes back to the block entity in the world. */
    @Test
    void aModsTileEntityGetsItsDataBackInTheWorld() throws ReflectiveOperationException {
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        var type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        Object before = type.get(null);
        type.set(null, net.minecraft.world.level.block.entity.BlockEntityType.Builder
                .of(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity::new, Blocks.STONE).build(null));
        try {
            var level = stone();
            var host = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity(AT, Blocks.STONE.defaultBlockState());
            host.mcc$setLegacy(new testmod1122.MoreOverrides1122.Machine());
            level.writes = true;
            level.tiles.put(AT, host);
            var own = new net.minecraft.nbt.CompoundTag();
            own.putString("id", "snapshots:machine");
            own.putInt("side", 4);
            for (String axis : new String[] {"x", "y", "z"}) own.putInt(axis, 200); // saved with the place the snapshot was taken at, restored elsewhere
            var full = new net.minecraft.nbt.CompoundTag();
            full.put("legacy", own);
            var modern = net.neoforged.neoforge.common.util.BlockSnapshot.create(net.minecraft.world.level.Level.OVERWORLD, stone(), AT);
            org.kylebeep.legacyconnector.Allocated.set(modern, net.neoforged.neoforge.common.util.BlockSnapshot.class, "nbt", full);
            assertTrue(BlockSnapshot.mcc$of(modern).restoreToLocation(WorldBridge1122.wrap(level), OLD, false, true));
            var kept = host.saveWithoutMetadata(level.registryAccess()).getCompoundOrEmpty("legacy");
            assertEquals(4, kept.getIntOr("side", 0));
            assertEquals(java.util.List.of(AT.getX(), AT.getY(), AT.getZ()), java.util.List.of(kept.getIntOr("x", 0), kept.getIntOr("y", 0), kept.getIntOr("z", 0)));
        } finally {
            type.set(null, before);
        }
    }

    public static class Listener {
        BlockEvent.EntityPlaceEvent heard;

        @SubscribeEvent
        public void placed(BlockEvent.EntityPlaceEvent event) {
            heard = event;
            event.setCanceled(true);
        }
    }

    @Test
    void severalBlocksPlacedByNoPlayer() throws ReflectiveOperationException {
        var level = stone();
        var world = WorldBridge1122.wrap(level);
        var parts = List.of(BlockSnapshot.getBlockSnapshot(world, OLD), BlockSnapshot.getBlockSnapshot(world, OLD.up()));
        var event = new BlockEvent.EntityMultiPlaceEvent(parts, world.getBlockState(OLD.offset(EnumFacing.DOWN)), null);
        assertEquals(parts, event.getReplacedBlockSnapshots());
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertTrue(MinecraftForge.EVENT_BUS.post(event));
            assertSame(event, listener.heard, "a listener of the single placement hears it");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    /** With only a generation accessor, the legacy handlers hear the event without touching the live level. */
    @Test
    void aPlacementInAGenerationRegionIsPostedWithoutAccessingTheLiveLevel() {
        var land = new legacyconnector.v1_12_2.net.minecraft.world.World(EmptyBlocks.level()) {
            @Override
            public net.minecraft.world.level.Level mcc$level() {
                throw new AssertionError("placement hooks must not reach the live level during generation");
            }

            @Override
            public legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState getBlockState(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
                return legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
            }
        };
        var state = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE.getDefaultState();
        var one = new BlockSnapshot(land, OLD, state);
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var several = ForgeEventFactory.onMultiBlockPlace(null, List.of(one, new BlockSnapshot(land, OLD.up(), state)), EnumFacing.UP);
            assertSame(several, listener.heard);
            assertTrue(several.isCanceled());
            var single = ForgeEventFactory.onBlockPlace(null, one, EnumFacing.UP);
            assertSame(single, listener.heard);
            assertTrue(single.isCanceled());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void theAnswersOfTheHooks() {
        assertFalse(ForgeEventFactory.canEntityUpdate(null), "nobody asked for it");
        assertEquals(3.0F, ForgeEventFactory.onLivingHeal(null, 3.0F));
        assertFalse(ForgeEventFactory.onPlayerSpawnSet(null, OLD, true));
    }
}
