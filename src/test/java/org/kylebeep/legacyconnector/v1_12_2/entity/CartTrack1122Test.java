package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartEmpty;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's cart moving along a straight piece of track by 1.12.2's rules. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class CartTrack1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Roller extends EntityMinecartEmpty {
        public Roller(World world) {
            super(world);
        }

        /** The step itself is the game's collision; here it is only taken. */
        @Override
        public void moveMinecartOnRail(BlockPos pos) {
            setPosition(Entity.mcc$get$posX(this) + Entity.mcc$get$motionX(this), Entity.mcc$get$posY(this),
                    Entity.mcc$get$posZ(this) + Entity.mcc$get$motionZ(this));
        }

        void along(BlockPos pos) {
            moveAlongTrack(pos, Entity.mcc$get$world(this).getBlockState(pos));
        }
    }

    private static Roller rolled(BlockState rail) throws ReflectiveOperationException {
        var at = new net.minecraft.core.BlockPos(0, 64, 0);
        var level = BlocksLevel.of(Map.of(at, rail)).withWorldData().withServer();
        var cart = HostedMob1122.thing(Roller.class, level);
        cart.setPosition(0.5D, 64.0625D, 0.3D);
        Entity.mcc$set$motionX(cart, 0.4D);
        cart.along(new BlockPos(0, 64, 0));
        return cart;
    }

    /**
     * 1.12.2: the cart is put onto the middle of the track and moved, keeps 0.96 of its speed empty, a powered rail adds 0.06 and
     * an unpowered one first halves the speed.
     */
    @Test
    void theRailSteersSlowsAndPushes() throws Exception {
        var plain = rolled(Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        assertEquals(0.9D, Entity.mcc$get$posX(plain), 1.0E-6D);
        assertEquals(0.5D, Entity.mcc$get$posZ(plain), 1.0E-6D);
        assertEquals(0.4D * 0.96D, Entity.mcc$get$motionX(plain), 1.0E-6D);
        var golden = Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST);
        var powered = rolled(golden.setValue(PoweredRailBlock.POWERED, true));
        assertEquals(0.4D * 0.96D + 0.06D, Entity.mcc$get$motionX(powered), 1.0E-6D);
        var brake = rolled(golden.setValue(PoweredRailBlock.POWERED, false));
        assertEquals(0.2D * 0.96D, Entity.mcc$get$motionX(brake), 1.0E-6D);
        assertEquals(0.7D, Entity.mcc$get$posX(brake), 1.0E-6D);
    }
}
