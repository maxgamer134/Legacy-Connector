package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ClientRegistrations1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122;
import org.slf4j.LoggerFactory;

/**
 * A 1.12.2 mod that registers a renderer for a vanilla entity class ({@code RenderingRegistry.registerEntityRenderingHandler(EntityGuardian.class,
 * ...)}: Simplified Guardians' guardian model) replaced the vanilla renderer of that mob in 1.12. The modern equivalent is a renderer
 * registered for the vanilla entity type: this one draws the mob's legacy view with the mod's renderer and falls back to the vanilla renderer
 * (kept for culling, offsets and when the legacy renderer is missing or keeps failing). Only exact classes count, as in 1.12 (a renderer
 * for EntityGuardian does not replace the elder guardian's, which had its own vanilla renderer).
 */
public final class VanillaOverrideRenderer1122 extends LegacyEntityRenderer1122 {
    private final EntityRenderer<Entity> vanilla;

    VanillaOverrideRenderer1122(EntityRendererProvider.Context context, EntityRenderer<Entity> vanilla) {
        super(context);
        this.vanilla = vanilla;
        this.shadowRadius = shadowOf(vanilla, "shadowRadius", 0.5F);
        this.shadowStrength = shadowOf(vanilla, "shadowStrength", 1.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(Entity entity) {
        return vanilla.getTextureLocation(entity);
    }

    @Override
    public boolean shouldRender(Entity entity, Frustum frustum, double camX, double camY, double camZ) {
        return vanilla.shouldRender(entity, frustum, camX, camY, camZ);
    }

    /** The view a mod's own renderer draws, null where the game's draws: without one the manager answers the modern renderer, which is this one (and so may a mod's that wraps that one). */
    private static legacyconnector.v1_12_2.net.minecraft.entity.Entity mods(Entity entity) {
        if (drawingModern(entity)) return null;
        var view = EntityBridge1122.wrap(entity);
        return view == null || legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$instance().mcc$replacement(view.getClass()) == null ? null : view;
    }

    /** 1.12.2's renderers moved a sneaking player or a shaking enderman themselves. */
    @Override
    public Vec3 getRenderOffset(Entity entity, float partialTicks) {
        return mods(entity) == null ? vanilla.getRenderOffset(entity, partialTicks) : Vec3.ZERO;
    }

    @Override
    public void render(Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        var view = mods(entity);
        if (view == null) {
            vanilla.render(entity, yaw, partialTicks, pose, buffers, light);
            return;
        }
        if (drawLegacy(view, entity, partialTicks, pose, buffers, light)) {
            if (names != null) names.ask(); // unless the name step did: the game's renderer does not run
            return;
        }
        // the mod's renderer failed: the game's, where it wants the entity ({@link #getRenderOffset} had left that to the mod's)
        Vec3 moved = vanilla.getRenderOffset(entity, partialTicks);
        pose.pushPose();
        try {
            pose.translate(moved.x, moved.y, moved.z);
            vanilla.render(entity, yaw, partialTicks, pose, buffers, light);
        } finally {
            pose.popPose();
        }
    }

    /** The overrides of the types whose renderer a mod put into {@code entityRenderMap} itself, by type; each holds the modern renderer it stands for. */
    private static final Map<EntityType<?>, Put> PUT = new java.util.HashMap<>();
    /** One of these, and what the game is answered for it: a living entity's renderer where {@code now} is one. */
    private record Put(EntityRenderer<?> now, EntityRenderer<Entity> answer) {}

    /** The 1.12.2 class of a type; {@code Void} for a type 1.12.2 did not have. */
    private static final Map<EntityType<?>, Class<?>> CLASSES = new java.util.HashMap<>();

    /**
     * 1.12.2 asked {@code entityRenderMap} at every draw, so a renderer a mod put there at any time drew the mob from then on, in the world and in a
     * screen. Null where the modern renderer goes on: no mod changed the map, or not for this type.
     */
    @SuppressWarnings("unchecked")
    public static EntityRenderer<?> replaced(Entity entity, Map<EntityType<?>, EntityRenderer<?>> modern) {
        EntityType<?> type = entity.getType();
        Class<?> cls = CLASSES.computeIfAbsent(type, t -> {
            String name = VanillaEntities1122.mcc$legacyNameOf(t);
            Class<?> found = name == null ? null : VanillaEntities1122.mcc$legacyClass(name);
            return found == null ? Void.class : found;
        });
        if (cls == Void.class || legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager.mcc$instance().mcc$replacement(cls) == null) return null;
        EntityRenderer<?> now = modern.get(type);
        if (now == null || org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.inside(now) instanceof LegacyEntityRenderer1122) return null;
        Put made = PUT.get(type);
        if (made == null || made.now != now) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            var dispatcher = mc.getEntityRenderDispatcher();
            var context = new EntityRendererProvider.Context(dispatcher, mc.getItemRenderer(), mc.getBlockRenderer(),
                    dispatcher.getItemInHandRenderer(), mc.getResourceManager(), mc.getEntityModels(), mc.font);
            made = new Put(now, org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.around(context, now, new VanillaOverrideRenderer1122(context, (EntityRenderer<Entity>) now)));
            PUT.put(type, made);
        }
        return made.answer;
    }

    /**
     * Registers the override for every vanilla type whose exact legacy class got a renderer from a 1.12.2 mod. Runs after the
     * mods' preInit (their client proxies register the renderers there); the vanilla provider is read before it is replaced.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void register(EntityRenderersEvent.RegisterRenderers event) {
        Map<EntityType<?>, EntityRendererProvider<?>> providers = providers();
        if (providers == null) return;
        int count = 0;
        for (Class<?> cls : ClientRegistrations1122.entityRenderers().keySet()) {
            if (!VanillaEntities1122.isVanilla(cls)) continue;
            EntityType<?> type = VanillaEntities1122.mcc$modernTypeOf(cls);
            EntityRendererProvider<Entity> vanillaProvider = type == null ? null : (EntityRendererProvider<Entity>) providers.get(type);
            if (vanillaProvider == null) continue;
            event.registerEntityRenderer((EntityType) type,
                    (EntityRendererProvider<Entity>) ctx -> {
                        var game = vanillaProvider.create(ctx);
                        return org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.around(ctx, game, new VanillaOverrideRenderer1122(ctx, game));
                    });
            count++;
        }
        if (count > 0) LoggerFactory.getLogger("LegacyConnector/Render1122").info("1.12.2 renderers replacing vanilla entity renderers: {}", count);
    }

    @SuppressWarnings("unchecked")
    private static Map<EntityType<?>, EntityRendererProvider<?>> providers() {
        try {
            Field f = EntityRenderers.class.getDeclaredField("PROVIDERS");
            f.setAccessible(true);
            return (Map<EntityType<?>, EntityRendererProvider<?>>) f.get(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Render1122").warn("Cannot read the vanilla entity renderers; 1.12.2 renderers of vanilla mobs are not used", e);
            return null;
        }
    }

    private static float shadowOf(EntityRenderer<?> renderer, String field, float otherwise) {
        try {
            Field f = EntityRenderer.class.getDeclaredField(field);
            f.setAccessible(true);
            return f.getFloat(renderer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return otherwise;
        }
    }
}
