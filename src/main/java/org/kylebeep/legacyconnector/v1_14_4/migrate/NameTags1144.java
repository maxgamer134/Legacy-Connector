package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Client1152;

/**
 * 1.14's name tags: {@code renderName(entity, x, y, z)} (the tag when the entity shows one) and {@code renderNameTag(entity, text, x, y, z, distance)},
 * drawn at a place in the matrix the mod set up. 1.15 merged the first into {@code render} and gave the second a pose and a buffer source.
 */
public final class NameTags1144 {
    private NameTags1144() {}

    /** A 1.14.4 renderer that overrides {@code renderNameTag(entity, text, x, y, z, distance)} (a different text or place). */
    public interface OldNameTag {
        void renderNameTag(Entity entity, String text, double x, double y, double z, int distance);
    }

    /** A 1.14.4 renderer that overrides {@code renderName(entity, x, y, z)}. */
    public interface OldName {
        void renderName(Entity entity, double x, double y, double z);
    }

    /** The game's render is at the name of an entity whose renderer has a {@code renderName} of its own. */
    public static void ownName(OldName renderer, Entity entity, PoseStack pose, MultiBufferSource buffers, int light) {
        Render1144.posed(renderer, pose, buffers, light, () -> renderer.renderName(entity, 0.0, 0.0, 0.0));
    }

    /** The distance 1.14 passed for every name. */
    private static final int DISTANCE = 64;

    /** Built on first use: a Minecraft class loaded by this helper's own initialiser could not be mixed into any more (HelperStaticInitTest). */
    private static final class Handles {
        static final MethodHandle SHOULD_SHOW = virtual("shouldShowName", MethodType.methodType(boolean.class, Entity.class));
        static final MethodHandle NAME_TAG = virtual("renderNameTag", MethodType.methodType(void.class, Entity.class, Component.class, PoseStack.class,
                MultiBufferSource.class, int.class, float.class));

        private static MethodHandle virtual(String name, MethodType type) {
            try {
                return MethodHandles.privateLookupIn(EntityRenderer.class, MethodHandles.lookup()).findVirtual(EntityRenderer.class, name, type);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("EntityRenderer." + name + type, e);
            }
        }
    }

    /** The 1.21.1 {@code renderNameTag} of a renderer with an old override: the old method at (0, 0, 0) with the pose on the model-view. */
    public static void entityNameTag(Object renderer, Entity entity, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTicks) {
        if (renderer instanceof OldNameTag old) {
            Render1144.posed(renderer, pose, buffers, light, () -> old.renderNameTag(entity, Client1152.nameText(name), 0.0, 0.0, 0.0, DISTANCE));
        }
    }

    /** {@code renderer.renderName(entity, x, y, z)}: the entity's name, when the renderer shows it. */
    public static void renderName(Object renderer, Entity entity, double x, double y, double z) {
        if (!(renderer instanceof EntityRenderer<?> r) || !shows(r, entity)) return;
        draw(r, entity, entity.getDisplayName(), x, y, z, DISTANCE);
    }

    /** {@code renderer.renderNameTag(entity, text, x, y, z, distance)}: the renderer's own form of the tag, a mod's override included. */
    public static void renderNameTag(Object renderer, Entity entity, String text, double x, double y, double z, int distance) {
        if (renderer instanceof EntityRenderer<?> r) draw(r, entity, text(text), x, y, z, distance);
    }

    /** {@code renderer.renderNameTags(entity, x, y, z, text, distanceSqr)}: the tag, to which only the player renderer added a line (it still does). */
    public static void renderNameTags(Object renderer, Entity entity, double x, double y, double z, String text, double distanceSqr) {
        renderNameTag(renderer, entity, text, x, y, z, DISTANCE);
    }

    /** {@code super.renderNameTag(entity, text, x, y, z, distance)} of a mod's renderer: the game's tag. */
    public static void superNameTag(Object renderer, Entity entity, String text, double x, double y, double z, int distance) {
        if (tooFar(entity, distance)) return;
        Render1144.emit(x, y, z, (pose, buffers, light) -> Renderers1144.superCall(renderer, "renderNameTag", Handles.NAME_TAG.type().dropParameterTypes(0, 1),
                entity, text(text), pose, buffers, light, Client1152.frame()));
    }

    /** {@code super.renderNameTags(entity, x, y, z, text, distanceSqr)}. */
    public static void superNameTags(Object renderer, Entity entity, double x, double y, double z, String text, double distanceSqr) {
        superNameTag(renderer, entity, text, x, y, z, DISTANCE);
    }

    /** {@code blockEntityRenderer.renderNameTag(te, text, x, y, z, distance)}: the text above the block, within that distance of the camera. */
    public static void blockEntityNameTag(Object renderer, BlockEntity blockEntity, String text, double x, double y, double z, int distance) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        if (camera.position().distanceToSqr(Vec3.atCenterOf(blockEntity.getBlockPos())) > (double) distance * distance) return;
        Renderers1144.nameTag(mc.font, text, (float) x + 0.5F, (float) y + 1.5F, (float) z + 0.5F, 0, camera.yRot(), camera.xRot(), false);
    }

    private static Component text(String text) {
        return Component.literal(text == null ? "" : text);
    }

    private static boolean tooFar(Entity entity, int distance) {
        return Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(entity) > (double) distance * distance;
    }

    private static void draw(EntityRenderer<?> renderer, Entity entity, Component name, double x, double y, double z, int distance) {
        if (tooFar(entity, distance)) return;
        Render1144.emit(x, y, z, (pose, buffers, light) -> {
            try {
                Handles.NAME_TAG.invoke(renderer, entity, name, pose, buffers, light, Client1152.frame());
            } catch (Throwable t) {
                throw unchecked(t);
            }
        });
    }

    private static boolean shows(EntityRenderer<?> renderer, Entity entity) {
        try {
            return (boolean) Handles.SHOULD_SHOW.invoke(renderer, entity);
        } catch (Throwable t) {
            throw unchecked(t);
        }
    }

    /** The renderer's own failure as it was: the pass around the mod's render method reports it. */
    static RuntimeException unchecked(Throwable t) {
        if (t instanceof Error e) throw e;
        return t instanceof RuntimeException r ? r : new IllegalStateException(t);
    }
}
