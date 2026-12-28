package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import testmod1710.Saved1710;

/** A mod's mob that extends one of the game's, saved with its chunk and loaded again: what the game's class kept is back. */
class HostedSave1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class Host extends LegacyMobHost implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        Host(Level level) {
            super((EntityType) EntityType.ZOMBIE, level, null);
        }

        /** Gives the mob's type its size through a mixin, which a unit test has not. */
        @Override
        public void mcc$setSize(float width, float height) {}

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static <T extends Entity> T mob(Class<T> type) throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        var host = new Host(level);
        var legacy = LegacyHosts.construct(type, host, level);
        assertNotNull(legacy, "constructed");
        Allocated.set(host, LegacyMobHost.class, "legacy", legacy);
        EntityBridge.bind(legacy, host);
        assertTrue(legacy.mcc$hosted());
        return type.cast(legacy);
    }

    private static CompoundTag save(Entity mob) {
        var tag = new CompoundTag();
        tag.putShort("Air", (short) 300); // the part Entity.saveWithoutId writes
        ((LegacyMobHost) mob.mcc$entity).addAdditionalSaveData(tag);
        return tag;
    }

    private static <T extends Entity> T load(Class<T> type, CompoundTag tag) throws ReflectiveOperationException {
        T mob = mob(type);
        ((LegacyMobHost) mob.mcc$entity).readAdditionalSaveData(tag);
        return mob;
    }

    @Test
    void aSheepKeepsItsFleece() throws ReflectiveOperationException {
        var sheep = mob(Saved1710.Sheep.class);
        sheep.setFleeceColor(11);
        sheep.setSheared(true);
        var tag = save(sheep);
        assertEquals(11, tag.getByteOr("Color", (byte) 0));
        tag.putInt("InLove", 600); // fed: the method for it also tells the players near by
        var back = load(Saved1710.Sheep.class, tag);
        assertEquals(11, back.getFleeceColor());
        assertTrue(back.getSheared());
        assertTrue(back.isInLove());
        assertEquals(600, save(back).getIntOr("InLove", 0));
    }

    @Test
    void aSaveFromBeforeKeepsWhatTheConstructorChose() throws ReflectiveOperationException {
        var tag = save(mob(Saved1710.Sheep.class));
        tag.remove("Color");
        tag.remove("Sheared");
        var sheep = mob(Saved1710.Sheep.class);
        sheep.setFleeceColor(5);
        ((LegacyMobHost) sheep.mcc$entity).readAdditionalSaveData(tag);
        assertEquals(5, sheep.getFleeceColor());
    }

    @Test
    void aWolfKeepsItsCollarAndAnger() throws ReflectiveOperationException {
        var wolf = mob(Saved1710.Wolf.class);
        wolf.setTamed(true);
        wolf.setSitting(true);
        wolf.setAngry(true);
        wolf.setCollarColor(9);
        wolf.func_152115_b("00000000-0000-0001-0000-000000000002");
        var back = load(Saved1710.Wolf.class, save(wolf));
        assertTrue(back.isTamed());
        assertTrue(back.isSitting());
        assertTrue(back.isAngry());
        assertEquals(9, back.getCollarColor());
    }

    @Test
    void aPigKeepsItsSaddle() throws ReflectiveOperationException {
        var pig = mob(Saved1710.Pig.class);
        assertFalse(load(Saved1710.Pig.class, save(pig)).getSaddled());
        pig.setSaddled(true);
        assertTrue(load(Saved1710.Pig.class, save(pig)).getSaddled());
    }

    @Test
    void aVillagerKeepsItsProfession() throws ReflectiveOperationException {
        var villager = mob(Saved1710.Villager.class);
        villager.setProfession(3);
        assertEquals(3, villager.getProfession());
        assertEquals(3, load(Saved1710.Villager.class, save(villager)).getProfession());
    }

    @Test
    void aZombieKeepsWhatItIs() throws ReflectiveOperationException {
        var zombie = mob(Saved1710.Zombie.class);
        var plain = load(Saved1710.Zombie.class, save(zombie));
        assertFalse(plain.isChild());
        assertFalse(plain.isVillager());
        assertFalse(plain.isConverting());
        zombie.setChild(true);
        zombie.setVillager(true);
        zombie.func_146070_a(true);
        var tag = save(zombie);
        assertEquals(-1, tag.getIntOr("ConversionTime", 0));
        var back = load(Saved1710.Zombie.class, tag);
        assertTrue(back.isChild());
        assertTrue(back.isVillager());
        assertTrue(save(back).getBooleanOr("CanBreakDoors", false));
    }

    @Test
    void aPigZombieKeepsItsAnger() throws ReflectiveOperationException {
        var pigman = mob(Saved1710.PigZombie.class);
        pigman.becomeAngryAt(null);
        short anger = save(pigman).getShortOr("Anger", (short) 0);
        assertTrue(anger >= 400 && anger < 800);
        assertEquals(anger, save(load(Saved1710.PigZombie.class, save(pigman))).getShortOr("Anger", (short) 0));
    }

    @Test
    void anEndermanKeepsItsBlock() throws ReflectiveOperationException {
        var enderman = mob(Saved1710.Enderman.class);
        assertSame(Blocks.air, load(Saved1710.Enderman.class, save(enderman)).getCarriedBlock());
        enderman.setCarriedBlock(Blocks.sand);
        enderman.setCarryingData(1);
        var back = load(Saved1710.Enderman.class, save(enderman));
        assertSame(Blocks.sand, back.getCarriedBlock());
        assertEquals(1, back.getCarryingData());
    }

    @Test
    void aHorseKeepsItsTemper() throws ReflectiveOperationException {
        var horse = mob(Saved1710.Horse.class);
        horse.setTemper(40);
        horse.setEatingHaystack(true);
        var tag = save(horse);
        tag.putBoolean("HasReproduced", true);
        tag.putBoolean("Bred", true);
        var back = load(Saved1710.Horse.class, tag);
        assertEquals(40, back.getTemper());
        assertTrue(back.getHasReproduced());
        assertTrue(back.isEatingHaystack());
        assertTrue(back.func_110205_ce());
        tag = save(back);
        assertTrue(tag.getBooleanOr("HasReproduced", false) && tag.getBooleanOr("Bred", false) && tag.getBooleanOr("EatingHaystack", false));
    }
}
