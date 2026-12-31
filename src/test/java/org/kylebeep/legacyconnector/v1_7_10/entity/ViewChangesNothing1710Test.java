package org.kylebeep.legacyconnector.v1_7_10.entity;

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
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * A view made by the old class's constructor for a new one (a coremod put its own class in the place of one of the game's): nothing of that
 * constructor may reach the animal looked at.
 */
class ViewChangesNothing1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void lookingChangesNothing() throws ReflectiveOperationException {
        Set<String> seen = new TreeSet<>();
        List<String> changed = new ArrayList<>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            String name = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
            Entity entity = made(type);
            if (entity == null) continue;
            Class<?> old = EntityBridge.wrap(made(type)).getClass(); // the class of the look at another one of the kind
            java.lang.reflect.Constructor<?> fresh;
            try {
                fresh = old.getDeclaredConstructor(legacyconnector.v1_7_10.net.minecraft.world.World.class);
            } catch (NoSuchMethodException e) {
                continue; // no kind of 1.7.10's own
            }
            if (Modifier.isAbstract(old.getModifiers())) continue;
            if (entity instanceof net.minecraft.world.entity.monster.Slime slime) slime.setSize(3, true);
            if (entity instanceof net.minecraft.world.entity.TamableAnimal pet) pet.setTame(true, true);
            if (entity instanceof net.minecraft.world.entity.ambient.Bat bat) bat.setResting(false);
            if (entity instanceof LivingEntity living) living.setHealth(1.0F);
            var before = state(entity);
            fresh.setAccessible(true);
            EntityBridge.construct(entity, () -> fresh.newInstance((Object) null));
            seen.add(name);
            changed.addAll(changed(name, before, state(entity)));
        }
        assertEquals(List.of(), changed);
        assertTrue(seen.containsAll(Set.of("wolf", "bat", "slime", "wither", "ender_dragon", "end_crystal", "enderman")), seen.toString());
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
        if (entity instanceof LivingEntity living) {
            // by value: the game makes the attribute itself when it is first asked for
            for (var attribute : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
                if (living.getAttributes().hasAttribute(attribute)) {
                    all.put(attribute.key().location().getPath(), living.getAttributes().getBaseValue(attribute) + " " + living.getAttributes().getValue(attribute));
                }
            }
        }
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
