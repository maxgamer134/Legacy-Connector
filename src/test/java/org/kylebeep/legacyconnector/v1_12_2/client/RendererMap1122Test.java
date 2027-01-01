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

    private static final class PigModel extends net.minecraft.client.model.EntityModel<net.minecraft.world.entity.LivingEntity> {
        @Override
        public void setupAnim(net.minecraft.world.entity.LivingEntity entity, float swing, float amount, float age, float yaw, float pitch) {
        }

        @Override
        public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light, int overlay, int color) {
        }
    }

    private static final class GamesPig extends net.minecraft.client.renderer.entity.LivingEntityRenderer<net.minecraft.world.entity.LivingEntity,
            net.minecraft.client.model.EntityModel<net.minecraft.world.entity.LivingEntity>> {
        GamesPig(net.minecraft.client.renderer.entity.EntityRendererProvider.Context context) {
            super(context, new PigModel(), 0.5F);
        }

        @Override
        public net.minecraft.resources.ResourceLocation getTextureLocation(net.minecraft.world.entity.LivingEntity entity) {
            return null;
        }
    }

    private static net.minecraft.world.entity.Entity mob(Class<? extends net.minecraft.world.entity.Entity> cls, net.minecraft.world.entity.EntityType<?> type) throws Exception {
        var mob = Allocated.of(cls);
        Allocated.set(mob, net.minecraft.world.entity.Entity.class, "type", type);
        return mob;
    }

    /** Modern mods take the answer for a living entity for a living entity's renderer. */
    @Test
    void theGameIsAnsweredALivingEntitysRenderer() throws Exception {
        var instance = org.kylebeep.legacyconnector.util.Declared.openField(RenderManager.class, "instance");
        Object before = instance.get(null);
        instance.set(null, manager);
        try (var game = new org.kylebeep.legacyconnector.RunningGame()) {
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "entityRenderDispatcher",
                    Allocated.of(net.minecraft.client.renderer.entity.EntityRenderDispatcher.class));
            var games = new GamesPig(Allocated.of(net.minecraft.client.renderer.entity.EntityRendererProvider.Context.class));
            var modern = new HashMap<net.minecraft.world.entity.EntityType<?>, net.minecraft.client.renderer.entity.EntityRenderer<?>>(
                    Map.of(net.minecraft.world.entity.EntityType.PIG, games, net.minecraft.world.entity.EntityType.COW, games));
            var pigs = mob(net.minecraft.world.entity.animal.Pig.class, net.minecraft.world.entity.EntityType.PIG);
            assertNull(VanillaOverrideRenderer1122.replaced(pigs, modern), "nothing put there");
            manager.entityRenderMap.put(EntityPig.class, mine);
            var answer = VanillaOverrideRenderer1122.replaced(pigs, modern);
            var living = org.junit.jupiter.api.Assertions.assertInstanceOf(net.minecraft.client.renderer.entity.LivingEntityRenderer.class, answer);
            assertSame(games.getModel(), living.getModel());
            assertSame(answer, VanillaOverrideRenderer1122.replaced(pigs, modern), "made once");
            assertNull(VanillaOverrideRenderer1122.replaced(mob(net.minecraft.world.entity.animal.Cow.class, net.minecraft.world.entity.EntityType.COW), modern));
            modern.put(net.minecraft.world.entity.EntityType.PIG, answer);
            assertNull(VanillaOverrideRenderer1122.replaced(pigs, modern), "it is one already");
        } finally {
            instance.set(null, before);
        }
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
