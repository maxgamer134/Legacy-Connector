package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;

/** 1.20.1's {@code Entity.changeDimension(level)} called {@code changeDimension(level, forcer)} virtually: an override answering null kept the entity. */
class PortalOverride1201Test {
    /** The shape of a pet's override: it answers null. */
    public static class Stays {
        public int asked;

        public Entity changeDimension(ServerLevel level, ITeleporter teleporter) {
            asked++;
            return null;
        }
    }

    public static class Plain {}

    @Test
    void anOverrideThatAnswersNullKeepsTheTraveller() {
        Stays pet = new Stays();
        assertNull(PortalOverride1201.ask(pet, null, () -> null, () -> "moved"));
        assertEquals(1, pet.asked);
    }

    @Test
    void aTravellerWithoutOneTakesThePortal() {
        assertEquals("moved", PortalOverride1201.ask(new Plain(), null, () -> null, () -> "moved"));
    }
}
