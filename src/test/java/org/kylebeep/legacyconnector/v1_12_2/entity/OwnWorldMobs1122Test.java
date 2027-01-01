package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityFireworkRocket;
import legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Carried1122;
import testmod1122.Cavern1122;
import testmod1122.OwnBody1122;

/** An entity in a world a mod made itself has no entity of the game behind it and does for itself what the original did. */
class OwnWorldMobs1122Test {
    private static final class Watched extends Cavern1122 {
        final List<String> log = new ArrayList<>();

        Watched() {
            super(1);
        }

        @Override
        public void setEntityState(Entity entity, byte state) {
            log.add("state " + state);
        }

        @Override
        public void spawnParticle(EnumParticleTypes type, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
            log.add(type.name());
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    /** {@code EntityLiving.spawnExplosionParticle}: the server tells its world, a client's world gets twenty clouds. */
    @Test
    void theCloudsOfASpawnedMobGoToItsWorld() throws Exception {
        var world = new Watched();
        var mob = new OwnBody1122.Follower(world);
        mob.spawnExplosionParticle();
        assertEquals(List.of("state 20"), world.log);

        var client = new Watched();
        org.kylebeep.legacyconnector.Allocated.set(client, World.class, "isRemote", true);
        new OwnBody1122.Follower(client).spawnExplosionParticle();
        assertEquals(java.util.Collections.nCopies(20, "EXPLOSION_NORMAL"), client.log);
    }

    /** {@code EntityFireworkRocket.onUpdate}: it rises, faster with each tick. */
    @Test
    void aRocketRisesThere() {
        for (var rocket : List.of(new EntityFireworkRocket(new Watched()), new Carried1122.Rocket(new Watched()))) {
            rocket.setPosition(0.5, 100, 0.5);
            Entity.mcc$set$motionY(rocket, 0.05);
            double before = Entity.mcc$get$posY(rocket), step = 0;
            for (int i = 0; i < 5; i++) {
                rocket.onUpdate();
                double now = Entity.mcc$get$posY(rocket);
                assertTrue(now - before > step, rocket.getClass().getSimpleName() + " tick " + i + ": " + before + " -> " + now);
                step = now - before;
                before = now;
            }
        }
    }
}
