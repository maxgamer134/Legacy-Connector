package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.v1_16_5.client.DisplayLists1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClientWorld1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Projection1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Calls of 1.14's renderers and render hooks that 1.15 gave a pose or a buffer source (forward/1.14.4/mc-calls.tsv). They drew at once in the GL model-view
 * the mod had set up, so each draws through the game's buffers with a pose of its own and flushes them before it returns ({@link Draw1144}).
 */
public final class Renderers1144 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.14.4");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private Renderers1144() {}

    private static void drawn(Consumer<MultiBufferSource> draw) {
        Render1144.immediate(draw);
    }

    private static PoseStack at(double x, double y, double z) {
        PoseStack pose = new PoseStack();
        pose.translate(x, y, z);
        return pose;
    }

    // ------------------------------------------------------------------ Forge hooks

    /** {@code ForgeHooksClient.handleCameraTransforms(model, type, leftHand)}: the display transform goes onto the GL matrix. */
    public static BakedModel handleCameraTransforms(BakedModel model, ItemDisplayContext type, boolean leftHand) {
        PoseStack pose = new PoseStack();
        BakedModel transformed = ClientHooks.handleCameraTransforms(pose, model, type, leftHand);
        Render1165.multMatrix(pose.last().pose());
        return transformed;
    }

    /** {@code MinecraftForgeClient.getRenderLayer()}: the layer being meshed on this thread, null outside of that (items, breaking). */
    public static BlockLayer1144 getRenderLayer() {
        RenderType type = Render1182.currentLayer();
        if (type == null) return null;
        return type == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.tripwire() ? BlockLayer1144.TRANSLUCENT : LayersClient1144.layer(type);
    }

    /** {@code ForgeHooksClient.setRenderLayer(layer)}, which mods that mesh blocks themselves set around their calls. */
    public static void setRenderLayer(BlockLayer1144 layer) {
        Render1182.setLayer(layer == null ? null : LayersClient1144.type(layer));
    }

    // RenderPlayerEvent / RenderLivingEvent getX, getY, getZ: where the entity is drawn, seen from the camera (since 1.15 the pose stands there)

    private static Vector3f place(PoseStack pose) {
        return pose.last().pose().getTranslation(new Vector3f());
    }

    public static double playerX(RenderPlayerEvent event) {
        return place(event.getPoseStack()).x;
    }

    public static double playerY(RenderPlayerEvent event) {
        return place(event.getPoseStack()).y;
    }

    public static double playerZ(RenderPlayerEvent event) {
        return place(event.getPoseStack()).z;
    }

    public static double livingX(RenderLivingEvent<?, ?> event) {
        return place(event.getPoseStack()).x;
    }

    public static double livingY(RenderLivingEvent<?, ?> event) {
        return place(event.getPoseStack()).y;
    }

    public static double livingZ(RenderLivingEvent<?, ?> event) {
        return place(event.getPoseStack()).z;
    }

    // ------------------------------------------------------------------ block entity renderers

    /** {@code renderer.render(te, x, y, z, partialTicks, destroyStage)} on any renderer: a 1.14.4 one gets there through its 1.15 method ({@link Render1144}). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void render(BlockEntityRenderer renderer, BlockEntity blockEntity, double x, double y, double z, float partialTicks, int destroyStage) {
        int light = blockEntity != null && blockEntity.getLevel() != null
                ? net.minecraft.client.renderer.LevelRenderer.getLightColor(blockEntity.getLevel(), blockEntity.getBlockPos()) : Render1144.light();
        drawn(buffers -> renderer.render(blockEntity, partialTicks, at(x, y, z), buffers, light, OverlayTexture.NO_OVERLAY));
    }

    /** The same call on the class a mod's block entity renderer extends (a call row's receiver is the call's owner). */
    public static void render(org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntityRenderer1165<?> renderer, BlockEntity blockEntity, double x, double y,
            double z, float partialTicks, int destroyStage) {
        render((BlockEntityRenderer<?>) renderer, blockEntity, x, y, z, partialTicks, destroyStage);
    }

    /** {@code super.render(...)} of a renderer that extends the base class: 1.14's drew the name of a named block entity the player looks at. */
    public static void superBlockEntityRender(Object renderer, BlockEntity blockEntity, double x, double y, double z, float partialTicks, int destroyStage) {
        if (!(blockEntity instanceof Nameable named)) return;
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(blockEntity.getBlockPos())) return;
        Camera camera = mc.gameRenderer.getMainCamera();
        if (camera.position().distanceToSqr(Vec3.atCenterOf(blockEntity.getBlockPos())) > 12 * 12) return;
        nameTag(mc.font, named.getDisplayName().getString(), (float) x + 0.5F, (float) y + 1.5F, (float) z + 0.5F, 0, camera.yRot(), camera.xRot(), false);
    }

    private record BlockEntityPass(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {}

    private static final ThreadLocal<BlockEntityPass> BLOCK_ENTITY_PASS = new ThreadLocal<>();

    /** The 1.15 render of a 1.14.4 renderer that extends one of the game's own ({@code ChestRenderer}); its super call finds the arguments again. */
    public static void vanillaBlockEntityRender(Object renderer, BlockEntity blockEntity, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockEntityPass outer = BLOCK_ENTITY_PASS.get();
        BLOCK_ENTITY_PASS.set(new BlockEntityPass(pose, buffers, light, overlay));
        try {
            Render1144.blockEntityRender(renderer, blockEntity, partialTicks, pose, buffers, light, overlay);
        } finally {
            BLOCK_ENTITY_PASS.set(outer);
        }
    }

    /** {@code super.render(te, x, y, z, partialTicks, destroyStage)} in such a renderer: the game's own drawing. */
    public static void superVanillaRender(Object renderer, BlockEntity blockEntity, double x, double y, double z, float partialTicks, int destroyStage) {
        BlockEntityPass pass = BLOCK_ENTITY_PASS.get();
        if (pass == null) return;
        WorldGl1144.kept(() -> superCall(renderer, "render",
                MethodType.methodType(void.class, BlockEntity.class, float.class, PoseStack.class, MultiBufferSource.class, int.class, int.class),
                blockEntity, partialTicks, pass.pose(), pass.buffers(), pass.light(), pass.overlay()));
    }

    /** {@code new ChestRenderer()}: 1.17 builds the game's renderers from a context. */
    public static BlockEntityRendererProvider.Context context() {
        return Render1165.blockEntityContext(null);
    }

    /** {@code super.<name>(arguments)} of the mod's class that extends the game's. */
    static void superCall(Object renderer, String name, MethodType type, Object... arguments) {
        Class<?> caller = renderer.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.minecraft.")) caller = caller.getSuperclass();
        try {
            MethodHandle h = SuperCalls.superMethod(renderer, caller.getName().replace('.', '/'), name, type);
            if (h != null) h.invokeWithArguments(arguments);
        } catch (Throwable t) {
            if (FAILED.add(caller.getName() + "." + name)) LOG.error("1.14.4 renderer {}: super.{} failed (logged once)", caller.getName(), name, t);
        }
    }

    // ------------------------------------------------------------------ entity renderers

    /** {@code renderer.render(entity, x, y, z, yaw, partialTicks)} on any renderer, the mod's own ones included. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void render(EntityRenderer renderer, Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        drawn(buffers -> renderer.render(entity, yaw, partialTicks, at(x, y, z), buffers, Render1144.light()));
    }

    /** The same through 1.14.4's living and mob renderers, which declared the method for their own entities. */
    public static void render(net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> renderer, LivingEntity entity, double x, double y, double z,
            float yaw, float partialTicks) {
        render((EntityRenderer<?>) renderer, entity, x, y, z, yaw, partialTicks);
    }

    public static void render(net.minecraft.client.renderer.entity.MobRenderer<?, ?> renderer, net.minecraft.world.entity.Mob entity, double x, double y,
            double z, float yaw, float partialTicks) {
        render((EntityRenderer<?>) renderer, entity, x, y, z, yaw, partialTicks);
    }

    /** {@code dispatcher.xOff/yOff/zOff}: the camera's position while entities are drawn. */
    public static double xOff(Object dispatcher) {
        return Draw1144.cameraX();
    }

    public static double yOff(Object dispatcher) {
        return Draw1144.cameraY();
    }

    public static double zOff(Object dispatcher) {
        return Draw1144.cameraZ();
    }

    /** A 1.14.4 living renderer with its own {@code setupRotations(entity, age, bodyYaw, partialTicks)}. */
    public interface OldRotations {
        void setupRotations(LivingEntity entity, float age, float bodyYaw, float partialTicks);
    }

    private record Rotations(PoseStack pose, float scale) {}

    private static final ThreadLocal<Rotations> ROTATIONS = new ThreadLocal<>();

    /** The 1.21.1 {@code setupRotations}: what the old method did to the GL matrix is done to the pose. */
    public static void setupRotations(Object renderer, LivingEntity entity, PoseStack pose, float age, float bodyYaw, float partialTicks, float scale) {
        if (!(renderer instanceof OldRotations old)) return;
        Rotations outer = ROTATIONS.get();
        ROTATIONS.set(new Rotations(pose, scale));
        Matrix4f change = new Matrix4f(RenderSystem.getModelViewMatrix()).invert();
        Render1165.pushMatrix();
        try {
            old.setupRotations(entity, age, bodyYaw, partialTicks);
            change.mul(RenderSystem.getModelViewMatrix());
        } finally {
            Render1165.popMatrix();
            ROTATIONS.set(outer);
        }
        pose.mulPose(change);
    }

    /** {@code super.setupRotations(...)}: the game's rotations, put onto the GL matrix where the mod's own go. */
    public static void superSetupRotations(Object renderer, LivingEntity entity, float age, float bodyYaw, float partialTicks) {
        Rotations now = ROTATIONS.get();
        if (now == null) return;
        PoseStack pose = new PoseStack();
        superCall(renderer, "setupRotations", MethodType.methodType(void.class, LivingEntity.class, PoseStack.class, float.class, float.class, float.class, float.class),
                entity, pose, age, bodyYaw, partialTicks, now.scale());
        Render1165.multMatrix(pose.last().pose());
    }

    /** A 1.14.4 living renderer with its own {@code getOverlayColor(entity, brightness, partialTicks)} (MCP {@code getColorMultiplier}). */
    public interface OldOverlay {
        int getOverlayColor(LivingEntity entity, float brightness, float partialTicks);
    }

    /** The 1.21.1 {@code getWhiteOverlayProgress}: the white part of the old colour. A colour that is not white or grey has no counterpart here. */
    public static float whiteOverlay(Object renderer, LivingEntity entity, float partialTicks) {
        if (!(renderer instanceof OldOverlay old)) return 0.0F;
        return whiteOverlay(old.getOverlayColor(entity, entity.getLightLevelDependentMagicValue(), partialTicks));
    }

    static float whiteOverlay(int argb) {
        var tint = org.kylebeep.legacyconnector.core.client.LivingTint.of(argb);
        return tint == null ? 0.0F : tint.white() / 15.0F;
    }

    /**
     * {@code dispatcher.getRenderer(entityClass)}: 1.14 kept renderers by class and asked the superclasses for a class without one. While the renderers are
     * being built (a renderer asks for the one it extends) the game's own is made from its provider.
     */
    public static EntityRenderer<?> getRenderer(EntityRenderDispatcher dispatcher, Class<?> entityClass) {
        for (Class<?> c = entityClass; c != null && c != Entity.class && c != Object.class; c = c.getSuperclass()) {
            EntityType<?> type = ClassRenderers1144.typeOf(c);
            EntityRenderer<?> renderer = type == null ? null : dispatcher.renderers.get(type);
            // before the first build (a mod adding its layers at load complete) the model layers are not there yet: the early renderer of the type,
            // whose layers move onto the game's one, as for a 1.16 mod reading the renderers map
            if (renderer == null && type != null && dispatcher.renderers.isEmpty()) {
                renderer = org.kylebeep.legacyconnector.v1_16_5.client.EntityRenderers1165.early(dispatcher, type);
            }
            if (renderer == null && type != null) renderer = made(dispatcher, type);
            if (renderer != null) return renderer;
        }
        return null;
    }

    /** The provider {@code EntityRenderers} has for the type, or null. */
    static EntityRendererProvider<?> provider(EntityType<?> type) {
        if (type == null) return null;
        try {
            java.lang.reflect.Field providers = EntityRenderers.class.getDeclaredField("PROVIDERS");
            providers.setAccessible(true);
            return (EntityRendererProvider<?>) ((Map<?, ?>) providers.get(null)).get(type);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (FAILED.add("providers")) LOG.warn("The game's entity renderers could not be read: {}", e.toString());
            return null;
        }
    }

    private static EntityRenderer<?> made(EntityRenderDispatcher dispatcher, EntityType<?> type) {
        Minecraft mc = Minecraft.getInstance();
        try {
            var provider = provider(type);
            return provider == null ? null : provider.create(new EntityRendererProvider.Context(dispatcher, mc.getItemRenderer(), mc.getBlockRenderer(),
                    dispatcher.getItemInHandRenderer(), mc.getResourceManager(), mc.getEntityModels(), mc.font));
        } catch (RuntimeException e) {
            if (FAILED.add("renderer of " + type)) LOG.warn("The renderer of {} could not be made: {}", type, e.toString());
            return null;
        }
    }

    // ------------------------------------------------------------------ names

    /** {@code GameRenderer.renderNameTagInWorld(font, text, x, y, z, yOffset, yaw, pitch, sneaking)}: a name turned to the camera, seen through blocks unless sneaking. */
    public static void nameTag(Font font, String text, float x, float y, float z, int yOffset, float yaw, float pitch, boolean sneaking) {
        PoseStack pose = at(x, y, z);
        pose.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(pitch)).scale(-0.025F, -0.025F, 0.025F));
        Matrix4f place = pose.last().pose();
        float left = -font.width(text) / 2;
        int background = (int) (Minecraft.getInstance().options.getBackgroundOpacity(0.25F) * 255.0F) << 24;
        drawn(buffers -> {
            font.drawInBatch(text, left, yOffset, 0x20FFFFFF, false, place, buffers, sneaking ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH, background, 0xF000F0);
            if (!sneaking) font.drawInBatch(text, left, yOffset, -1, false, place, buffers, Font.DisplayMode.NORMAL, 0, 0xF000F0);
        });
    }

    // ------------------------------------------------------------------ model parts

    static void immediate(float scale, java.util.function.BiConsumer<PoseStack, VertexConsumer> draw) {
        Tesselator tesselator = Tesselator.getInstance();
        CompatBufferBuilder builder = CompatBufferBuilder.of(tesselator);
        Render1165.begin(builder, 7, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        PoseStack pose = new PoseStack();
        float unit = scale * 16.0F;
        if (unit != 1.0F) pose.scale(unit, unit, unit);
        draw.accept(pose, builder);
        DisplayLists1165.tesselatorEnd(tesselator);
    }

    /** {@code playerModel.renderCloak(scale)}: the cloak under the texture the mod bound. */
    public static void renderCloak(PlayerModel<?> model, float scale) {
        immediate(scale, (pose, out) -> model.renderCloak(pose, out, 0xF000F0, OverlayTexture.NO_OVERLAY));
    }

    /**
     * {@code cube.compile(builder, scale)}: the box' faces go into the builder the mod began. 1.14's box began and drew each face itself, so a mod may hand
     * it the tesselator's builder with no batch open (its own display list of a model part): the box is then drawn at once.
     */
    public static void compile(ModelPart.Cube cube, CompatBufferBuilder builder, float scale) {
        if (!builder.isBuilding()) {
            immediate(scale, (pose, out) -> cube.compile(pose.last(), out, 0xF000F0, OverlayTexture.NO_OVERLAY, -1));
            return;
        }
        PoseStack pose = new PoseStack();
        float unit = scale * 16.0F;
        if (unit != 1.0F) pose.scale(unit, unit, unit);
        cube.compile(pose.last(), builder, 0xF000F0, OverlayTexture.NO_OVERLAY, -1);
    }

    /** {@code cube.setId(name)}: a name for the box that only a debugger showed. */
    public static ModelPart.Cube setId(ModelPart.Cube cube, String id) {
        return cube;
    }

    // ------------------------------------------------------------------ items, maps, blocks

    /** {@code itemInHandRenderer.renderItem(entity, stack, type, leftHand)}. */
    public static void renderItem(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext type, boolean leftHand) {
        if (stack.isEmpty()) return;
        drawn(buffers -> renderer.renderItem(entity, stack, type, leftHand, new PoseStack(), buffers, Render1144.light()));
    }

    /** {@code itemRenderer.isGui3d(stack)}. */
    public static boolean isGui3d(ItemRenderer renderer, ItemStack stack) {
        BakedModel model = Draw1144.getModel(renderer, stack);
        return model != null && model.isGui3d();
    }

    /** {@code mapRenderer.render(data, hideMarkers)}. */
    public static void renderMap(MapRenderer renderer, MapItemSavedData data, boolean hideMarkers) {
        drawn(buffers -> ClientWorld1165.render(renderer, new PoseStack(), buffers, data, hideMarkers, Render1144.light()));
    }

    /** {@code blockRenderer.renderBreakingTexture(state, pos, sprite, level)}: the block's faces with that sprite, into the tesselator's buffer the mod began. */
    public static void renderBreakingTexture(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, TextureAtlasSprite sprite, BlockAndTintGetter level) {
        if (state.getRenderShape() != RenderShape.MODEL) return;
        BakedModel damaged = new Retextured(dispatcher.getBlockModel(state), sprite);
        Draw1144.renderModel(dispatcher.getModelRenderer(), level, damaged, state, pos, CompatBufferBuilder.of(Tesselator.getInstance()), true, new java.util.Random(),
                state.getSeed(pos), ModelData.EMPTY);
    }

    private static final class Retextured extends BakedModelWrapper<BakedModel> {
        private final TextureAtlasSprite sprite;

        Retextured(BakedModel model, TextureAtlasSprite sprite) {
            super(model);
            this.sprite = sprite;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return originalModel.getQuads(state, side, random).stream().map(quad -> retextured(quad, sprite)).toList();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
            return originalModel.getQuads(state, side, random, data, type).stream().map(quad -> retextured(quad, sprite)).toList();
        }
    }

    /** The quad with {@code sprite} where its own was (vertex: position 0-2, colour 3, texture 4-5, light 6, normal 7). */
    static BakedQuad retextured(BakedQuad quad, TextureAtlasSprite sprite) {
        int[] data = quad.getVertices().clone();
        int size = data.length / 4;
        TextureAtlasSprite old = quad.materialInfo().sprite();
        for (int i = 0; i < 4; i++) {
            int at = i * size + 4;
            data[at] = Float.floatToRawIntBits(sprite.getU(old.getUOffset(Float.intBitsToFloat(data[at]))));
            data[at + 1] = Float.floatToRawIntBits(sprite.getV(old.getVOffset(Float.intBitsToFloat(data[at + 1]))));
        }
        return new BakedQuad(data, quad.materialInfo().tintIndex(), quad.direction(), sprite, quad.materialInfo().shade(), quad.materialInfo().ambientOcclusion());
    }

    // ------------------------------------------------------------------ camera and screen

    /** {@code camera.getLookVector()} as the vector class of the level. */
    public static Vec3 lookVector(Camera camera) {
        return new Vec3(camera.getLookVector());
    }

    /** {@code new FrustumCuller(data)}: a frustum of that view. */
    public static net.minecraft.client.renderer.culling.Frustum frustum(FrustumData1144 data) {
        return data.frustum();
    }

    /** {@code gameRenderer.postEffectActive()}. */
    public static boolean postEffectActive(GameRenderer renderer) {
        return renderer.currentEffect() != null;
    }

    /**
     * {@code window.setupGuiState(onOsx)}: the depth cleared, the projection and the model-view of a screen. The depth range is today's, so the layers the
     * game draws after it stay in front of its near plane and behind its far one.
     */
    public static void setupGuiState(com.mojang.blaze3d.platform.Window window, boolean onOsx) {
        RenderSystem.clear(256, onOsx);
        float far = ClientHooks.getGuiFarPlane();
        Render1165.matrixMode(5889);
        Render1165.loadIdentity();
        Projection1165.ortho(0.0, window.getWidth() / window.getGuiScale(), window.getHeight() / window.getGuiScale(), 0.0, 1000.0, far);
        Render1165.matrixMode(5888);
        Render1165.loadIdentity();
        Render1165.translatef(0.0F, 0.0F, 10000.0F - far);
    }

    /** {@code campfireRenderer.render(campfire, x, y, z, partialTicks, destroyStage)}. */
    public static void renderCampfire(net.minecraft.client.renderer.blockentity.CampfireRenderer renderer,
                                      net.minecraft.world.level.block.entity.CampfireBlockEntity campfire, double x, double y, double z, float partialTicks, int destroyStage) {
        render(renderer, campfire, x, y, z, partialTicks, destroyStage);
    }
}
