package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's {@code func_146066_aG}: a young animal drops nothing, a young monster does, and a mod's own answer counts. */
class YoungLoot1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Grown extends EntityAnimal {
        public Grown(World world) {
            super(world);
        }

        @Override public EntityAgeable createChild(EntityAgeable mate) { return null; }

        @Override public boolean isChild() { return false; }
    }

    public static class Calf extends Grown {
        public Calf(World world) {
            super(world);
        }

        @Override public boolean isChild() { return true; }
    }

    public static class RichCalf extends Calf {
        public RichCalf(World world) {
            super(world);
        }

        @Override public boolean func_146066_aG() { return true; }
    }

    public static class YoungMonster extends EntityMob {
        public YoungMonster(World world) {
            super(world);
        }

        @Override public boolean isChild() { return true; }
    }

    /** MineFactory Reloaded's breeder writes the number itself; the cow in the world has to be in love then (#766). */
    @Test
    void theLoveAModWritesIsTheVanillaAnimals() throws Exception {
        var cow = Allocated.of(net.minecraft.world.entity.animal.cow.Cow.class);
        var view = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityCow.class);
        view.mcc$entity = cow;
        EntityAnimal.mcc$set$inLove(view, 600);
        org.junit.jupiter.api.Assertions.assertEquals(600, cow.getInLoveTime());
        assertTrue(view.isInLove());
        org.junit.jupiter.api.Assertions.assertEquals(600, EntityAnimal.mcc$get$inLove(view));
        var own = HostedMob1710.of(Grown.class);
        EntityAnimal.mcc$set$inLove(own, 7);
        org.junit.jupiter.api.Assertions.assertEquals(7, EntityAnimal.mcc$get$inLove(own));
    }

    @Test
    void theEntityDecides() throws Exception {
        assertTrue(HostedMob1710.host(HostedMob1710.of(Grown.class)).shouldDropLoot());
        assertFalse(HostedMob1710.host(HostedMob1710.of(Calf.class)).shouldDropLoot());
        assertTrue(HostedMob1710.host(HostedMob1710.of(RichCalf.class)).shouldDropLoot());
        assertTrue(HostedMob1710.host(HostedMob1710.of(YoungMonster.class)).shouldDropLoot());
    }
}
