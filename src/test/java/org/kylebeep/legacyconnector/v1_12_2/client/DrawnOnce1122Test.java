package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.12.2's {@code Render.doRender} drew the entity alone; {@code RenderManager.renderEntity} added its shadow and flames. */
class DrawnOnce1122Test {
    private static final List<String> CALLS = new ArrayList<>();
    private static final Vec3 LOWER = new Vec3(0.0D, -0.125D, 0.0D);

    private final java.util.function.Supplier<EntityRenderDispatcher> before = LegacyEntityRenderer1122.dispatcher;
    private EntityRendererProvider.Context context;
    private Object managerBefore;
    private RenderManager manager;
    private ItemEntity item;
    private EntityItem view;

    /** The game's renderer of the item, which draws it a little lower. */
    private static final class Game extends EntityRenderer<Entity> {
        Game(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public ResourceLocation getTextureLocation(Entity entity) {
            return null;
        }

        @Override
        public Vec3 getRenderOffset(Entity entity, float partialTicks) {
            return LOWER;
        }

        @Override
        public void render(Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
            var at = pose.last().pose();
            CALLS.add("game " + at.m30() + " " + at.m31() + " " + at.m32());
        }
    }

    private static class Dispatcher extends EntityRenderDispatcher {
        static EntityRenderer<Entity> renderer;

        Dispatcher() {
            super(null, null, null, null, null, null, null);
        }

        @Override
        public <T extends Entity> EntityRenderer<? super T> getRenderer(T entity) {
            return renderer;
        }

        @Override
        public <E extends Entity> void render(E entity, double x, double y, double z, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
            CALLS.add("with shadow and flames");
        }
    }

    /** A mod's renderer that draws the item as the game does, twice (a glow over it). */
    private static final class Twice extends Render<EntityItem> {
        Twice() {
            super(null);
        }

        @Override
        public void doRender(EntityItem entity, double x, double y, double z, float yaw, float partialTicks) {
            LegacyEntityRenderer1122.drawModern(entity.mcc$entity, x, y, z, yaw, partialTicks);
            LegacyEntityRenderer1122.drawModern(entity.mcc$entity, x, y, z, yaw, partialTicks);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getEntityTexture(EntityItem entity) {
            return null;
        }
    }

    @BeforeEach
    void game() throws Exception {
        GameForTests.boot();
        GameForTests.entities();
        CALLS.clear();
        context = Allocated.of(EntityRendererProvider.Context.class);
        Dispatcher.renderer = new Game(context);
        var dispatcher = Allocated.of(Dispatcher.class);
        LegacyEntityRenderer1122.dispatcher = () -> dispatcher;
        item = new ItemEntity(EntityType.ITEM, BlocksLevel.of(Map.of()));
        view = (EntityItem) EntityBridge1122.wrap(item);

        manager = Allocated.of(RenderManager.class);
        var map = Class.forName(RenderManager.class.getName() + "$RenderMap").getDeclaredConstructor(RenderManager.class);
        map.setAccessible(true);
        Allocated.set(manager, RenderManager.class, "entityRenderMap", map.newInstance(manager));
        Allocated.set(manager, RenderManager.class, "mcc$loaded", new HashSet<>());
        Allocated.set(manager, RenderManager.class, "mcc$ports", new HashSet<>());
        var instance = instance();
        managerBefore = instance.get(null);
        instance.set(null, manager);
        RenderContext.beginWorld(new PoseStack(), type -> {
            throw new AssertionError("nothing is drawn");
        }, 0, 0);
    }

    private static java.lang.reflect.Field instance() throws ReflectiveOperationException {
        var f = RenderManager.class.getDeclaredField("instance");
        f.setAccessible(true);
        return f;
    }

    @AfterEach
    void restore() throws Exception {
        RenderContext.end();
        instance().set(null, managerBefore);
        LegacyEntityRenderer1122.dispatcher = before;
        var changed = RenderManager.class.getDeclaredField("mcc$changed");
        changed.setAccessible(true);
        changed.setBoolean(null, false);
    }

    @Test
    void aRendererDrawsTheEntityAlone() {
        new Twice().doRender(view, 1.0D, 2.0D, 3.0D, 0.0F, 0.0F);
        assertEquals(List.of("game 1.0 1.875 3.0", "game 1.0 1.875 3.0"), CALLS);
    }

    @Test
    void theManagerAddsShadowAndFlamesOnce() {
        manager.entityRenderMap.put(EntityItem.class, new Twice());
        manager.renderEntity(view, 1.0D, 2.0D, 3.0D, 0.0F, 0.0F, false);
        assertEquals(List.of("with shadow and flames", "game 1.0 1.875 3.0"), CALLS);
        CALLS.clear();
        new Twice().doRender(view, 1.0D, 2.0D, 3.0D, 0.0F, 0.0F);
        assertEquals(List.of("game 1.0 1.875 3.0", "game 1.0 1.875 3.0"), CALLS, "over with the call");
    }

    @Test
    void onlyTheGamesRendererIsMovedByTheGame() {
        var renderer = new VanillaOverrideRenderer1122(context, new Game(context));
        assertEquals(LOWER, renderer.getRenderOffset(item, 0.0F), "no mod draws it");
        manager.entityRenderMap.put(EntityItem.class, new Twice());
        assertEquals(Vec3.ZERO, renderer.getRenderOffset(item, 0.0F), "the old renderer moves it itself");
    }
}
