package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.ITickable;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** {@code World.markTileEntityForRemoval}: the tile entity stays in its chunk, but no list of the world has it until it is set again. */
class MarkedTiles1122Test {
    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private static final class Machine extends TileEntity implements ITickable {
        int ticks;
        int unloads;

        @Override
        public void update() {
            ticks++;
        }

        @Override
        public void onChunkUnload() {
            unloads++;
        }
    }

    private static final BlockPos AT = new BlockPos(3, 64, 5);

    private final Machine machine = new Machine();
    private Legacy1122BlockEntity host;
    private World world;

    private void place() throws ReflectiveOperationException {
        host = new Legacy1122BlockEntity(AT, Blocks.STONE.defaultBlockState());
        host.mcc$setLegacy(machine);
        var level = BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState())).withServer().withWorldData().writable();
        level.tiles = new HashMap<>(Map.of(AT, host));
        level.writes = true; // the level answers with its tiles
        world = WorldBridge1122.wrap(level);
    }

    private void markAndDrop() {
        host.tick();
        assertEquals(1, machine.ticks);
        world.markTileEntityForRemoval(machine);
        assertEquals(0, machine.unloads);
        assertFalse(machine.mcc$unlisted, "it leaves after the tick");
        world.updateEntities();
        assertEquals(1, machine.unloads);
        assertTrue(machine.mcc$unlisted);
        assertFalse(machine.isInvalid());
        world.updateEntities();
        assertEquals(1, machine.unloads);
        host.tick();
        assertEquals(1, machine.ticks);
    }

    @Test
    void setAgainItIsListedAndTicks() throws ReflectiveOperationException {
        place();
        markAndDrop();
        world.setTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 64, 5), machine);
        assertSame(machine, host.mcc$legacyIfPresent());
        assertFalse(machine.mcc$unlisted);
        host.tick();
        assertEquals(2, machine.ticks);
    }

    @Test
    void addedAgainToo() throws ReflectiveOperationException {
        place();
        markAndDrop();
        assertTrue(world.addTileEntity(machine));
        assertFalse(machine.mcc$unlisted);
        host.tick();
        assertEquals(2, machine.ticks);
    }
}
