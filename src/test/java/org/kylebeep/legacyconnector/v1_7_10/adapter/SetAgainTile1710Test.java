package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.Perf;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/** A tile entity that left the ticked list and is set into the world again ticks again, as 1.7.10's setTileEntity listed it again. */
class SetAgainTile1710Test {
    private static java.lang.reflect.Field type;
    private static Object before;

    @BeforeAll
    static void bootstrap() throws Exception {
        GameForTests.boot();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
    }

    @AfterAll
    static void putBack() throws Exception {
        type.set(null, before);
    }

    private static final class Machine extends TileEntity {
        int ticks;

        @Override
        public void updateEntity() {
            ticks++;
        }
    }

    @Test
    void setAgainItTicks() {
        assertTrue(Perf.STATIC_TILE_ENTITIES, "the dropped ticker is what this is about");
        var machine = new Machine();
        var host = new LegacyBlockEntity(new BlockPos(3, 64, 5), Blocks.STONE.defaultBlockState());
        host.replaceLegacy(machine);
        host.tick();
        assertEquals(1, machine.ticks);

        // what the loaded tile list does when a tile entity is taken out (a marked one at the end of the tick)
        machine.mcc$unlisted = true;
        machine.mcc$modTicked = false;
        host.mcc$tickingChanged();
        host.tick();
        assertEquals(1, machine.ticks);

        host.replaceLegacy(machine); // World.setTileEntity, through TileEntityBridge.setAt
        assertFalse(machine.mcc$unlisted);
        assertFalse(machine.isInvalid());
        assertFalse(host.legacyconnector$isStatic());
        host.tick();
        assertEquals(2, machine.ticks);
    }
}
