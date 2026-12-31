package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** A mob a mod builds and throws away (to ask whether one could spawn) is not kept: its host knows it, so the record of views needs no entry. */
class ThrownMobs1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.entities();
        GameForTests.living();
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
            seen = EntityBridge1122.wrap(mcc$entity);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<net.minecraft.world.entity.Entity, Entity> record() throws ReflectiveOperationException {
        var f = EntityBridge1122.class.getDeclaredField("ENTITIES");
        f.setAccessible(true);
        return (Map<net.minecraft.world.entity.Entity, Entity>) f.get(null);
    }

    private static List<WeakReference<Entity>> build(int count) throws ReflectiveOperationException {
        var built = new ArrayList<WeakReference<Entity>>();
        var level = BlocksLevel.of(Map.of()).withWorldData();
        for (int i = 0; i < count; i++) built.add(new WeakReference<>(HostedMob1122.in(Plain.class, level)));
        level.entities.clear(); // they were never put there
        return built;
    }

    /** Built as mods build them: by the constructor, with a host the layer makes for them. */
    @SuppressWarnings("unchecked")
    private static List<WeakReference<Entity>> buildAsAMod(int count) throws ReflectiveOperationException {
        var f = Hosts1122.class.getDeclaredField("FALLBACK");
        f.setAccessible(true);
        var types = (Map<Hosts1122.Kind, net.minecraft.world.entity.EntityType<?>>) f.get(null);
        var kind = Hosts1122.kindOf(Plain.class);
        var level = BlocksLevel.of(Map.of()).withWorldData();
        World world = Entity.mcc$get$world(HostedMob1122.in(Plain.class, level)); // also sizes the type
        level.entities.clear();
        var before = types.put(kind, net.minecraft.world.entity.EntityType.ZOMBIE);
        try {
            var built = new ArrayList<WeakReference<Entity>>();
            for (int i = 0; i < count; i++) {
                var mob = new Plain(world);
                assertTrue(mob.mcc$hosted());
                assertSame(mob, EntityBridge1122.wrap(mob.mcc$entity));
                assertFalse(record().containsKey(mob.mcc$entity));
                built.add(new WeakReference<>(mob));
            }
            return built;
        } finally {
            if (before == null) types.remove(kind);
            else types.put(kind, before);
        }
    }

    @Test
    void thrownAwayMobsAreFreedWithoutASweep() throws Exception {
        areFreed(build(50));
    }

    @Test
    void mobsAModBuiltItselfAreFreedToo() throws Exception {
        areFreed(buildAsAMod(50));
    }

    private static void areFreed(List<WeakReference<Entity>> built) throws InterruptedException {
        long end = System.nanoTime() + 10_000_000_000L;
        while (built.stream().anyMatch(b -> b.get() != null) && System.nanoTime() < end) {
            System.gc();
            Thread.sleep(50);
        }
        assertEquals(0, built.stream().filter(b -> b.get() != null).count(), "mobs still held");
    }

    @Test
    void aHostGivesItsOwnMob() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Plain.class);
        var modern = mob.mcc$entity;
        assertSame(mob, EntityBridge1122.wrap(modern));
        assertSame(mob, EntityBridge1122.existing(modern));
        // put in a level later
        assertSame(modern, EntityBridge1122.host(null, mob));
        assertSame(mob, EntityBridge1122.wrap(modern));
        assertSame(mob, EntityBridge1122.existing(modern));
        assertFalse(record().containsKey(modern));
    }

    @Test
    void whatWasMadeForAHalfMadeHostGoes() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Curious.class);
        assertNotSame(mob, mob.seen);
        assertSame(mob, EntityBridge1122.wrap(mob.mcc$entity));
        assertSame(mob, EntityBridge1122.existing(mob.mcc$entity));
        assertFalse(record().containsKey(mob.mcc$entity));
    }

    /** Put into the world the way a mod does it: the host still knows its mob, so the record stays without it. */
    @Test
    void aSpawnedMobIsNotRecorded() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var mob = HostedMob1122.in(Plain.class, level);
        level.entities.clear();
        assertTrue(EntityBridge1122.spawn(Entity.mcc$get$world(mob), mob));
        assertTrue(level.entities.contains(mob.mcc$entity), "in the world");
        assertFalse(record().containsKey(mob.mcc$entity), "recorded");
        assertSame(mob, EntityBridge1122.existing(mob.mcc$entity));
        assertSame(mob, EntityBridge1122.wrap(mob.mcc$entity));
    }

    /** An object bound to a host that has another one is found as before. */
    @Test
    void anotherObjectOfAHostIsRecorded() throws ReflectiveOperationException {
        var mob = HostedMob1122.of(Plain.class);
        var modern = mob.mcc$entity;
        var other = new Plain(null);
        EntityBridge1122.bind(other, modern);
        assertSame(other, record().get(modern));
        assertSame(other, EntityBridge1122.existing(modern));
        EntityBridge1122.bind(mob, modern);
        assertFalse(record().containsKey(modern));
        assertSame(mob, EntityBridge1122.existing(modern));
    }

    /** The game's own entities know nothing of their view: it stays recorded. */
    @Test
    void theViewOfAnEntityOfTheGameIsRecorded() throws ReflectiveOperationException {
        var item = new net.minecraft.world.entity.item.ItemEntity(net.minecraft.world.entity.EntityType.ITEM, BlocksLevel.of(Map.of()).withWorldData());
        assertNull(EntityBridge1122.existing(item));
        var view = EntityBridge1122.wrap(item);
        assertNotNull(view);
        assertSame(view, record().get(item));
        assertSame(view, EntityBridge1122.existing(item));
        assertSame(view, EntityBridge1122.wrap(item));
    }
}
