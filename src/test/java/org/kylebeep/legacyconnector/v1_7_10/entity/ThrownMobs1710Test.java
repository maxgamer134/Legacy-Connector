package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** A mob a mod builds and throws away (to ask whether one could spawn) is not kept: its host knows it, so the record of views needs no entry. */
class ThrownMobs1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
    }

    @AfterEach
    void slotsAgain() {
        HostedMob1710.noSlot = false;
    }

    public static class Plain extends EntityMob {
        public Plain(World world) {
            super(world);
        }
    }

    /** Asks for its own view while it is being made, as an event handler may. */
    public static class Curious extends EntityMob {
        Entity seen;

        public Curious(World world) {
            super(world);
            seen = EntityBridge.wrap(mcc$entity);
        }
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class Item extends net.minecraft.world.entity.item.ItemEntity implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Item(net.minecraft.world.level.Level level) {
            super(net.minecraft.world.entity.EntityType.ITEM, level);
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

    @SuppressWarnings("unchecked")
    private static Map<net.minecraft.world.entity.Entity, Entity> record() throws ReflectiveOperationException {
        var f = EntityBridge.class.getDeclaredField("VIEWS");
        f.setAccessible(true);
        return (Map<net.minecraft.world.entity.Entity, Entity>) f.get(null);
    }

    private static List<WeakReference<Entity>> build(int count) throws ReflectiveOperationException {
        var built = new ArrayList<WeakReference<Entity>>();
        var level = BlocksLevel.of(Map.of());
        for (int i = 0; i < count; i++) built.add(new WeakReference<>(HostedMob1710.in(Plain.class, level)));
        level.entities.clear(); // they were never put there
        return built;
    }

    @Test
    void thrownAwayMobsAreFreedWithoutASweep() throws Exception {
        var built = build(50);
        long end = System.nanoTime() + 10_000_000_000L;
        while (built.stream().anyMatch(b -> b.get() != null) && System.nanoTime() < end) {
            System.gc();
            Thread.sleep(50);
        }
        assertEquals(0, built.stream().filter(b -> b.get() != null).count(), "mobs still held");
    }

    @Test
    void aHostGivesItsOwnMob() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(Plain.class);
        var modern = mob.mcc$entity;
        assertSame(mob, EntityBridge.wrap(modern));
        assertSame(mob, EntityBridge.existing(modern));
        // put in a level later
        EntityBridge.bind(mob, modern);
        assertSame(mob, EntityBridge.wrap(modern));
        assertSame(mob, EntityBridge.existing(modern));
        assertFalse(record().containsKey(modern));
    }

    @Test
    void whatWasMadeForAHalfMadeHostGoes() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(Curious.class);
        assertNotSame(mob, mob.seen);
        assertSame(mob, EntityBridge.wrap(mob.mcc$entity));
        assertSame(mob, EntityBridge.existing(mob.mcc$entity));
        assertFalse(record().containsKey(mob.mcc$entity));
    }

    /** Put into the world the way a mod does it: the host still knows its mob, so the record stays without it. */
    @Test
    void aSpawnedMobIsNotRecorded() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        var mob = HostedMob1710.in(Plain.class, level);
        level.entities.clear();
        assertTrue(EntityBridge.spawn(Entity.mcc$get$worldObj(mob), mob));
        assertTrue(level.entities.contains(mob.mcc$entity), "in the world");
        assertFalse(record().containsKey(mob.mcc$entity), "recorded");
        assertSame(mob, EntityBridge.existing(mob.mcc$entity));
        assertSame(mob, EntityBridge.wrap(mob.mcc$entity));
    }

    /** An object bound to a host that has another one is found as before. */
    @Test
    void anotherObjectOfAHostIsRecorded() throws ReflectiveOperationException {
        var mob = HostedMob1710.of(Plain.class);
        var modern = mob.mcc$entity;
        var other = new Plain(null);
        EntityBridge.bind(other, modern);
        assertSame(other, record().get(modern));
        assertSame(other, EntityBridge.existing(modern));
        EntityBridge.bind(mob, modern);
        assertFalse(record().containsKey(modern));
        assertSame(mob, EntityBridge.existing(modern));
    }

    /** The game's own entities know nothing of their view: it stays recorded. */
    @Test
    void theViewOfAnEntityOfTheGameIsRecorded() throws ReflectiveOperationException {
        var item = new Item(BlocksLevel.of(Map.of()));
        assertNull(EntityBridge.existing(item));
        var view = EntityBridge.wrap(item);
        assertNotNull(view);
        assertSame(view, record().get(item));
        assertSame(view, EntityBridge.existing(item));
        assertSame(view, EntityBridge.wrap(item));
    }

    /** With perf.entityViewCache off the entity keeps no view. */
    @Test
    void withoutTheSlotToo() throws Exception {
        HostedMob1710.noSlot = true;
        aHostGivesItsOwnMob();
        whatWasMadeForAHalfMadeHostGoes();
        anotherObjectOfAHostIsRecorded();
        thrownAwayMobsAreFreedWithoutASweep();
    }
}
