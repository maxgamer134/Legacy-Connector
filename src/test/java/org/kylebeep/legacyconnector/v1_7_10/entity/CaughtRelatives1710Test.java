package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.LegacySlot;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * A mob 1.7.10 did not have but whose kind it knew (a husk is a zombie) keeps that kind's name, which mods look things up by, and comes back as itself
 * from the tag a mod caught it in: soul vials and safari nets save the mob, put its name in as the id and make it again from there.
 */
class CaughtRelatives1710Test {
    /** The mixin that gives entities their view slot is not applied in a unit test: the game's types make these instead. */
    private static final class SlotHusk extends Husk implements LegacySlot {
        private Object view;

        SlotHusk(EntityType<? extends Husk> type, Level level) {
            super(type, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class SlotZombie extends Zombie implements LegacySlot {
        private Object view;

        SlotZombie(EntityType<? extends Zombie> type, Level level) {
            super(type, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class SlotStray extends Stray implements LegacySlot {
        private Object view;

        SlotStray(EntityType<? extends Stray> type, Level level) {
            super(type, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final class SlotSkeleton extends Skeleton implements LegacySlot {
        private Object view;

        SlotSkeleton(EntityType<? extends Skeleton> type, Level level) {
            super(type, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    private static final Map<EntityType<?>, Object> FACTORIES = new HashMap<>();

    private static <T extends net.minecraft.world.entity.Entity> void slotted(EntityType<T> type, EntityType.EntityFactory<T> factory) throws ReflectiveOperationException {
        var field = EntityType.class.getDeclaredField("factory");
        field.setAccessible(true);
        FACTORIES.put(type, field.get(type));
        Allocated.set(type, EntityType.class, "factory", factory);
    }

    @AfterAll
    static void ownFactories() throws ReflectiveOperationException {
        for (var e : FACTORIES.entrySet()) Allocated.set(e.getKey(), EntityType.class, "factory", e.getValue());
    }

    private Level level;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        slotted(EntityType.HUSK, SlotHusk::new);
        slotted(EntityType.ZOMBIE, SlotZombie::new);
        slotted(EntityType.STRAY, SlotStray::new);
        slotted(EntityType.SKELETON, SlotSkeleton::new);
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    private Entity mob(EntityType<? extends LivingEntity> type) {
        return EntityBridge.wrap(type.create(level));
    }

    private static NBTTagCompound caught(Entity mob) {
        var tag = new NBTTagCompound();
        mob.writeToNBT(tag);
        tag.setString("id", EntityList.getEntityString(mob));
        return tag;
    }

    private EntityType<?> released(NBTTagCompound tag) {
        Entity back = EntityList.createEntityFromNBT(tag, World.mcc$wrap(level));
        assertNotNull(back, tag.getString("id"));
        return back.mcc$entity.getType();
    }

    @Test
    void aRelativeKeepsTheNameOfItsKind() {
        assertEquals("Zombie", EntityList.getEntityString(mob(EntityType.HUSK)));
        assertEquals("Skeleton", EntityList.getEntityString(mob(EntityType.STRAY)));
    }

    @Test
    void aRelativeComesBackAsItself() {
        for (EntityType<? extends LivingEntity> type : List.of(EntityType.HUSK, EntityType.STRAY)) assertSame(type, released(caught(mob(type))));
    }

    @Test
    void theMobItselfComesBackAsBefore() {
        assertSame(EntityType.ZOMBIE, released(caught(mob(EntityType.ZOMBIE))));
    }

    /** Made anew by the name and given the data of the other: the game's own way to another dimension, and mods'. */
    @Test
    void madeAnewItIsWhatItWas() {
        for (EntityType<? extends LivingEntity> type : List.of(EntityType.HUSK, EntityType.STRAY, EntityType.ZOMBIE)) {
            Entity old = mob(type);
            String name = EntityList.getEntityString(old);
            Entity made = EntityList.createEntityByName(name, World.mcc$wrap(level));
            made.copyDataFrom(old, true);
            assertSame(type, made.mcc$entity.getType());
            assertSame(made, EntityBridge.wrap(made.mcc$entity));
            assertEquals(old.mcc$entity.getUUID(), made.mcc$entity.getUUID());
        }
        Entity skeleton = EntityList.createEntityByName("Skeleton", World.mcc$wrap(level));
        skeleton.copyDataFrom(mob(EntityType.HUSK), true);
        assertSame(EntityType.SKELETON, skeleton.mcc$entity.getType());
    }

    /** The numbers of 1.7.10 in a tag a mod has changed; a stray, which that game did not have, is a skeleton of number 0 and stays what it is. */
    @Test
    void theNumberInTheDataDecides() {
        var tag = new NBTTagCompound();
        mob(EntityType.STRAY).writeToNBT(tag);
        assertEquals(0, tag.getByte("SkeletonType"));
        tag.setByte("SkeletonType", (byte) 1);
        Entity wither = EntityList.createEntityByName("Skeleton", World.mcc$wrap(level));
        wither.readFromNBT(tag);
        assertSame(EntityType.WITHER_SKELETON, wither.mcc$entity.getType());
        tag = new NBTTagCompound();
        mob(EntityType.HUSK).writeToNBT(tag);
        tag.setBoolean("IsVillager", true);
        Entity villager = EntityList.createEntityByName("Zombie", World.mcc$wrap(level));
        villager.readFromNBT(tag);
        assertSame(EntityType.ZOMBIE_VILLAGER, villager.mcc$entity.getType());
    }

    /** A mod that writes another name into the tag wants that mob. */
    @Test
    void anotherNameInTheTagWins() {
        var tag = caught(mob(EntityType.HUSK));
        tag.setString("id", "Skeleton");
        assertSame(EntityType.SKELETON, released(tag));
    }

    @Test
    void aTagUsedAgainForgetsTheFirstMob() {
        var tag = caught(mob(EntityType.HUSK));
        var zombie = mob(EntityType.ZOMBIE);
        zombie.writeToNBT(tag);
        tag.setString("id", EntityList.getEntityString(zombie));
        assertSame(EntityType.ZOMBIE, released(tag));
    }
}
