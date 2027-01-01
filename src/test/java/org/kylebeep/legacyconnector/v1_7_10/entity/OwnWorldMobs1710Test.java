package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;

/** A mob in a world a 1.7.10 mod made itself has no mob of the game behind it. */
class OwnWorldMobs1710Test {
    public static class Watched extends GridWorld1710 {
        List<String> seen;

        @Override
        public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
            seen.add(name);
        }
    }

    public static class Mob extends EntityCreature {
        public Mob(World world) {
            super(world);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    /** {@code EntityLiving.spawnExplosionParticle} of 1.7.10: twenty clouds, whichever side the world is of. */
    @Test
    void theCloudsOfASpawnedMobGoToItsWorld() throws Exception {
        var world = Allocated.of(Watched.class);
        world.reset();
        world.seen = new ArrayList<>();
        new Mob(world).spawnExplosionParticle();
        assertEquals(Collections.nCopies(20, "explode"), world.seen);
    }
}
