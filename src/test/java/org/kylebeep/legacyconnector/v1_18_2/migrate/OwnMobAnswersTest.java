package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityAi1165;

/** A mod's mob with a reach or a way of eating of its own is asked for it, also through a variable of the game's type. */
class OwnMobAnswersTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The loader names the interface at a class that overrides the old method. */
    static class Far extends Cow implements org.kylebeep.legacyconnector.v1_20_1.migrate.AskedOverrides1201.MeleeRange {
        ItemStack eaten;

        Far() {
            super(null, null);
        }

        public double getMeleeAttackRangeSqr(LivingEntity target) {
            return WorldMembers1182.meleeAttackRangeSqrSuper(this, target) + 4.0; // super, as the loader writes it
        }

        protected void usePlayerItem(Player player, ItemStack stack) {
            eaten = stack;
        }
    }

    static class Farther extends Far {}

    private static <T extends LivingEntity> T wide(Class<T> type, float width) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        Allocated.set(mob, Entity.class, "dimensions", EntityDimensions.scalable(width, 1));
        return mob;
    }

    @Test
    void itsOwnReach() throws Exception {
        Cow target = wide(Cow.class, 0.5F);
        assertEquals(4.5, WorldMembers1182.meleeAttackRangeSqr(wide(Cow.class, 1), target));
        assertEquals(8.5, WorldMembers1182.meleeAttackRangeSqr(wide(Far.class, 1), target));
        assertEquals(8.5, WorldMembers1182.meleeAttackRangeSqr(wide(Farther.class, 1), target));
        assertEquals(2.5, WorldMembers1182.meleeAttackRangeSqr(wide(Axolotl.class, 1), target));
    }

    @Test
    void itsOwnWayOfEating() throws Exception {
        Far mob = Allocated.of(Farther.class);
        ItemStack wheat = new ItemStack(net.minecraft.world.item.Items.WHEAT, 3);
        EntityAi1165.usePlayerItem(mob, null, wheat);
        assertSame(wheat, mob.eaten);
        assertEquals(3, wheat.getCount());
    }
}
