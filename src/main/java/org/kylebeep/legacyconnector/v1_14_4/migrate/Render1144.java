package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.14's block entity renderer drew in the GL model-view space of the camera: {@code render(te, x, y, z, partialTicks, destroyStage)} with {@code x, y, z} the
 * block's position relative to the camera, and the mod's own {@code pushMatrix(); translated(x + .5, ...)}. 1.15 hands the renderer a {@code PoseStack}
 * already at the block. A 1.14.4 class that overrides the old method gets the 1.15 one (a {@code self:} row of forward/1.14.4/mc-bridges.tsv), which runs
 * the old method with the pose multiplied onto the model-view matrix of the fixed-function emulation of the 1.16.5 lane and the position (0, 0, 0), so
 * the mod's translation lands at the block. The destroy stage is -1 (1.15 draws the breaking overlay itself).
 */
public final class Render1144 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.14.4");
    private static final java.util.Set<String> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Render1144() {}

    /** 1.14's {@code debugRenderer.shouldRender()}: whether the chunk border view is on (the game only answers that while switching it). */
    public static boolean shouldRenderDebug(net.minecraft.client.renderer.debug.DebugRenderer renderer) {
        renderer.switchRenderChunkborder();
        return renderer.switchRenderChunkborder();
    }

    private static int light = 0xF000F0;

    /** The packed light of the renderer running now, for the draws 1.14 lit by the current lightmap coordinates; full bright outside one (a GUI). */
    static int light() {
        return light;
    }

    /** A 1.14.4 block entity renderer class (its {@code render(te, x, y, z, partialTicks, destroyStage)} override). */
    public interface OldBlockEntityRenderer {
        void render(BlockEntity blockEntity, double x, double y, double z, float partialTicks, int destroyStage);
    }

    /** The 1.15 {@code render(te, partialTicks, pose, buffers, light, overlay)} of a 1.14.4 renderer. */
    public static void blockEntityRender(Object renderer, BlockEntity blockEntity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(renderer instanceof OldBlockEntityRenderer old)) return;
        int before = Render1144.light;
        Render1144.light = light;
        Render1165.pushMatrix();
        try {
            Render1165.multMatrix(pose.last().pose());
            WorldGl1144.run(() -> old.render(blockEntity, 0.0, 0.0, 0.0, partialTicks, -1));
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(renderer.getClass().getName())) LOG.error("1.14.4 block entity renderer {} failed (logged once)", renderer.getClass().getName(), e);
        } finally {
            Render1144.light = before;
            Render1165.popMatrix();
        }
    }

    // ------------------------------------------------------------------ entity renderers

    /** A 1.14.4 entity renderer class (its {@code render(entity, x, y, z, yaw, partialTicks)} override). */
    public interface OldEntityRenderer {
        void render(net.minecraft.world.entity.Entity entity, double x, double y, double z, float yaw, float partialTicks);
    }

    /** The same for a {@code LivingEntityRenderer} subclass (javac's bridge has the erasure {@code LivingEntity}). */
    public interface OldLivingRenderer {
        void render(net.minecraft.world.entity.LivingEntity entity, double x, double y, double z, float yaw, float partialTicks);
    }

    /** The same for a {@code MobRenderer} subclass (erasure {@code Mob}). */
    public interface OldMobRenderer {
        void render(net.minecraft.world.entity.Mob entity, double x, double y, double z, float yaw, float partialTicks);
    }

    /** The 1.15 arguments of the entity render running now on this thread, for the old method's super call ({@link #superEntityRender}). */
    private record EntityPass(MultiBufferSource buffers, int light, org.joml.Matrix4f base) {}

    private static final ThreadLocal<EntityPass> ENTITY_PASS = new ThreadLocal<>();

    /** The 1.15 {@code render(entity, yaw, partialTicks, pose, buffers, light)} of a 1.14.4 renderer: the old method at (0, 0, 0) with the pose on the model-view. */
    public static void entityRender(Object renderer, net.minecraft.world.entity.Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(renderer instanceof OldEntityRenderer old)) return;
        entityPass(renderer, pose, buffers, light, () -> old.render(entity, 0.0, 0.0, 0.0, yaw, partialTicks));
        secondPass(renderer, entity, yaw, partialTicks, pose, light);
    }

    /** A 1.14.4 renderer that overrides {@code renderSecondPass}: the game ran it after all entities, when {@code hasSecondPass()} said so (up to 1.14). */
    public interface OldSecondPass {
        default boolean hasSecondPass() {
            return false;
        }

        void renderSecondPass(net.minecraft.world.entity.Entity entity, double x, double y, double z, float yaw, float partialTicks);
    }

    private static void secondPass(Object renderer, net.minecraft.world.entity.Entity entity, float yaw, float partialTicks, PoseStack pose, int light) {
        if (!(renderer instanceof OldSecondPass old) || !old.hasSecondPass()) return;
        org.kylebeep.legacyconnector.client.SecondPasses.add(entity, pose,
                (p, buffers) -> entityPass(renderer, p, buffers, light, () -> old.renderSecondPass(entity, 0.0, 0.0, 0.0, yaw, partialTicks)));
    }

    /** {@code dispatcher.hasSecondPass(entity)}. */
    public static boolean hasSecondPass(Object dispatcher, net.minecraft.world.entity.Entity entity) {
        return ((net.minecraft.client.renderer.entity.EntityRenderDispatcher) dispatcher).getRenderer(entity) instanceof OldSecondPass old && old.hasSecondPass();
    }

    /** {@code dispatcher.renderSecondPass(entity, partialTicks)}: now, relative to the camera. */
    public static void renderSecondPass(Object dispatcher, net.minecraft.world.entity.Entity entity, float partialTicks) {
        if (!(((net.minecraft.client.renderer.entity.EntityRenderDispatcher) dispatcher).getRenderer(entity) instanceof OldSecondPass old)) return;
        old.renderSecondPass(entity, net.minecraft.util.Mth.lerp(partialTicks, entity.xOld, entity.getX()) - Draw1144.cameraX(),
                net.minecraft.util.Mth.lerp(partialTicks, entity.yOld, entity.getY()) - Draw1144.cameraY(),
                net.minecraft.util.Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - Draw1144.cameraZ(),
                net.minecraft.util.Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()), partialTicks);
    }

    /** {@link #entityRender} for a 1.14.4 {@code LivingEntityRenderer} subclass (the new method is the {@code Entity} one all renderers are called through). */
    public static void livingRender(Object renderer, net.minecraft.world.entity.Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        if (renderer instanceof OldLivingRenderer old && entity instanceof net.minecraft.world.entity.LivingEntity living)
            entityPass(renderer, pose, buffers, light, () -> old.render(living, 0.0, 0.0, 0.0, yaw, partialTicks));
        secondPass(renderer, entity, yaw, partialTicks, pose, light);
    }

    /** {@link #entityRender} for a 1.14.4 {@code MobRenderer} subclass. */
    public static void mobRender(Object renderer, net.minecraft.world.entity.Entity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        if (renderer instanceof OldMobRenderer old && entity instanceof net.minecraft.world.entity.Mob mob)
            entityPass(renderer, pose, buffers, light, () -> old.render(mob, 0.0, 0.0, 0.0, yaw, partialTicks));
        secondPass(renderer, entity, yaw, partialTicks, pose, light);
    }

    private static void entityPass(Object renderer, PoseStack pose, MultiBufferSource buffers, int light, Runnable old) {
        EntityPass outer = ENTITY_PASS.get();
        int before = Render1144.light;
        Render1144.light = light;
        ENTITY_PASS.set(new EntityPass(buffers, light, new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix())));
        Render1165.pushMatrix();
        try {
            Render1165.multMatrix(pose.last().pose());
            WorldGl1144.run(old);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(renderer.getClass().getName())) LOG.error("1.14.4 entity renderer {} failed (logged once)", renderer.getClass().getName(), e);
        } finally {
            Render1165.popMatrix();
            ENTITY_PASS.set(outer);
            Render1144.light = before;
        }
    }

    /**
     * {@code super.render(entity, x, y, z, yaw, partialTicks)} in a 1.14.4 renderer whose parent is Minecraft's: the parent's 1.21.1 {@code render} (which draws
     * the model, its layers, the name) at (x, y, z) in the matrix the mod set up, called as a super call of the mod's class that extends Minecraft's renderer.
     * Outside such a call (no pass on this thread) it does nothing.
     */
    public static void superEntityRender(Object renderer, net.minecraft.world.entity.Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        EntityPass pass = ENTITY_PASS.get();
        if (pass == null) return;
        var gl = WorldGl1144.now();
        Class<?> caller = renderer.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.minecraft.")) caller = caller.getSuperclass();
        try {
            java.lang.invoke.MethodHandle h = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superMethod(renderer, caller.getName().replace('.', '/'), "render",
                    java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.entity.Entity.class, float.class, float.class, PoseStack.class,
                            MultiBufferSource.class, int.class));
            if (h != null) {
                PoseStack pose = passPose(pass);
                pose.translate(x, y, z);
                h.invoke(entity, yaw, partialTicks, pose, pass.buffers(), pass.light());
            }
        } catch (Throwable t) {
            if (FAILED.add(caller.getName() + ".super")) LOG.error("1.14.4 entity renderer {}: super.render failed (logged once)", caller.getName(), t);
        } finally {
            gl.restore();
        }
    }

    /** The model-view as the mod has it now, as the pose the pass's buffers are drawn with (they are flushed in the model-view the pass began with). */
    private static PoseStack passPose(EntityPass pass) {
        PoseStack pose = new PoseStack();
        pose.mulPose(new org.joml.Matrix4f(pass.base()).invert().mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()));
        return pose;
    }

    /**
     * Runs {@code old}, a part of a 1.14.4 renderer (its name tag, its model) that 1.21.1 calls with a pose, with that pose on the model-view. Inside the
     * render method of a 1.14.4 renderer the model-view holds a pose already, which {@code pose} includes.
     */
    static void posed(Object renderer, PoseStack pose, MultiBufferSource buffers, int light, Runnable old) {
        EntityPass outer = ENTITY_PASS.get();
        org.joml.Matrix4f now = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
        org.joml.Matrix4f base = outer != null ? outer.base() : now;
        int before = Render1144.light;
        Render1144.light = light;
        ENTITY_PASS.set(new EntityPass(buffers, light, base));
        Render1165.pushMatrix();
        try {
            if (outer != null) Render1165.multMatrix(new org.joml.Matrix4f(now).invert().mul(base));
            Render1165.multMatrix(pose.last().pose());
            WorldGl1144.run(old);
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(renderer.getClass().getName())) LOG.error("1.14.4 entity renderer {} failed (logged once)", renderer.getClass().getName(), e);
        } finally {
            Render1165.popMatrix();
            ENTITY_PASS.set(outer);
            Render1144.light = before;
        }
    }

    /** The model-view that the poses the game hands to a model start from: that of the render pass running now, or the current one. */
    static org.joml.Matrix4f poseRoot() {
        EntityPass pass = ENTITY_PASS.get();
        return pass != null ? pass.base() : new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
    }

    /** The render pass running now, to tell whether another one began since (null: none). */
    static Object renderPass() {
        return ENTITY_PASS.get();
    }

    /** What a 1.14.4 renderer has the game draw: a pose at the place in the mod's matrix, the buffers and the light. */
    interface Drawing {
        void draw(PoseStack pose, MultiBufferSource buffers, int light);
    }

    /**
     * Draws at (x, y, z) in the matrix the mod set up: inside a 1.14.4 renderer into the buffers its render call brought, as the game's own renderers do,
     * elsewhere at once.
     */
    static void emit(double x, double y, double z, Drawing drawing) {
        EntityPass pass = ENTITY_PASS.get();
        PoseStack pose = pass != null ? passPose(pass) : new PoseStack();
        pose.translate(x, y, z);
        if (pass != null) WorldGl1144.kept(() -> drawing.draw(pose, pass.buffers(), pass.light()));
        else immediate(buffers -> drawing.draw(pose, buffers, light));
    }

    /**
     * Draws through the game's buffers in the model-view the mod set up and flushes them. Poses given to {@code draw} start at that model-view, also when
     * the caller is a 1.14.4 renderer with a pass of its own.
     */
    static void immediate(java.util.function.Consumer<MultiBufferSource> draw) {
        MultiBufferSource.BufferSource buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
        EntityPass outer = ENTITY_PASS.get();
        ENTITY_PASS.set(new EntityPass(buffers, light, new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix())));
        try {
            WorldGl1144.kept(() -> draw.accept(buffers));
            flush(buffers);
        } finally {
            ENTITY_PASS.set(outer);
        }
    }

    /**
     * Draws what the buffers hold. A render type unbinds the overlay and light textures (units 1 and 2) when it is done; the mod's own GL drawing goes on
     * after this call with the light texture it had, so both are put back (without them the mod's next draw would be black).
     */
    static void flush(MultiBufferSource.BufferSource buffers) {
        int overlay = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(1), lightmap = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(2);
        try {
            WorldGl1144.kept(buffers::endBatch);
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(1, overlay);
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(2, lightmap);
        }
    }

    // ------------------------------------------------------------------ layers of living entity renderers

    /** A 1.14.4 render layer class (its {@code render(entity, limbSwing, amount, partialTicks, age, headYaw, headPitch, scale)}). */
    public interface OldLayer {
        void render(net.minecraft.world.entity.Entity entity, float limbSwing, float limbSwingAmount, float partialTicks, float age, float headYaw, float headPitch, float scale);
    }

    /** A 1.14.4 layer that says whether it turns red with a hurt entity ({@code colorsOnDamage()}). */
    public interface DamageLayer {
        boolean colorsOnDamage();
    }

    /**
     * The red of a hurt entity as a vertex colour: 1.14 mixed three tenths of red into the texture, which a colour does exactly for green and blue (the
     * immediate draws have no overlay texture).
     */
    private static final int HURT = 0xFFFFB2B2;

    private static int layerColor = -1;

    /** The vertex colour of a model drawn at once: white, or the red of the hurt entity whose layer draws now. */
    static int layerColor() {
        return layerColor;
    }

    private static int colorOf(Object layer, net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.LivingEntity living && (living.hurtTime > 0 || living.deathTime > 0)
                && layer instanceof DamageLayer own && own.colorsOnDamage() ? HURT : -1;
    }

    /** The 1.21.1 {@code render(pose, buffers, light, entity, 6 floats)} of a 1.14.4 layer: the old method with the layer's pose on the model-view. */
    public static void layerRender(Object layer, PoseStack pose, MultiBufferSource buffers, int light, net.minecraft.world.entity.Entity entity, float limbSwing,
            float limbSwingAmount, float partialTicks, float age, float headYaw, float headPitch) {
        if (!(layer instanceof OldLayer old)) return;
        EntityPass pass = ENTITY_PASS.get();
        int before = Render1144.light, colorBefore = layerColor;
        Render1144.light = light;
        Render1165.pushMatrix();
        try {
            // inside a 1.14.4 renderer the model-view already holds that renderer's pose; the layer's pose includes it
            if (pass != null) Render1165.multMatrix(new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).invert().mul(pass.base()));
            Render1165.multMatrix(pose.last().pose());
            layerColor = colorOf(layer, entity);
            WorldGl1144.run(() -> old.render(entity, limbSwing, limbSwingAmount, partialTicks, age, headYaw, headPitch, Model1144.SCALE));
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(layer.getClass().getName())) LOG.error("1.14.4 render layer {} failed (logged once)", layer.getClass().getName(), e);
        } finally {
            layerColor = colorBefore;
            Render1144.light = before;
            Render1165.popMatrix();
        }
    }

    /** {@code layer.bindTexture(location)}: the texture the next draw samples. */
    public static void layerBindTexture(Object layer, net.minecraft.resources.Identifier location) {
        net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(location).bind();
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, location);
    }

    /** {@code layer.setLightColor(entity)}: 1.14 reset the lightmap coordinates after a glowing layer; each draw carries its own here. */
    public static void layerLightColor(Object layer, net.minecraft.world.entity.Entity entity) {}

    // ------------------------------------------------------------------ item renderers (TEISR): renderByItem(stack)

    /** A 1.14.4 item renderer class (its {@code renderByItem(stack)} override). */
    public interface OldItemRenderer {
        void renderByItem(net.minecraft.world.item.ItemStack stack);
    }

    private record ItemPass(net.minecraft.world.item.ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {}

    private static final ThreadLocal<ItemPass> ITEM_PASS = new ThreadLocal<>();

    /** The 1.21.1 {@code renderByItem(stack, context, pose, buffers, light, overlay)} of a 1.14.4 item renderer. */
    public static void itemRender(Object renderer, net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ItemDisplayContext context, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        if (!(renderer instanceof OldItemRenderer old)) return;
        ItemPass outer = ITEM_PASS.get();
        int before = Render1144.light;
        Render1144.light = light;
        ITEM_PASS.set(new ItemPass(context, pose, buffers, light, overlay));
        Render1165.pushMatrix();
        try {
            Render1165.multMatrix(pose.last().pose());
            Runnable draw = () -> WorldGl1144.run(() -> old.renderByItem(stack));
            // 1.14 lit slots from other directions, and the mod draws under its own matrices
            if (context == net.minecraft.world.item.ItemDisplayContext.GUI && buffers instanceof MultiBufferSource.BufferSource batch) {
                org.kylebeep.legacyconnector.v1_7_10.client.SlotLight.withOldShaderLights(() -> flush(batch), draw);
            } else draw.run();
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(renderer.getClass().getName())) LOG.error("1.14.4 item renderer {} failed (logged once)", renderer.getClass().getName(), e);
        } finally {
            Render1165.popMatrix();
            ITEM_PASS.set(outer);
            Render1144.light = before;
        }
    }

    /** {@code super.renderByItem(stack)} (the chest, bed, shield, ... of the game's own renderer) and calls of it on the game's renderer. */
    public static void vanillaRenderByItem(net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer, net.minecraft.world.item.ItemStack stack) {
        net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer game = net.minecraft.client.Minecraft.getInstance().getItemRenderer().getBlockEntityRenderer();
        ItemPass pass = ITEM_PASS.get();
        if (pass != null) {
            WorldGl1144.kept(() -> game.renderByItem(stack, pass.context(), pass.pose(), pass.buffers(), pass.light(), pass.overlay()));
            return;
        }
        immediate(buffers ->
                game.renderByItem(stack, net.minecraft.world.item.ItemDisplayContext.NONE, new PoseStack(), buffers, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY));
    }

    // ------------------------------------------------------------------ EntityRenderDispatcher.playerRotY / playerRotX (1.15: the camera's orientation)

    public static float playerRotY(Object dispatcher) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
    }

    public static float playerRotX(Object dispatcher) {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getXRot();
    }

    /** 1.14 renderers set the angles before drawing a name or an item; the camera owns them now. */
    public static void setPlayerRot(Object dispatcher, float value) {}

    // ------------------------------------------------------------------ members of the 1.14 renderers

    /** {@code renderer.solidRender} (1.14: the entity is drawn a second time as its team outline; the outline is a buffer of its own now). */
    public static boolean solidRender(Object renderer) {
        return false;
    }

    public static void setSolidRender(Object renderer, boolean value) {}

    /** {@code renderer.bindTexture(entity)}: the entity's own texture for the next draw; false when it has none. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean bindEntityTexture(net.minecraft.client.renderer.entity.EntityRenderer renderer, net.minecraft.world.entity.Entity entity) {
        net.minecraft.resources.Identifier location = renderer.getTextureLocation(entity);
        if (location == null) return false;
        layerBindTexture(renderer, location);
        return true;
    }

    /** {@code entity.getLightColor()}: the entity's own answer if it has one ({@link EntityLight1144}), else {@link #superLightColor}. */
    public static int entityLightColor(net.minecraft.world.entity.Entity entity) {
        return entity instanceof EntityLight1144 own ? own.getLightColor() : superLightColor(entity);
    }

    /** {@code super.getLightColor()}: the packed light at the entity's eyes, 0 where the chunk is not loaded. */
    public static int superLightColor(net.minecraft.world.entity.Entity entity) {
        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
        return entity.level().hasChunkAt(pos) ? net.minecraft.client.renderer.LevelRenderer.getLightColor(entity.level(), pos) : 0;
    }

    /** A mod draws an item entity itself: {@code itemRenderer.render(entity, x, y, z, yaw, partialTicks)} in the model-view it set up. */
    public static void renderItemEntity(net.minecraft.client.renderer.entity.ItemEntityRenderer renderer, net.minecraft.world.entity.item.ItemEntity entity,
            double x, double y, double z, float yaw, float partialTicks) {
        PoseStack pose = new PoseStack();
        pose.translate(x, y, z);
        immediate(buffers -> renderer.render(entity, yaw, partialTicks, pose, buffers, entityLightColor(entity)));
    }

    /** {@code BlockEntityRenderer.BREAKING_LOCATIONS}: the ten breaking stages. The destroy stage is always -1 here ({@link #blockEntityRender}). */
    public static net.minecraft.resources.Identifier[] breakingLocations() {
        net.minecraft.resources.Identifier[] out = new net.minecraft.resources.Identifier[10];
        for (int i = 0; i < out.length; i++) out[i] = net.minecraft.resources.Identifier.withDefaultNamespace("textures/block/destroy_stage_" + i + ".png");
        return out;
    }

    /**
     * Forge 28's {@code OBJLoader.addDomain(domain)} let the domain's files name {@code .obj} models. A model file that names the OBJ loader needs no
     * permission now, and a blockstate that names an {@code .obj} file gets a model file when the jar is translated (ForgeBlockstates1144).
     */
    public static void objDomain(org.kylebeep.legacyconnector.v1_16_5.client.model.obj.OBJLoader1165 loader, String domain) {}

    /** {@code new FrustumCuller()}: the camera's view of the current matrices ({@code prepare(x, y, z)} moves it to the camera, as in 1.14). */
    public static net.minecraft.client.renderer.culling.Frustum frustum() {
        return new net.minecraft.client.renderer.culling.Frustum(new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()),
                new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix()));
    }

    /** A 1.14.4 living renderer class with its own {@code scale(entity, partialTicks)}. */
    public interface OldScale {
        void scale(net.minecraft.world.entity.LivingEntity entity, float partialTicks);
    }

    private static final ThreadLocal<PoseStack> SCALE_POSE = new ThreadLocal<>();

    /** The 1.15 {@code scale(entity, pose, partialTicks)}: what the old method did to the GL matrix is done to the pose. */
    public static void scale(Object renderer, net.minecraft.world.entity.LivingEntity entity, PoseStack pose, float partialTicks) {
        if (!(renderer instanceof OldScale old)) return;
        PoseStack outer = SCALE_POSE.get();
        SCALE_POSE.set(pose);
        org.joml.Matrix4f change = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).invert();
        Render1165.pushMatrix();
        try {
            old.scale(entity, partialTicks);
            change.mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
        } finally {
            Render1165.popMatrix();
            SCALE_POSE.set(outer);
        }
        pose.mulPose(change);
    }

    /** {@code super.scale(entity, partialTicks)}: the parent's 1.21.1 {@code scale} on the pose being scaled. */
    public static void superScale(Object renderer, net.minecraft.world.entity.LivingEntity entity, float partialTicks) {
        PoseStack pose = SCALE_POSE.get();
        if (pose == null) return;
        Class<?> caller = renderer.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.minecraft.")) caller = caller.getSuperclass();
        try {
            java.lang.invoke.MethodHandle h = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superMethod(renderer, caller.getName().replace('.', '/'), "scale",
                    java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.entity.LivingEntity.class, PoseStack.class, float.class));
            if (h != null) h.invoke(entity, pose, partialTicks);
        } catch (Throwable t) {
            if (FAILED.add(caller.getName() + ".scale")) LOG.error("1.14.4 entity renderer {}: super.scale failed (logged once)", caller.getName(), t);
        }
    }

    /** A call of {@code renderer.scale(entity, partialTicks)} from the mod's own render method: its override, else what Minecraft's does to the pose. */
    public static void callScale(net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> renderer, net.minecraft.world.entity.LivingEntity entity, float partialTicks) {
        if (renderer instanceof OldScale old) old.scale(entity, partialTicks);
        else superScale(renderer, entity, partialTicks);
    }

    /** {@code renderer.getTeamColor(entity)}: the outline colour of its team, white without one. */
    public static int teamColor(Object renderer, net.minecraft.world.entity.Entity entity) {
        return entity.getTeamColor();
    }

    /** {@code gameRenderer.resetFogColor(black)}: the fixed-function fog colour; the game sets its fog colour for each frame itself. */
    public static void resetFogColor(net.minecraft.client.renderer.GameRenderer renderer, boolean black) {}

    /** {@code gameRenderer.turnOnLightLayer()} (MCP {@code enableLightmap}). */
    public static void turnOnLightLayer(net.minecraft.client.renderer.GameRenderer renderer) {
        renderer.lightTexture().turnOnLightLayer();
    }

    /** {@code gameRenderer.turnOffLightLayer()} (MCP {@code disableLightmap}): what is drawn next is full bright. */
    public static void turnOffLightLayer(net.minecraft.client.renderer.GameRenderer renderer) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.turnOffLightLayer(renderer.lightTexture());
    }

    public static org.joml.Vector3f copyVector(org.joml.Vector3f v) {
        return new org.joml.Vector3f(v);
    }

    /** 1.14's {@code vector.normalize()}: a vector without a length stays as it is. */
    public static void normalizeVector(org.joml.Vector3f v) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.MathFacade1192.v3Normalize(v);
    }
}
