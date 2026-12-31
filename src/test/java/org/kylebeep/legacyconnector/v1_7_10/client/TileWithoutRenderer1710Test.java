package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 listed a tile entity for drawing, and asked for its box, only when a renderer was bound to it (WorldRenderer). */
class TileWithoutRenderer1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Pipe extends TileEntity {
        static int asked;

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB getRenderBoundingBox() {
            asked++;
            return super.getRenderBoundingBox();
        }
    }

    @Test
    void aTileNothingDrawsIsNotAsked() throws Exception {
        var host = Allocated.of(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.class);
        Allocated.set(host, net.minecraft.world.level.block.entity.BlockEntity.class, "worldPosition", new BlockPos(3, 64, 5));
        Allocated.set(host, org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.class, "legacy", new Pipe());
        new LegacyBlockEntityRenderer().getRenderBoundingBox(host);
        assertEquals(0, Pipe.asked);
    }
}
