package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderEye;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySkeleton;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySmallFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.entity.VanillaEntities;
import org.slf4j.LoggerFactory;

/**
 * A mod that registers a renderer for one of the game's own entity classes ({@code registerEntityRenderingHandler(EntityZombie.class, ...)}), or changes
 * {@code RenderManager.entityRenderMap} itself, replaced the
 * game's in 1.7.10: every zombie was drawn by it. The modern renderer of the type is put behind one that asks the mod's first, for the entity's 1.7.10 view.
 * It stays for what the mod's does not draw: an entity of a class with a renderer of its own, one whose renderer keeps failing, and the look a mod's renderer
 * asks for itself by calling the original. 1.7.10 mods register while the game loads, so this happens when the renderers are built, and again for a late one.
 */
public final class VanillaOverrides1710 {
    private VanillaOverrides1710() {}

    /** The vanilla classes something was registered for. */
    private static final Set<Class<?>> CLASSES = java.util.Collections.synchronizedSet(new LinkedHashSet<>());

    /** The types whose entities are of this 1.7.10 class: one class held the kinds that are types of their own today. */
    static Set<EntityType<?>> types(Class<?> cls) {
        Set<EntityType<?>> types = new LinkedHashSet<>();
        EntityType<?> named = VanillaEntities.typeOf(cls);
        if (named != null) types.add(named);
        if (cls == EntityZombie.class) types.add(EntityType.ZOMBIE_VILLAGER);
        else if (cls == EntitySkeleton.class) types.add(EntityType.WITHER_SKELETON);
        else if (cls == EntityOcelot.class) types.add(EntityType.CAT);
        else if (cls == EntityHorse.class) types.addAll(List.of(EntityType.DONKEY, EntityType.MULE, EntityType.ZOMBIE_HORSE, EntityType.SKELETON_HORSE));
        else if (cls == EntityMinecart.class) {
            types.addAll(List.of(EntityType.MINECART, EntityType.CHEST_MINECART, EntityType.FURNACE_MINECART, EntityType.TNT_MINECART, EntityType.HOPPER_MINECART,
                    EntityType.SPAWNER_MINECART, EntityType.COMMAND_BLOCK_MINECART));
        } else if (cls == EntityBoat.class) types.add(EntityType.BOAT);
        else if (cls == EntityItem.class) types.add(EntityType.ITEM);
        else if (cls == EntityTNTPrimed.class) types.add(EntityType.TNT);
        else if (cls == EntityDragon.class) types.add(EntityType.ENDER_DRAGON);
        else if (cls == EntityLightningBolt.class) types.add(EntityType.LIGHTNING_BOLT);
        else if (cls == EntityFishHook.class) types.add(EntityType.FISHING_BOBBER);
        else if (cls == EntityPotion.class) types.add(EntityType.POTION);
        else if (cls == EntityLargeFireball.class) types.add(EntityType.FIREBALL);
        else if (cls == EntitySmallFireball.class) types.add(EntityType.SMALL_FIREBALL);
        else if (cls == EntityWitherSkull.class) types.add(EntityType.WITHER_SKULL);
        else if (cls == EntityEnderEye.class) types.add(EntityType.EYE_OF_ENDER);
        return types;
    }

    /** Whether the map's renderer of this class was ever changed. */
    static boolean known(Class<?> cls) {
        return CLASSES.contains(cls);
    }

    /** The renderer map's entry of a class of the game was changed. */
    public static void registered(Class<?> cls) {
        if (CLASSES.add(cls)) Live.late(cls);
    }

    /** The renderers with those of the classes' types replaced by {@code wrap}, or null when none is there to replace. */
    static Map<EntityType<?>, EntityRenderer<?>> wrapped(Map<EntityType<?>, EntityRenderer<?>> now, Iterable<Class<?>> classes, UnaryOperator<EntityRenderer<?>> wrap) {
        Map<EntityType<?>, EntityRenderer<?>> next = null;
        for (Class<?> cls : classes) {
            for (EntityType<?> type : types(cls)) {
                EntityRenderer<?> before = (next == null ? now : next).get(type);
                if (before == null || org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.inside(before) instanceof Override1710) continue;
                if (next == null) next = new HashMap<>(now);
                next.put(type, wrap.apply(before));
            }
        }
        return next;
    }

