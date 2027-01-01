package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.server.management.ServerConfigurationManager;
import legacyconnector.v1_7_10.net.minecraft.world.Teleporter;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Portals1710;

/** {@code transferEntityToWorld} moved the mod's very object into the other world; what the mod does with it afterwards happens there. */
class TransferredEntity1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Lift extends Teleporter {
        Entity placed;

        Lift(WorldServer world) {
            super(world);
        }

        @Override
        public void placeInPortal(Entity entity, double x, double y, double z, float yaw) {
            placed = entity;
            entity.setLocationAndAngles(8.5, 90.0, 9.5, 0.0F, 0.0F);
        }
    }

    @Test
    void theModsObjectIsTheOneInTheOtherWorld() throws Exception {
        var nether = BlocksLevel.of(Map.of()).withWorldData().withServer();
        var overworld = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(nether, Level.class, "dimension", Level.NETHER);
        var mob = HostedMob1710.in(Portals1710.Walker.class, nether);
        mob.setLocationAndAngles(0.5, 64.0, 0.5, 30.0F, 0.0F);
        var host = mob.mcc$entity;
        var target = (WorldServer) World.mcc$wrap(overworld);
        var lift = new Lift(target);
        new ServerConfigurationManager(null).transferEntityToWorld(mob, -1, (WorldServer) World.mcc$wrap(nether), target, lift);
        assertSame(mob, lift.placed, "the teleporter gets the mod's object");
        assertSame(host, mob.mcc$entity);
        assertFalse(host.isRemoved(), "the mod's object is alive");
        assertSame(overworld, host.level());
        assertSame(target, Entity.mcc$get$worldObj(mob));
        assertEquals(List.of(host), overworld.entities);
        assertEquals(90.0, host.getY(), 1.0E-6);
        mob.setDead(); // what many do next: they put a copy there themselves
        assertTrue(host.isRemoved());
        assertFalse(overworld.getAllEntities().iterator().hasNext(), "none is left over");
    }
}
