package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.level.pathfinder.PathType;
import org.junit.jupiter.api.Test;

/** The old games' numbers for mobs. */
class LegacyMobRulesTest {
    @Test
    void theShoreIsPlainGround() {
        assertEquals(0.0F, LegacyMobRules.pathCost(PathType.WATER_BORDER, 8.0F, false, false));
        assertEquals(4.0F, LegacyMobRules.pathCost(PathType.WATER_BORDER, 4.0F, false, false), "a cost somebody set stays");
        assertEquals(8.0F, LegacyMobRules.pathCost(PathType.DANGER_FIRE, 8.0F, true, true));
    }

    @Test
    void waterWasFreeUpTo189() {
        assertEquals(0.0F, LegacyMobRules.pathCost(PathType.WATER, 8.0F, true, false));
        assertEquals(8.0F, LegacyMobRules.pathCost(PathType.WATER, 8.0F, false, false));
        assertEquals(-1.0F, LegacyMobRules.pathCost(PathType.WATER, -1.0F, true, false), "the mod has the mob avoid it");
        assertEquals(0.0F, LegacyMobRules.pathCost(PathType.WATER, -1.0F, true, true), "a swimmer in it finds its way out");
        assertEquals(32.0F, LegacyMobRules.pathCost(PathType.WATER, 32.0F, true, true));
    }

    @Test
    void theUndeadDrowned() {
        assertTrue(LegacyMobRules.drowns(false, false, true), "an undead mob, which the game lets breathe now");
        assertTrue(LegacyMobRules.drowns(false, true, false));
        assertEquals(false, LegacyMobRules.drowns(false, false, false), "a pack lets it breathe");
        assertEquals(false, LegacyMobRules.drowns(true, true, true), "the mod does");
    }

    @Test
    void armourTakesATwentyFifthPerPoint() {
        assertEquals(4.0F, LegacyMobRules.afterArmour(10.0F, 15), 1.0E-6F);
        assertEquals(0.0F, LegacyMobRules.afterArmour(10.0F, 40), 1.0E-6F);
        assertEquals(10.0F, LegacyMobRules.afterArmour(10.0F, -3), 1.0E-6F);
    }

    @Test
    void theNewAiPaddlesTwiceAsHard() {
        assertEquals(0.04F, LegacyMobRules.paddle(0.02F, true), 1.0E-6F);
        assertEquals(0.02F, LegacyMobRules.paddle(0.02F, false), 1.0E-6F);
    }

    /** The fluid types are not registered in a unit test. */
    @Test
    void theHostsAskForTheRules() throws Exception {
        for (String host : new String[] {"v1_7_10/entity/LegacyMobHost", "v1_12_2/entity/MobHost1122", "vb1_7_3/LegacyB173Animal"}) {
            String source = Files.readString(Path.of("src/main/java/org/kylebeep/legacyconnector", host + ".java"));
            for (String rule : new String[] {"LegacyMobRules.pathCost(", "int increaseAirSupply(int air)", "NeoForgeMod.LAVA_TYPE.value()"}) assertTrue(source.contains(rule), host + " " + rule);
        }
    }

    /** A zombie's blow at a player: 1.44 without the player's width up to 1.5.2, 2.04 with it since 1.6. */
    @Test
    void theTargetsWidthCountsSince16() {
        assertEquals(1.44, legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide.mcc$reach(0.6F, 0.6F, true), 1e-5);
        assertEquals(2.04, legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIAttackOnCollide.mcc$reach(0.6F, 0.6F, false), 1e-5);
    }

    /** The mod's own speeds of turning the head reach the game's look control, also from the game's idle look. */
    @Test
    void theModsHeadSpeedsAreAsked() throws Exception {
        String host = Files.readString(Path.of("src/main/java/org/kylebeep/legacyconnector/v1_12_2/entity/MobHost1122.java"));
        assertTrue(host.contains("public int getHeadRotSpeed()") && host.contains("return l.getHorizontalFaceSpeed();"));
        assertTrue(host.contains("public int getMaxHeadXRot()") && host.contains("return l.getVerticalFaceSpeed();"));
    }

    @Test
    void aWalkingMobTurnsThirtyDegreesATickUpTo189() throws Exception {
        assertEquals(30.0F, LegacyMobRules.walkingTurn(90.0F));
        assertEquals(10.0F, LegacyMobRules.walkingTurn(10.0F));
        for (String host : new String[] {"v1_7_10/entity/LegacyMobHost", "v1_12_2/entity/MobHost1122", "vb1_7_3/LegacyB173Animal"})
            assertTrue(java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/org/kylebeep/legacyconnector", host + ".java")).contains("LegacyMobRules.walkingTurn(most)"), host);
    }
}
