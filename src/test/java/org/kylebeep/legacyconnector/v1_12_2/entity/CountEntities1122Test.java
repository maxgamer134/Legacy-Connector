package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** World.countEntities asks each entity what it counts as, and leaves out the mobs that never despawn when it counts a class. */
class CountEntities1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class MyCow extends EntityCow {
        boolean stays;

        private MyCow() {
            super((World) null);
        }

        @Override
        public boolean isNoDespawnRequired() {
            return stays;
        }
    }

    /** A cow by class that says it is a monster. */
    static class MadCow extends MyCow {
        @Override
        public boolean isCreatureType(EnumCreatureType type, boolean forSpawnCount) {
            return type == EnumCreatureType.MONSTER;
        }
    }

    @Test
    void theEntityAnswers() throws ReflectiveOperationException {
        var all = List.of(Allocated.of(MyCow.class), Allocated.of(MadCow.class));
        assertEquals(1, World.mcc$count(all, EnumCreatureType.CREATURE, false));
        assertEquals(1, World.mcc$count(all, EnumCreatureType.MONSTER, true));
    }

    @Test
    void theOnesThatStayAreNotCounted() throws ReflectiveOperationException {
        var stays = Allocated.of(MyCow.class);
        stays.stays = true;
        assertEquals(1, World.mcc$count(List.of(Allocated.of(MyCow.class), stays), EntityCow.class));
    }

    /** A view of the layer's own over a mob the old game did not know. */
    static class LaterMob extends EntityCow {
        private LaterMob() {
            super((World) null);
        }
    }

    private static LaterMob later(net.minecraft.world.entity.EntityType<?> type, Class<? extends net.minecraft.world.entity.Entity> host) throws ReflectiveOperationException {
        var modern = Allocated.of(host);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "type", type);
        var view = Allocated.of(LaterMob.class);
        Allocated.set(view, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, "mcc$entity", modern);
        return view;
    }

    @Test
    void theCategoryAnswersForAMobWithoutAnOldClass() throws ReflectiveOperationException {
        var phantom = later(net.minecraft.world.entity.EntityType.PHANTOM, net.minecraft.world.entity.monster.Phantom.class);
        var hoglin = later(net.minecraft.world.entity.EntityType.HOGLIN, net.minecraft.world.entity.monster.hoglin.Hoglin.class);
        var cod = later(net.minecraft.world.entity.EntityType.COD, net.minecraft.world.entity.animal.fish.Cod.class);
        assertEquals(2, World.mcc$count(List.of(phantom, hoglin, cod), EnumCreatureType.MONSTER, false));
        assertEquals(0, World.mcc$count(List.of(phantom, hoglin, cod), EnumCreatureType.CREATURE, false), "the view's class says animal");
        assertEquals(1, World.mcc$count(List.of(phantom, hoglin, cod), EnumCreatureType.WATER_CREATURE, false));
    }
}
