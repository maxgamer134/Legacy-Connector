package org.kylebeep.legacyconnector.v1_10_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityDonkey;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Donkey;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Donkeys and mules were {@code EntityHorse} up to 1.10.2. */
class AnyHorse1102Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    /** Without a loaded game no entity can be constructed: the objects are made without their constructors. */
    private static <T> T make(Class<T> type) throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
    }

    private static final class ChestDonkey extends Donkey {
        private boolean chest;

        private ChestDonkey() {
            super(EntityType.DONKEY, null);
        }

        @Override
        public EntityType<?> getType() {
            return EntityType.DONKEY;
        }

        @Override
        public boolean hasChest() {
            return chest;
        }

        @Override
        public void setChest(boolean chested) {
            chest = chested;
        }

        @Override
        public boolean isTamed() {
            return true;
        }
    }

    @Test
    void aDonkeyIsAHorseWithAChest() throws Exception {
        ChestDonkey donkey = make(ChestDonkey.class);
        Entity view = make(EntityDonkey.class);
        view.mcc$entity = donkey;
        assertFalse(view instanceof EntityHorse, "1.12.2: a class of its own");
        assertTrue(EntityHorse.mcc$isAnyHorse(view));
        EntityHorse horse = assertInstanceOf(EntityHorse.class, EntityHorse.mcc$anyHorse(view));
        assertSame(horse, EntityHorse.mcc$anyHorse(view), "the same object each time");
        assertEquals(horse, view);
        assertEquals(view, horse);
        assertSame(HorseType.DONKEY, Redirects1102.horseType(horse));
        assertFalse(Redirects1102.isChested(horse));
        donkey.setChest(true);
        assertTrue(Redirects1102.isChested(horse));
        assertTrue(Redirects1102.isChested(view));
        Redirects1102.setChested(horse, false);
        assertFalse(donkey.hasChest());
        assertTrue(horse.isTame());
        assertEquals(0, horse.getHorseVariant());
    }

    @Test
    void otherAnimalsAreNot() throws Exception {
        Entity pig = make(EntityPig.class);
        assertFalse(EntityHorse.mcc$isAnyHorse(pig));
        assertSame(pig, EntityHorse.mcc$anyHorse(pig));
        assertFalse(EntityHorse.mcc$isAnyHorse(null));
    }
}