    static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        Live.built(event.getContext());
    }

    /** The game's renderer behind one of these, else the renderer itself: for a draw that is to have the game's look. */
    @SuppressWarnings("unchecked")
    public static <T extends Entity> EntityRenderer<T> original(EntityRenderer<T> renderer) {
        return org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.inside(renderer) instanceof Override1710 o ? (EntityRenderer<T>) (EntityRenderer<?>) o.vanilla : renderer;
    }

    /** Client state apart from the class the renderer map calls. */
    private static final class Live {
        private static EntityRendererProvider.Context context;

        static void built(EntityRendererProvider.Context now) {
            context = now;
            List<Class<?>> classes;
            synchronized (CLASSES) {
                classes = List.copyOf(CLASSES);
            }
            install(classes);
        }

        static void late(Class<?> cls) {
            if (context == null) return; // before the renderers are built: built() sees it
            Minecraft.getInstance().execute(() -> install(List.of(cls)));
        }

        private static void install(List<Class<?>> classes) {
            var dispatcher = context.getEntityRenderDispatcher();
            var before = dispatcher.renderers;
            var next = wrapped(before, classes, r -> org.kylebeep.legacyconnector.client.ReplacedLivingRenderer.around(context, r, new Override1710(context, r)));
            if (next == null) return;
            dispatcher.renderers = next;
            next.forEach((type, renderer) -> {
                if (before.get(type) != renderer) org.kylebeep.legacyconnector.client.LiveRenderers.changed(type);
            });
            LoggerFactory.getLogger("LegacyConnector/Render").info("1.7.10 renderers registered for the game's own entities: {}", classes.stream().map(Class::getSimpleName).toList());
        }
    }

    private static final class Override1710 extends LegacyEntityRenderer {
        private static final java.lang.reflect.Method RADIUS = shadowRadiusMethod();
        private static final java.lang.reflect.Field STRENGTH = org.kylebeep.legacyconnector.util.Declared.openField(EntityRenderer.class, "shadowStrength");
        private static java.lang.reflect.Method shadowRadiusMethod() {
            try {
                var method = org.kylebeep.legacyconnector.util.Declared.method(EntityRenderer.class, "getShadowRadius", Entity.class);
                method.setAccessible(true);
                return method;
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }

        /** The entity a mod's renderer is drawing: when it asks for the original look of it, the game's renderer draws (render thread only). */
        private static Entity drawing;

        private final EntityRenderer<Entity> vanilla;

        @SuppressWarnings("unchecked")
        private Override1710(EntityRendererProvider.Context context, EntityRenderer<?> vanilla) {
            super(context);
            this.vanilla = (EntityRenderer<Entity>) vanilla;
        }

        @Override
        protected legacyconnector.v1_7_10.net.minecraft.entity.Entity legacy(Entity entity) {
            if (entity == drawing) return null;
            var view = EntityBridge.wrap(entity);
            Render mods = view == null ? null : RenderManager.instance.mcc$replacement(view.getClass());
            return mods == null || disabled(mods) ? null : view;
        }

        @Override
        public ResourceLocation getTextureLocation(Entity entity) {
            return vanilla.getTextureLocation(entity);
        }

        @Override
        public boolean shouldRender(Entity entity, Frustum frustum, double camX, double camY, double camZ) {
            return legacy(entity) == null ? vanilla.shouldRender(entity, frustum, camX, camY, camZ) : super.shouldRender(entity, frustum, camX, camY, camZ);
        }

        @Override
        public Vec3 getRenderOffset(Entity entity, float partialTicks) {
            return legacy(entity) == null ? vanilla.getRenderOffset(entity, partialTicks) : Vec3.ZERO;
        }

        @Override
        public void render(Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
            if (legacy(entity) != null) {
                super.render(entity, yaw, partialTicks, pose, buffers, light);
                return;
            }
            vanilla.render(entity, yaw, partialTicks, pose, buffers, light);
            try {
                shadowRadius = entity == drawing || RADIUS == null ? 0.0F : (Float) RADIUS.invoke(vanilla, entity); // the mod's renderer has its own shadow
                shadowStrength = STRENGTH == null ? 1.0F : STRENGTH.getFloat(vanilla);
            } catch (ReflectiveOperationException e) {
                shadowRadius = 0.0F;
            }
        }

        @Override
        protected void draw(Entity entity, Runnable doRender) {
            Entity outer = drawing;
            drawing = entity;
            try {
                doRender.run();
            } finally {
                drawing = outer;
            }
        }

        @Override
        public boolean mcc$shadowAndFire(Entity entity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
            return entity != drawing && super.mcc$shadowAndFire(entity, partialTicks, pose, buffers, light);
        }
    }
}
