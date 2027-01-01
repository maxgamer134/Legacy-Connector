package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderEntity;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code RenderManager.entityRenderMap} is what 1.12.2 drew by: the game's own renderers are in it, and one a mod puts there is the mob's. */
class RendererMap1122Test {
    private final Render<?> pig = render(), zombie = render(), mine = render();
    private RenderManager manager;

    private static Render<?> render() {
        try {
            return Allocated.of(RenderEntity.class);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void changed(boolean value) throws Exception {
        var f = RenderManager.class.getDeclaredField("mcc$changed");
        f.setAccessible(true);
        f.setBoolean(null, value);
    }

    @BeforeEach
    void manager() throws Exception {
        GameForTests.boot();
        changed(false);
        manager = Allocated.of(RenderManager.class);
        var map = Class.forName(RenderManager.class.getName() + "$RenderMap").getDeclaredConstructor(RenderManager.class);
        map.setAccessible(true);
        Allocated.set(manager, RenderManager.class, "entityRenderMap", map.newInstance(manager));
        Allocated.set(manager, RenderManager.class, "mcc$loaded", new HashSet<>());
        Allocated.set(manager, RenderManager.class, "mcc$placeholder", render());
        Allocated.set(manager, RenderManager.class, "mcc$vanillaRenderers", new HashMap<Class<?>, Object>(Map.of(EntityPig.class, pig, EntityZombie.class, zombie)));
        var ports = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        ports.add(pig);
        ports.add(zombie);
        Allocated.set(manager, RenderManager.class, "mcc$ports", ports);
    }

    @AfterEach
    void restore() throws Exception {
        changed(false);
    }

    @Test
    void aModThatGoesThroughTheMapFindsTheGamesRenderers() {
        Map<Class<?>, Object> seen = new HashMap<>();
        for (Map.Entry<?, ?> e : manager.entityRenderMap.entrySet()) seen.put((Class<?>) e.getKey(), e.getValue());
        assertSame(pig, seen.get(EntityPig.class));
        assertSame(zombie, seen.get(EntityZombie.class));
        assertNotNull(seen.get(Entity.class));
        assertTrue(manager.entityRenderMap.containsKey(EntityPig.class));
        assertEquals(3, manager.entityRenderMap.size());
        assertNull(manager.mcc$replacement(EntityPig.class), "going through the map replaces nothing");
    }

    @Test
    void aRendererPutIntoTheMapReplacesTheMobs() {
        assertFalse(RenderManager.mcc$mayReplace());
        assertSame(pig, manager.entityRenderMap.put(EntityPig.class, mine), "what the map had before");
        assertTrue(RenderManager.mcc$mayReplace());
        assertSame(mine, manager.mcc$replacement(EntityPig.class));
        assertNull(manager.mcc$replacement(EntityZombie.class));
        manager.entityRenderMap.values();
        assertSame(mine, manager.entityRenderMap.get(EntityPig.class), "it stays there when the others are filled in");
        manager.entityRenderMap.put(EntityPig.class, pig);
        assertNull(manager.mcc$replacement(EntityPig.class), "the game's own was put back");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void anEntrySetThroughTheMapsEntriesCountsToo() {
        for (Map.Entry e : manager.entityRenderMap.entrySet()) if (e.getKey() == EntityZombie.class) e.setValue(mine);
        assertTrue(RenderManager.mcc$mayReplace());
        assertSame(mine, manager.mcc$replacement(EntityZombie.class));
    }

    @Test
    void aModsOwnMobLeavesTheGamesAlone() {
        manager.entityRenderMap.put(testmod1122.Thrown1122.Ball.class, mine);
        assertFalse(RenderManager.mcc$mayReplace());
        assertNull(manager.mcc$replacement(EntityCow.class));
    }
}
