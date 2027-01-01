package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A mob of the game whose renderer an old mod replaced. Modern mods take what the dispatcher answers for a living entity for a {@link LivingEntityRenderer}
 * (they read its model, add layers), and the renderer that runs the old one is none. This one is, with the model and the very layer list of the game's
 * renderer it stands for; every draw goes to the old one. A cast to the game's own class for that mob ({@code ZombieRenderer}) still fails.
 */
public final class ReplacedLivingRenderer extends LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>> implements OwnShadowAndFire {
    /** The renderer that runs an old one. */
    public interface Old extends OwnShadowAndFire {
        /** The shadow the last draw left. */
        float mcc$shadowRadius(Entity entity);

        float mcc$shadowStrength();
    }

    private static final java.lang.reflect.Field LAYERS = Declared.openField(LivingEntityRenderer.class, "layers");

    private final LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>> game;
    private final EntityRenderer<Entity> old;

    private ReplacedLivingRenderer(EntityRendererProvider.Context context, LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>> game, EntityRenderer<Entity> old) {
        super(context, game.getModel(), 0.0F);
        this.game = game;
        this.old = old;
        try {
            if (LAYERS != null) LAYERS.set(this, LAYERS.get(game)); // a layer added here is drawn when the game's renderer draws
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code old}, as a living entity's renderer where the game's is one. */
    @SuppressWarnings("unchecked")
    public static <R extends EntityRenderer<Entity> & Old> EntityRenderer<Entity> around(EntityRendererProvider.Context context, EntityRenderer<?> game, R old) {
        if (!(game instanceof LivingEntityRenderer<?, ?> living)) return old;
        return (EntityRenderer<Entity>) (EntityRenderer<?>) new ReplacedLivingRenderer(context, (LivingEntityRenderer<LivingEntity, EntityModel<LivingEntity>>) living, old);
    }

    /** The renderer inside, or {@code renderer} itself. */
    public static EntityRenderer<?> inside(EntityRenderer<?> renderer) {
        return renderer instanceof ReplacedLivingRenderer replaced ? replaced.old : renderer;
    }

    @Override
    public EntityModel<LivingEntity> getModel() {
        return game.getModel();
    }

    @Override
    public ResourceLocation getTextureLocation(LivingEntity entity) {
        return old.getTextureLocation(entity);
    }

    @Override
    public boolean shouldRender(LivingEntity entity, Frustum frustum, double camX, double camY, double camZ) {
        return old.shouldRender(entity, frustum, camX, camY, camZ);
    }

    @Override
    public Vec3 getRenderOffset(LivingEntity entity, float partialTicks) {
        return old.getRenderOffset(entity, partialTicks);
    }

    @Override
    public void render(LivingEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        model = game.getModel();
        old.render(entity, yaw, partialTicks, pose, buffers, light);
        shadowStrength = ((Old) old).mcc$shadowStrength();
    }

    @Override
    protected float getShadowRadius(LivingEntity entity) {
        return ((Old) old).mcc$shadowRadius(entity);
    }

    @Override
    public boolean mcc$shadowAndFire(Entity entity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        return ((Old) old).mcc$shadowAndFire(entity, partialTicks, pose, buffers, light);
    }
}
