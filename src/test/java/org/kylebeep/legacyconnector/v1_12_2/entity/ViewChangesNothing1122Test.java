package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** The view of a living animal is made by the old class's constructor, which sets up a NEW one: nothing of that may reach the animal looked at. */
class ViewChangesNothing1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void aTameWolfStaysTame() throws ReflectiveOperationException {
        var wolf = (net.minecraft.world.entity.animal.Wolf) made(EntityType.WOLF);
        var owner = new java.util.UUID(1, 2);
        wolf.setOwnerUUID(owner);
        wolf.setTame(true, true);
        wolf.setHealth(30.0F);
        float most = wolf.getMaxHealth();
        var view = (legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityWolf) EntityBridge1122.wrap(wolf);
        assertTrue(wolf.isTame());
        assertEquals(owner, wolf.getOwnerUUID());
        assertEquals(most, wolf.getMaxHealth());
        assertEquals(30.0F, wolf.getHealth());
        assertTrue(view.isTamed());
        assertEquals(owner, view.getOwnerId());
    }

    @Test
    void lookingChangesNothing() throws ReflectiveOperationException {
        Set<String> seen = new TreeSet<>();
        List<String> changed = new ArrayList<>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            String name = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
            Entity entity = made(type);
            if (entity == null) continue;
            if (entity instanceof net.minecraft.world.entity.TamableAnimal pet) pet.setTame(true, true);
            if (entity instanceof net.minecraft.world.entity.ambient.Bat bat) bat.setResting(false);
            if (entity instanceof Mob mob) mob.getMoveControl().setWantedPosition(3, 4, 5, 1.5);
            var before = state(entity);
            EntityBridge1122.wrap(entity);
            seen.add(name);
            changed.addAll(changed(name, before, state(entity)));
        }
        assertEquals(List.of(), changed);
        assertTrue(seen.containsAll(Set.of("wolf", "cat", "parrot", "bat", "rabbit", "end_crystal", "vex", "skeleton")), seen.toString());
    }

    /** Everything the game keeps in the entity's own numbers and switches, its synced data and its attributes. */
    private static Map<String, String> state(Entity entity) throws ReflectiveOperationException {
        Map<String, String> all = new TreeMap<>();
        for (Class<?> c = entity.getClass(); c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !f.getType().isPrimitive()) continue;
                f.setAccessible(true);
                all.put(c.getSimpleName() + "." + f.getName(), String.valueOf(f.get(entity)));
            }
        }
        all.put("data", String.valueOf(entity.getEntityData().getNonDefaultValues()));
        if (entity instanceof LivingEntity living) all.put("attributes", String.valueOf(living.getAttributes().save()));
        if (entity instanceof Mob mob) {
            var to = mob.getMoveControl();
            all.put("moves", to.hasWanted() + " " + to.getWantedX() + " " + to.getWantedY() + " " + to.getWantedZ() + " " + to.getSpeedModifier());
        }
        return all;
    }

    private static List<String> changed(String name, Map<String, String> before, Map<String, String> after) {
        List<String> all = new ArrayList<>();
        before.forEach((k, v) -> {
            if (!v.equals(after.get(k))) all.add(name + " " + k + ": " + v + " -> " + after.get(k));
        });
        return all;
    }

    private static Entity made(EntityType<?> type) throws ReflectiveOperationException {
        try {
            return type.create(BlocksLevel.of(Map.of()).withWorldData());
        } catch (RuntimeException | LinkageError e) {
            return null; // one the empty test level cannot make; those that matter are named below
        }
    }
}
