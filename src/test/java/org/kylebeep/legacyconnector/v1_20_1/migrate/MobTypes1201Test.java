package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Vex;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The mob type and the breath a mod's mob inherited from the game's class it extends (1.13.2 to 1.20.1). */
class MobTypes1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LegacyMobType of(Class<? extends LivingEntity> mob) throws ReflectiveOperationException {
        return MobTypes1201.inherited(Allocated.of(mob));
    }

    /** A mod's mob with its own answer, and one without. */
    static class Ghost extends Vex implements LegacyMobTypeSource {
        Ghost() {
            super(null, null);
        }

        @Override public LegacyMobType getMobType() { return LegacyMobType.UNDEAD; }
    }

    @Test
    void theTypeIsThatOfTheGamesClass() throws Exception {
        assertSame(LegacyMobType.UNDEAD, of(Drowned.class));
        assertSame(LegacyMobType.UNDEAD, of(Stray.class));
        assertSame(LegacyMobType.UNDEAD, of(WitherBoss.class));
        assertSame(LegacyMobType.ARTHROPOD, of(CaveSpider.class));
        assertSame(LegacyMobType.ARTHROPOD, of(Bee.class));
        assertSame(LegacyMobType.ILLAGER, of(Pillager.class));
        assertSame(LegacyMobType.WATER, of(Squid.class));
        assertSame(LegacyMobType.WATER, of(ElderGuardian.class));
        assertSame(LegacyMobType.UNDEFINED, of(Cow.class));
        assertSame(LegacyMobType.UNDEFINED, of(Vex.class));
    }

    @Test
    void aMobsOwnAnswerCountsWhereTheGameAsksATag() throws Exception {
        Ghost ghost = Allocated.of(Ghost.class);
        assertTrue(MobTypes1201.is(ghost, LegacyMobType.UNDEAD));
        assertTrue(MobTypes1201.witherFriend(ghost));
        assertTrue(MobTypes1201.breathesUnderwater(ghost));
        assertFalse(MobTypes1201.is(ghost, LegacyMobType.ILLAGER));
        assertFalse(MobTypes1201.witherFriend(null));
    }

    @Test
    void aMobsOwnAnswerAboutItsBreathCountsBothWays() {
        assertTrue(MobTypes1201.breathes(false, false, true));
        assertFalse(MobTypes1201.breathes(true, true, false), "an undead mob that drowns");
        assertTrue(MobTypes1201.breathes(false, true, true));
        assertTrue(MobTypes1201.breathes(true, false, false), "another mod's hook");
        assertFalse(MobTypes1201.breathes(false, false, false));
    }

    @Test
    void theClassesThatBreathedUnderWater() throws Exception {
        assertTrue(MobTypes1201.breathingClass(Allocated.of(Turtle.class)));
        assertTrue(MobTypes1201.breathingClass(Allocated.of(Frog.class)));
        assertTrue(MobTypes1201.breathingClass(Allocated.of(Squid.class)));
        assertFalse(MobTypes1201.breathingClass(Allocated.of(Dolphin.class)));
        assertFalse(MobTypes1201.breathingClass(Allocated.of(Cow.class)));
    }
}
