package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code NetHandlerPlayClient.handleAnimation} (bytecode): kind 1 is {@code performHurtAnimation} of whatever entity has the id. */
class HurtPacket1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    /** A mod's vehicle that shakes when it is hit. */
    public static class Shaking extends EntityItem {
        static int shaken;

        public Shaking(World world) {
            super(world);
        }

        @Override
        public void performHurtAnimation() {
            shaken++;
        }
    }

    @Test
    void anEntityThatIsNotLivingShakes() throws ReflectiveOperationException {
        var host = HostedThing1710.in(Shaking.class, BlocksLevel.of(Map.of()), EntityType.ITEM);
        Shaking.shaken = 0;
        host.animateHurt(0);
        assertEquals(1, Shaking.shaken);
    }
}
