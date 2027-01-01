package org.kylebeep.legacyconnector.v1_8_9.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_12_2.net.minecraft.client.particle.Particle;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A 1.8.9 particle handed to a method that takes an entity. */
class ParticleEntity189Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.living();
    }

    private static final class Steam extends Particle {
        Steam() {
            super(null, 1.5D, 64.25D, -3.5D);
            motionX = 0.25D;
        }

        double[] motion() {
            return new double[] {motionX, motionY, motionZ};
        }

        double[] place() {
            return new double[] {posX, posY, posZ};
        }
    }

    @Test
    void theCalleeSeesThePlaceOfTheParticle() {
        BlockPos at = new BlockPos(ParticleEntity189.of(new Steam()));
        assertEquals(new BlockPos(1, 64, -4), at);
    }

    @Test
    void whatTheCalleeSetsReachesTheParticle() {
        Steam steam = new Steam();
        Entity e = ParticleEntity189.of(steam);
        assertEquals(0.25D, Entity.mcc$get$motionX(e));
        Entity.mcc$set$motionY(e, 0.5D);
        e.setPosition(2.0D, 65.0D, 3.0D);
        ParticleEntity189.back(e);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new double[] {0.25D, 0.5D, 0.0D}, steam.motion());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new double[] {2.0D, 65.0D, 3.0D}, steam.place());
        assertEquals(65.0D, steam.getBoundingBox().minY);
        assertEquals(true, steam.isAlive());
        e.setDead();
        ParticleEntity189.back(e);
        assertFalse(steam.isAlive());
    }

    /** The callee may hold the particle too: what it changed there stays. */
    @Test
    void whatTheEntityDidNotChangeStaysTheParticles() {
        Steam steam = new Steam();
        Entity e = ParticleEntity189.of(steam);
        steam.setPosition(9.0D, 9.0D, 9.0D);
        Entity.mcc$set$motionZ(e, 1.0D);
        ParticleEntity189.back(e);
        org.junit.jupiter.api.Assertions.assertArrayEquals(new double[] {9.0D, 9.0D, 9.0D}, steam.place());
        assertEquals(1.0D, steam.motion()[2]);
    }

    @Test
    void noParticleIsNoEntity() {
        assertNull(ParticleEntity189.of(null));
        ParticleEntity189.back(null);
    }
}
