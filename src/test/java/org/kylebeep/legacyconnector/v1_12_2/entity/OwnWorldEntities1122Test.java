package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnWorld1122;
import testmod1122.OwnWorld1122.Thing;

/** A world a 1.12.2 mod makes itself keeps the entities given to it, as its own lists and chunks did. */
class OwnWorldEntities1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static World building() {
        var world = new OwnWorld1122.Building();
        for (int x = -2; x <= 3; x++) for (int z = -2; z <= 2; z++) world.getChunk(x, z);
        return world;
    }

    private static Thing at(World world, double x, double y, double z) {
        var thing = new Thing(world);
        thing.setPosition(x, y, z);
        return thing;
    }

    private static AxisAlignedBB around(double x, double y, double z) {
        return new AxisAlignedBB(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
    }

    @Test
    void itIsListedAndUpdated() {
        var world = building();
        var thing = at(world, 4.5, 20, 5.5);
        assertTrue(world.spawnEntity(thing));
        assertEquals(List.of(thing), World.mcc$get$loadedEntityList(world));
        assertEquals(List.of("added"), thing.told);
        assertTrue(thing.isAddedToWorld());
        assertSame(world, Entity.mcc$get$world(thing));
        world.updateEntities();
        assertEquals(1, thing.updates);
        assertEquals(1, Entity.mcc$get$ticksExisted(thing));
        thing.setPosition(20.5, 40, 5.5);
        world.updateEntities();
        assertEquals(1, Entity.mcc$get$chunkCoordX(thing));
        assertEquals(2, Entity.mcc$get$chunkCoordY(thing));
        world.removeEntity(thing);
        assertEquals(List.of(thing), World.mcc$get$loadedEntityList(world), "until the next tick");
        world.updateEntities();
        assertEquals(2, thing.updates);
        assertEquals(List.of(), World.mcc$get$loadedEntityList(world));
        assertEquals(List.of("added", "removed"), thing.told);
        assertFalse(thing.isAddedToWorld());
    }

    /** A server's player is updated by its connection, not by the world. */
    @Test
    void aServersPlayerIsLeftOut() throws Exception {
        var world = building();
        var player = Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.class);
        var other = at(world, 4.5, 20, 5.5);
        Entity.mcc$set$posX(player, 4.5);
        World.mcc$get$loadedEntityList(world).add(player);
        World.mcc$get$loadedEntityList(world).add(other);
        world.updateEntities();
        assertEquals(0, Entity.mcc$get$lastTickPosX(player));
        assertEquals(4.5, Entity.mcc$get$lastTickPosX(other));
    }

    @Test
    void itNeedsAChunk() {
        var world = building();
        assertFalse(world.spawnEntity(at(world, 400, 20, 5)));
        var forced = at(world, 400, 20, 5);
        forced.forceSpawn = true;
        assertTrue(world.spawnEntity(forced));
        world.updateEntities();
        assertEquals(0, forced.updates, "its surroundings are not there");
    }

    @Test
    void itIsFound() {
        var world = building();
        Thing one = at(world, 4.5, 20, 5.5), two = at(world, 5, 20, 5.5), far = at(world, 30, 90, -20);
        for (var thing : List.of(one, two, far)) assertTrue(world.spawnEntity(thing));
        assertEquals(List.of(one, two), world.getEntitiesWithinAABB(Thing.class, around(4.5, 20, 5.5)));
        assertEquals(List.of(two), world.getEntitiesWithinAABBExcludingEntity(one, around(4.5, 20, 5.5)));
        assertEquals(List.of(far), world.getEntities(Thing.class, e -> e == far));
        assertEquals(List.of(), world.getEntitiesWithinAABB(Thing.class, around(4.5, 60, 5.5)));
        world.unloadEntities(List.of(two));
        world.updateEntities();
        assertEquals(List.of(one), world.getEntitiesWithinAABB(Thing.class, around(4.5, 20, 5.5)));
        assertFalse(Entity.mcc$get$isDead(two), "it left, it did not die");
        world.removeEntityDangerously(one);
        assertEquals(List.of(), world.getEntitiesWithinAABB(Thing.class, around(4.5, 20, 5.5)));
        assertEquals(List.of(far), World.mcc$get$loadedEntityList(world));
    }

    /** As a mod takes it out of one world and puts it into another: by the lists. */
    @Test
    void itIsTakenOutByHand() {
        World from = building(), to = building();
        var thing = at(from, 4.5, 20, 5.5);
        assertTrue(from.spawnEntity(thing));
        assertTrue(Entity.mcc$get$addedToChunk(thing));
        from.getChunk(Entity.mcc$get$chunkCoordX(thing), Entity.mcc$get$chunkCoordZ(thing)).removeEntity(thing);
        Entity.mcc$set$addedToChunk(thing, false);
        assertTrue(World.mcc$get$loadedEntityList(from).remove(thing));
        Entity.mcc$set$world(thing, to);
        assertTrue(to.spawnEntity(thing));
        assertEquals(List.of(), from.getEntitiesWithinAABB(Thing.class, around(4.5, 20, 5.5)));
        assertEquals(List.of(thing), to.getEntitiesWithinAABB(Thing.class, around(4.5, 20, 5.5)));
        assertSame(to, Entity.mcc$get$world(thing));
    }

    @Test
    void itIsSaved() {
        var world = building();
        var thing = at(world, 4.5, 20, 5.5);
        thing.note = 7;
        Entity.mcc$set$motionY(thing, 0.25);
        Entity.mcc$set$rotationYaw(thing, 90);
        thing.addTag("door");
        thing.setAir(120);
        assertTrue(world.spawnEntity(thing));
        var tag = new NBTTagCompound();
        assertTrue(thing.writeToNBTAtomically(tag));
        assertEquals("testmod:thing", tag.getString("id"));
        var again = new Thing(world);
        again.readFromNBT(tag);
        assertEquals(7, again.note);
        assertEquals(thing.getUniqueID(), again.getUniqueID());
        assertEquals(4.5, Entity.mcc$get$posX(again));
        assertEquals(20, Entity.mcc$get$prevPosY(again));
        assertEquals(0.25, Entity.mcc$get$motionY(again));
        assertEquals(90, Entity.mcc$get$rotationYaw(again));
        assertEquals(java.util.Set.of("door"), again.getTags());
        assertEquals(120, again.getAir());
        assertEquals(300, new Thing(world).getAir());
        thing.setDead();
        assertFalse(thing.writeToNBTAtomically(new NBTTagCompound()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void withHosts(org.junit.jupiter.api.function.Executable test) throws Throwable {
        if (BuiltInRegistries.ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        var field = Hosts1122.class.getDeclaredField("FALLBACK");
        field.setAccessible(true);
        var types = (Map<Object, Object>) field.get(null);
        var before = new HashMap<>(types);
        types.put(Hosts1122.Kind.ENTITY, EntityType.Builder.<EntityHost1122>of((t, l) -> new EntityHost1122((EntityType) t, l, null), MobCategory.MISC).noSave().build("test"));
        try {
            test.execute();
        } finally {
            types.clear();
            types.putAll(before);
        }
    }

    /** Read from a save into the mod's world, then set free in the real one: there it needs an entity of the game. */
    @Test
    void oneBornThereJoinsALevel() throws Throwable {
        withHosts(() -> {
            var world = building();
            var thing = at(world, 4.5, 20, 5.5);
            Entity.mcc$set$motionY(thing, 0.25);
            assertTrue(world.spawnEntity(thing));
            assertNull(thing.mcc$modern());
            var id = thing.getUniqueID();
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            var real = new World(level) {};
            Entity.mcc$set$world(thing, real);
            assertTrue(real.spawnEntity(thing));
            var modern = thing.mcc$modern();
            assertEquals(List.of(modern), level.added);
            assertEquals(id, modern.getUUID());
            assertEquals(new net.minecraft.world.phys.Vec3(4.5, 20, 5.5), modern.position());
            assertEquals(0.25, modern.getDeltaMovement().y);
            assertEquals(0.6F, modern.getBbWidth());
        });
    }

    @Test
    void oneOfALevelVisitsAndComesBack() throws Throwable {
        withHosts(() -> {
            var level = BlocksLevel.of(Map.of()).withWorldData().withServer();
            var real = new World(level) {};
            var thing = at(real, 4.5, 20, 5.5);
            assertTrue(real.spawnEntity(thing));
            var modern = thing.mcc$modern();
            Allocated.set(modern, net.minecraft.world.entity.Entity.class, "isAddedToLevel", true); // what the real level does
            modern.setLevelCallback(new net.minecraft.world.level.entity.EntityInLevelCallback() {
                @Override
                public void onMove() {}

                @Override
                public void onRemove(net.minecraft.world.entity.Entity.RemovalReason reason) {
                    modern.onRemovedFromLevel();
                }
            });
            thing.told.clear();
            var world = building();
            Entity.mcc$set$world(thing, world);
            assertTrue(world.spawnEntity(thing));
            assertFalse(Entity.mcc$get$isDead(thing));
            assertSame(world, Entity.mcc$get$world(thing));
            assertTrue(Entity.mcc$get$addedToChunk(thing));
            assertEquals(List.of(thing), World.mcc$get$loadedEntityList(world));
            assertFalse(modern.isAddedToLevel());
            assertEquals(List.of("added"), thing.told, "moved by hand it is not told that it left");
            level.added.clear();
            Entity.mcc$set$world(thing, real);
            assertTrue(real.spawnEntity(thing));
            assertEquals(List.of(modern), level.added);
            assertFalse(modern.isRemoved());
            assertSame(level, Entity.mcc$get$world(thing).mcc$levelObject());
        });
    }
}
