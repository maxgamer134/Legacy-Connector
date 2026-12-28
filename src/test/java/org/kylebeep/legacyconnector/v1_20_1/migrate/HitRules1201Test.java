package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The reach of a legacy mod's mob and which of its projectiles can be hit back. */
class HitRules1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Blob extends Slime {
        int size;

        Blob() {
            super(null, null);
        }

        @Override public int getSize() { return size; }
    }

    private static <T extends LivingEntity> T at(Class<T> type, double x, float width) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        Allocated.set(mob, Entity.class, "position", new Vec3(x, 0, 0));
        Allocated.set(mob, Entity.class, "dimensions", EntityDimensions.scalable(width, 1));
        return mob;
    }

    @Test
    void theReachIsTwiceTheWidthFromTheMiddle() throws Exception {
        Mob wide = at(Cow.class, 0, 3);
        assertTrue(HitRules1201.reaches(wide, at(Cow.class, 6, 0.6F), true)); // 36 <= 36.6; 1.21.1's boxes end at 1.5 + 0.83 and begin at 5.7
        assertFalse(HitRules1201.reaches(wide, at(Cow.class, 6.1, 0.6F), true));
        Mob slim = at(Cow.class, 0, 0.5F);
        assertTrue(HitRules1201.reaches(slim, at(Cow.class, 1.2, 0.6F), false)); // 1.44 <= 1.6
        assertFalse(HitRules1201.reaches(slim, at(Cow.class, 1.3, 0.6F), false));
        assertNull(HitRules1201.withinReach(wide, slim)); // the game's own cow
    }

    @Test
    void slimesAndAxolotlsHadTheirOwn() throws Exception {
        Blob blob = at(Blob.class, 0, 2);
        blob.size = 4;
        assertTrue(HitRules1201.reaches(blob, at(Cow.class, 2.3, 0.6F), true));
        assertFalse(HitRules1201.reaches(blob, at(Cow.class, 2.5, 0.6F), true));
        Axolotl axolotl = at(Axolotl.class, 0, 0.75F);
        assertTrue(HitRules1201.reaches(axolotl, at(Cow.class, 1.6, 0.6F), true)); // 2.56 <= 2.7
        assertFalse(HitRules1201.reaches(axolotl, at(Cow.class, 1.7, 0.6F), true));
    }

    @Test
    void fireballsAreHitBackButForTheSmallOnes() throws Exception {
        assertTrue(HitRules1201.hittable(Allocated.of(LargeFireball.class)));
        assertFalse(HitRules1201.hittable(Allocated.of(SmallFireball.class)));
        assertFalse(HitRules1201.hittable(Allocated.of(Snowball.class)));
        assertFalse(HitRules1201.pickable(Allocated.of(LargeFireball.class))); // the game's own keeps its tag
    }
}
