package legacyconnector.v1_12_2.net.minecraft.entity.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's boat and falling block. */
class VehicleAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static final class Thing extends Entity {
        Thing() {
            super((World) null);
        }
    }

    private static <T extends Entity> T over(T legacy, net.minecraft.world.entity.Entity modern) throws ReflectiveOperationException {
        Allocated.set(legacy, Entity.class, "mcc$entity", modern);
        return legacy;
    }

    private static PrimedTnt tnt(BlocksLevel level) {
        return new PrimedTnt(EntityType.TNT, level);
    }

    /** 1.12.2 turns a rider to within 105 degrees of the bow, the previous yaw by as much. */
    @Test
    void aRiderCannotTurnFurtherThanTheBoatAllows() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var hull = tnt(level);
        var body = tnt(level);
        var boat = over(new EntityBoat((World) null), hull);
        var rider = over(new Thing(), body);
        hull.setYRot(10.0F);
        body.setYRot(180.0F);
        body.yRotO = 180.0F;
        boat.applyYawToEntity(rider);
        assertEquals(115.0F, body.getYRot(), 1.0E-4F);
        assertEquals(115.0F, body.yRotO, 1.0E-4F);
        body.setYRot(50.0F);
        boat.applyYawToEntity(rider);
        assertEquals(50.0F, body.getYRot(), 1.0E-4F);
    }

    /** 1.12.2: the mean slipperiness of the blocks under the boat; over nothing no number above 0. */
    @Test
    void theGlideIsTheMeanOfTheBlocksBelow() throws Exception {
        var level = BlocksLevel.of(Map.of(new BlockPos(0, 64, 0), net.minecraft.world.level.block.Blocks.ICE.defaultBlockState(),
                new BlockPos(1, 64, 0), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState())).withWorldData();
        var hull = tnt(level);
        var boat = over(new EntityBoat((World) null), hull);
        hull.setPos(1.0D, 65.0D, 0.5D);
        assertEquals((0.98F + 0.6F) / 2.0F, boat.getBoatGlide(), 1.0E-6F);
        hull.setPos(10.0D, 65.0D, 0.5D);
        assertFalse(boat.getBoatGlide() > 0.0F, "no block, no glide");
    }

    private static final class Rowing extends EntityBoat {
        boolean[] rows;

        private Rowing() {
            super((World) null);
        }

        @Override
        public boolean getPaddleState(int side) {
            return rows[side];
        }
    }

    /** 1.12.2: between the paddle's last step (an eighth of a half turn back) and its position, while it rows. */
    @Test
    void theRowingTimeLiesBetweenTwoStrokes() throws Exception {
        var boat = Allocated.of(Rowing.class);
        boat.rows = new boolean[] {true, false};
        boat.paddlePositions = new float[] {1.0F, 1.0F};
        assertEquals((float) (1.0D - 0.39269909262657166D * 0.75D), boat.getRowingTime(0, 0.25F), 1.0E-6F);
        assertEquals(1.0F, boat.getRowingTime(0, 1.0F), 1.0E-6F);
        assertEquals(0.0F, boat.getRowingTime(1, 0.25F));
    }

    /** 1.12.2's field fallTile: the state that falls, which mods read and replace by reflection. */
    @Test
    void theFallingStateIsReadAndReplaced() throws Exception {
        var modern = new FallingBlockEntity(EntityType.FALLING_BLOCK, BlocksLevel.of(Map.of()).withWorldData());
        var falling = over(new EntityFallingBlock((World) null), modern);
        EntityFallingBlock.mcc$set$fallTile(falling, Blocks.GOLD_BLOCK.getDefaultState());
        assertSame(net.minecraft.world.level.block.Blocks.GOLD_BLOCK, modern.getBlockState().getBlock());
        assertSame(Blocks.GOLD_BLOCK, EntityFallingBlock.mcc$get$fallTile(falling).getBlock());
    }
}
