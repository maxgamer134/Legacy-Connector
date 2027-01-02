package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyMobRules;

/** Without the new AI a 1.7.10 mob that names no speed walked on 0.1, not on the attribute's 0.7 (read in the server's applyEntityAttributes). */
class OldAiSpeed1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void aSaveWithTheHostsDefaultGetsTheTenthBack() {
        double tenth = LegacyMobRules.OLD_AI_SPEED;
        assertEquals(tenth, LegacyMobRules.loadedSpeed(tenth, 0.7, 0.7));
        assertEquals(0.3, LegacyMobRules.loadedSpeed(tenth, 0.3, 0.7), "a speed the mod gave later stays");
        assertEquals(0.7, LegacyMobRules.loadedSpeed(0.7, 0.7, 0.7), "a mob that was made with 0.7 keeps it");
    }

    private static double speed(EntityLivingBase mob) {
        return mob.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getBaseValue();
    }

    @Test
    void anOldAiMobWalksOnATenth() {
        assertEquals(0.1, speed(new EntityCreature((World) null) {}), 1e-6);
    }

    @Test
    void aNewAiMobKeepsTheAttributesOwnValue() {
        assertEquals(0.7, speed(new EntityCreature((World) null) {
            @Override
            public boolean isAIEnabled() {
                return true;
            }
        }), 1e-6);
    }
}
