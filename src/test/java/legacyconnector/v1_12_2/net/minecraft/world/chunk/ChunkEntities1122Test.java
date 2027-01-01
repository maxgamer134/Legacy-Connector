package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Cavern1122;

/** 1.12.2's chunk looked through its own entity lists, and its sections begin at 0. */
class ChunkEntities1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Entity at(double x, double z) throws ReflectiveOperationException {
        var e = Allocated.of(EntityItem.class);
        Entity.mcc$set$posX(e, x);
        Entity.mcc$set$posZ(e, z);
        return e;
    }

    @Test
    void aChunkAnswersItsOwnEntitiesOnly() throws Exception {
        Entity here = at(17.5, -0.5), edge = at(31.9, -15.9), beside = at(32.1, -0.5), before = at(15.9, -0.5), south = at(17.5, 0.1);
        var world = new Cavern1122(1L) {
            @Override
            public List getEntitiesWithinAABB(Class type, AxisAlignedBB bb) {
                return List.of(here, edge, beside, before, south);
            }

            @Override
            public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB bb) {
                return List.of(here, edge, beside, before, south);
            }
        };
        var chunk = new Chunk(world, 1, -1);
        var box = new AxisAlignedBB(0, 0, -32, 64, 256, 32);
        var found = new ArrayList<Object>();
        chunk.getEntitiesWithinAABBForEntity(null, box, found, null);
        assertEquals(List.of(here, edge), found);
        found.clear();
        chunk.getEntitiesOfTypeWithinAABB(EntityItem.class, box, found, e -> e != edge);
        assertEquals(List.of(here), found);
    }

    private static class Owner extends EntityItem implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityMultiPart {
        Owner() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.world.World getWorld() {
            return null;
        }

        @Override
        public boolean attackEntityFromPart(legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart part, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
            return false;
        }
    }

    /** A dragon's wing is in the chunk of the dragon, and only while the box touches the dragon as well. */
    @Test
    void aPartIsFoundThroughItsOwner() throws Exception {
        var owner = Allocated.of(Owner.class);
        Entity.mcc$set$posX(owner, 20.5);
        Entity.mcc$set$posZ(owner, -8.5);
        var part = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart.class);
        Allocated.set(part, legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart.class, "parent", owner);
        Entity.mcc$set$posX(part, 33.5);
        Entity.mcc$set$posZ(part, -8.5);
        var world = new Cavern1122(1L) {
            @Override
            public List getEntitiesWithinAABBExcludingEntity(Entity except, AxisAlignedBB bb) {
                return List.of(part);
            }
        };
        var found = new ArrayList<Object>();
        new Chunk(world, 1, -1).getEntitiesWithinAABBForEntity(null, new AxisAlignedBB(20, -1, -9, 34, 1, -8), found, null);
        assertEquals(List.of(part), found);
        found.clear();
        new Chunk(world, 2, -1).getEntitiesWithinAABBForEntity(null, new AxisAlignedBB(20, -1, -9, 34, 1, -8), found, null);
        assertEquals(List.of(), found, "the chunk the part is in, not its owner");
        new Chunk(world, 1, -1).getEntitiesWithinAABBForEntity(null, new AxisAlignedBB(33, -1, -9, 34, 1, -8), found, null);
        assertEquals(List.of(), found, "a box that misses the owner");
    }

    @Test
    void landBelowZeroIsNoFilledSection() {
        var sections = new net.minecraft.world.level.chunk.LevelChunkSection[24];
        for (int i = 0; i < 24; i++) {
            sections[i] = new net.minecraft.world.level.chunk.LevelChunkSection(new net.minecraft.world.level.chunk.PalettedContainer<>(
                    net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                    net.minecraft.world.level.chunk.PalettedContainer.Strategy.SECTION_STATES), null);
        }
        var modern = new net.minecraft.world.level.chunk.ProtoChunk(new net.minecraft.world.level.ChunkPos(0, 0), net.minecraft.world.level.chunk.UpgradeData.EMPTY, sections,
                new net.minecraft.world.ticks.ProtoChunkTicks<>(), new net.minecraft.world.ticks.ProtoChunkTicks<>(),
                net.minecraft.world.level.LevelHeightAccessor.create(-64, 384), null, null);
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        sections[2].setBlockState(1, 4, 1, stone, false); // y -28
        assertEquals(0, Chunk.mcc$of(null, modern).getTopFilledSegment());
        sections[9].setBlockState(1, 4, 1, stone, false); // y 84
        assertEquals(80, Chunk.mcc$of(null, modern).getTopFilledSegment());
    }
}
