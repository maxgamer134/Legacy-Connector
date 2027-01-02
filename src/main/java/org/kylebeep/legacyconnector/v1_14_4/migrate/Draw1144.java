package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_16_5.client.BlockRender1165;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * 1.14's model draws without a pose or a buffer source (forward/1.14.4/mc-calls.tsv): {@code itemRenderer.render(stack, model)}, {@code
 * blockRenderer.renderSingleBlock(state, brightness)}, {@code modelRenderer.renderModel(model, brightness, r, g, b)} and the outline helpers drew at once in
 * the GL model-view the mod had set up; the block tesselators wrote at the block's absolute position into a {@code BufferBuilder}. 1.15 put a {@code
 * PoseStack} into all of them. The immediate ones draw through the game's buffer source and flush it (its render types read the same model-view), the
 * tesselators get a pose moved to the block.
 */
public final class Draw1144 {
    private Draw1144() {}

    /** The sides whose quads are drawn, then null for the quads without one; its own class, so this helper loads no Minecraft class when it is loaded. */
    private static final class Sides {
        static final Direction[] ALL = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};
    }

    // ------------------------------------------------------------------ items

    /** {@code itemRenderer.render(stack, model)}: the model centred on the origin, without a display transform. */
    public static void render(ItemRenderer renderer, ItemStack stack, BakedModel model) {
        if (stack == null || stack.isEmpty() || model == null) return;
        Render1144.immediate(buffers -> renderer.render(stack, ItemDisplayContext.NONE, false, new PoseStack(), buffers, Render1144.light(), OverlayTexture.NO_OVERLAY, model));
    }

    /** {@code itemRenderer.getModel(stack)}: the item's model before its overrides. */
    public static BakedModel getModel(ItemRenderer renderer, ItemStack stack) {
        return renderer.getItemModelShaper().getItemModel(stack);
    }

    public static void renderModelLists(ItemRenderer renderer, BakedModel model, ItemStack stack) {
        renderModelLists(renderer, model, -1, stack);
    }

    public static void renderModelLists(ItemRenderer renderer, BakedModel model, int color) {
        renderModelLists(renderer, model, color, ItemStack.EMPTY);
    }

    /** {@code renderModelLists(model, color, stack)}: every quad in {@code color}, or for -1 in the item's own tint. */
    public static void renderModelLists(ItemRenderer renderer, BakedModel model, int color, ItemStack stack) {
        draw(quads(model, null), quad -> quadColor(quad, color, stack));
    }

    /**
     * Forge 28's {@code ForgeHooksClient.renderLitItem(renderer, model, color, stack)}: the model's quads with the light baked into their vertices kept,
     * which NeoForge's {@code putBulkData} does itself.
     */
    public static void renderLitItem(ItemRenderer renderer, BakedModel model, int color, ItemStack stack) {
        renderModelLists(renderer, model, color, stack);
    }

    /** {@code renderQuadList(builder, quads, color, stack)}: the quads into the mod's own builder. */
    public static void renderQuadList(ItemRenderer renderer, CompatBufferBuilder builder, List<BakedQuad> quads, int color, ItemStack stack) {
        for (BakedQuad quad : quads) org.kylebeep.legacyconnector.v1_14_4.client.model.Quads1144.renderQuadColor(builder, quad, quadColor(quad, color, stack));
    }

    private static int quadColor(BakedQuad quad, int color, ItemStack stack) {
        int c = color == -1 && stack != null && !stack.isEmpty() && quad.isTinted() ? Minecraft.getInstance().getItemColors().getColor(stack, quad.getTintIndex()) : color;
        return c | 0xFF000000;
    }

    /** {@code renderFoilLayer(textures, model, size)} drew the model twice more with the glint texture; the game's own item draws add the glint themselves. */
    public static void renderFoilLayer(TextureManager textures, Runnable model, int size) {}

    // ------------------------------------------------------------------ block models

    /** {@code blockRenderer.renderSingleBlock(state, brightness)}: 1.14 turned the block by 90 degrees itself (1.15 left that to the caller). */
    public static void renderSingleBlock(BlockRenderDispatcher dispatcher, BlockState state, float brightness) {
        Render1144.immediate(buffers -> dispatcher.renderSingleBlock(state, turned(), buffers, light(brightness), OverlayTexture.NO_OVERLAY));
    }

    /** {@code modelRenderer.renderSingleBlock(model, state, brightness, glow)}: the same with a model the mod picked. */
    public static void renderSingleBlock(ModelBlockRenderer renderer, BakedModel model, BlockState state, float brightness, boolean glow) {
        int c = Minecraft.getInstance().getBlockColors().getColor(state, null, null, 0);
        float r = (c >> 16 & 255) / 255.0F, g = (c >> 8 & 255) / 255.0F, b = (c & 255) / 255.0F;
        draw(turned(), quads(model, state), quad -> argb(quad, brightness, r, g, b));
    }

    private static PoseStack turned() {
        PoseStack pose = new PoseStack();
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        return pose;
    }

    public static void renderModel(ModelBlockRenderer renderer, BakedModel model, float brightness, float r, float g, float b) {
        renderModel(renderer, null, model, brightness, r, g, b);
    }

    /** {@code renderModel(state, model, brightness, r, g, b)}: tinted quads in the colour, the others only darkened. */
    public static void renderModel(ModelBlockRenderer renderer, BlockState state, BakedModel model, float brightness, float r, float g, float b) {
        draw(quads(model, state), quad -> argb(quad, brightness, r, g, b));
    }

    /** {@code renderQuadList(brightness, r, g, b, quads)}. */
    public static void renderQuadList(ModelBlockRenderer renderer, float brightness, float r, float g, float b, List<BakedQuad> quads) {
        draw(quads, quad -> argb(quad, brightness, r, g, b));
    }

    static int argb(BakedQuad quad, float brightness, float r, float g, float b) {
        boolean tinted = quad.isTinted();
        return 0xFF000000 | channel(tinted ? r * brightness : brightness) << 16 | channel(tinted ? g * brightness : brightness) << 8
                | channel(tinted ? b * brightness : brightness);
    }

    private static int channel(float v) {
        return Math.round(Math.min(1.0F, Math.max(0.0F, v)) * 255.0F);
    }

    /** A brightness of 0 to 1 as packed block and sky light. */
    static int light(float brightness) {
        int level = Math.round(Math.min(1.0F, Math.max(0.0F, brightness)) * 15.0F);
        return level << 4 | level << 20;
    }

    private static List<BakedQuad> quads(BakedModel model, BlockState state) {
        List<BakedQuad> out = new ArrayList<>();
        RandomSource random = RandomSource.create();
        for (Direction side : Sides.ALL) {
            random.setSeed(42L);
            out.addAll(model.getQuads(state, side, random));
        }
        return out;
    }

    private static void draw(List<BakedQuad> quads, ToIntFunction<BakedQuad> color) {
        draw(new PoseStack(), quads, color);
    }

    private static void draw(PoseStack pose, List<BakedQuad> quads, ToIntFunction<BakedQuad> color) {
        if (quads.isEmpty()) return;
        Render1144.immediate(buffers -> {
            VertexConsumer out = buffers.getBuffer(Sheets.translucentCullBlockSheet());
            for (BakedQuad quad : quads) {
                int c = color.applyAsInt(quad);
                out.putBulkData(pose.last(), quad, (c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F, (c >>> 24) / 255.0F, Render1144.light(),
                        OverlayTexture.NO_OVERLAY);
            }
        });
    }

    // ------------------------------------------------------------------ blocks written into a builder, at their absolute position

    private static PoseStack at(CompatBufferBuilder builder, BlockPos pos) {
        double[] o = Buffer1144.offsetOf(builder);
        PoseStack pose = new PoseStack();
        pose.translate(pos.getX() + o[0], pos.getY() + o[1], pos.getZ() + o[2]);
        return pose;
    }

    public static boolean tesselateBlock(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            CompatBufferBuilder builder, boolean checkSides, Random random, long seed) {
        return renderModel(renderer, level, model, state, pos, builder, checkSides, random, seed, ModelData.EMPTY);
    }

    /** Forge 28's {@code renderModel(level, model, state, pos, builder, checkSides, random, seed, data)}. */
    public static boolean renderModel(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            CompatBufferBuilder builder, boolean checkSides, Random random, long seed, ModelData data) {
        return BlockRender1165.renderModel(renderer, level, model, state, pos, at(builder, pos), builder, checkSides, random, seed, OverlayTexture.NO_OVERLAY, data);
    }

    public static boolean renderModelSmooth(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            CompatBufferBuilder builder, boolean checkSides, Random random, long seed, ModelData data) {
        return BlockRender1165.renderModelSmooth(renderer, level, model, state, pos, at(builder, pos), builder, checkSides, random, seed, OverlayTexture.NO_OVERLAY, data);
    }

    public static boolean renderModelFlat(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            CompatBufferBuilder builder, boolean checkSides, Random random, long seed, ModelData data) {
        return BlockRender1165.renderModelFlat(renderer, level, model, state, pos, at(builder, pos), builder, checkSides, random, seed, OverlayTexture.NO_OVERLAY, data);
    }

    public static boolean renderBatched(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, CompatBufferBuilder builder,
            Random random) {
        return renderBlock(dispatcher, state, pos, level, builder, random, ModelData.EMPTY);
    }

    /** Forge 28's {@code renderBlock(state, pos, level, builder, random, data)}. */
    public static boolean renderBlock(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, CompatBufferBuilder builder,
            Random random, ModelData data) {
        return BlockRender1165.renderModel(dispatcher, state, pos, level, at(builder, pos), builder, true, random, data);
    }

    /** {@code renderLiquid(pos, level, builder, fluid)}: the game writes a fluid relative to its section since 1.15. */
    public static boolean renderLiquid(BlockRenderDispatcher dispatcher, BlockPos pos, BlockAndTintGetter level, CompatBufferBuilder builder, FluidState fluid) {
        double[] o = Buffer1144.offsetOf(builder);
        dispatcher.renderLiquid(pos, level, new Moved(builder, (float) ((pos.getX() & ~15) + o[0]), (float) ((pos.getY() & ~15) + o[1]),
                (float) ((pos.getZ() & ~15) + o[2])), level.getBlockState(pos), fluid);
        return true;
    }

    /** The same vertices, moved. */
    private record Moved(VertexConsumer to, float dx, float dy, float dz) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x + dx, y + dy, z + dz);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }

    // ------------------------------------------------------------------ outlines (LevelRenderer's static helpers)

    public static void renderLineBox(AABB box, float r, float g, float b, float a) {
        renderLineBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, r, g, b, a);
    }

    public static void renderLineBox(double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a) {
        BufferBuilder out = lines();
        for (int i = 0; i < 4; i++) {
            double u = (i & 1) == 0 ? 0 : 1, v = (i & 2) == 0 ? 0 : 1;
            double x = u == 0 ? x0 : x1, y = u == 0 ? y0 : y1, y2 = v == 0 ? y0 : y1, z = v == 0 ? z0 : z1;
            line(out, x0, y, z, x1, y, z, r, g, b, a);
            line(out, x, y0, z, x, y1, z, r, g, b, a);
            line(out, x, y2, z0, x, y2, z1, r, g, b, a);
        }
        finish(out);
    }

    /** {@code renderShape(shape, x, y, z, r, g, b, a)}: the shape's edges, moved. */
    public static void renderShape(VoxelShape shape, double x, double y, double z, float r, float g, float b, float a) {
        BufferBuilder out = lines();
        shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> line(out, x0 + x, y0 + y, z0 + z, x1 + x, y1 + y, z1 + z, r, g, b, a));
        finish(out);
    }

    private static BufferBuilder lines() {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        return Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void line(BufferBuilder out, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a) {
        out.addVertex((float) x0, (float) y0, (float) z0).setColor(r, g, b, a);
        out.addVertex((float) x1, (float) y1, (float) z1).setColor(r, g, b, a);
    }

    private static void finish(BufferBuilder out) {
        MeshData mesh = out.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    // ------------------------------------------------------------------ entities and block entities drawn by the mod itself

    /** {@code entityRenderDispatcher.render(entity, partialTicks, debugBoxes)}: the entity where it stands, seen from the camera. */
    public static void renderEntity(net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher, net.minecraft.world.entity.Entity entity, float partialTicks,
            boolean noBoxes) {
        net.minecraft.world.phys.Vec3 at = entity.getPosition(partialTicks), eye = camera();
        renderEntity(dispatcher, entity, at.x - eye.x, at.y - eye.y, at.z - eye.z, entity.getViewYRot(partialTicks), partialTicks, noBoxes);
    }

    /** {@code render(entity, x, y, z, yaw, partialTicks, noBoxes)}: drawn at once in the model-view the mod set up (inventory previews, spawner cages). */
    public static void renderEntity(net.minecraft.client.renderer.entity.EntityRenderDispatcher dispatcher, net.minecraft.world.entity.Entity entity, double x, double y,
            double z, float yaw, float partialTicks, boolean noBoxes) {
        Render1144.immediate(buffers -> dispatcher.render(entity, x, y, z, yaw, partialTicks, new PoseStack(), buffers, Render1144.light()));
    }

    /** {@code blockEntityRenderDispatcher.render(te, x, y, z, partialTicks)}: the block entity's renderer at that place. */
    public static void renderBlockEntity(net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity, double x, double y, double z, float partialTicks) {
        var renderer = dispatcher.getRenderer(blockEntity);
        if (renderer == null) return;
        PoseStack pose = new PoseStack();
        pose.translate(x, y, z);
        int light = blockEntity.getLevel() != null ? net.minecraft.client.renderer.LevelRenderer.getLightColor(blockEntity.getLevel(), blockEntity.getBlockPos()) : Render1144.light();
        Render1144.immediate(buffers -> renderer.render(blockEntity, partialTicks, pose, buffers, light, OverlayTexture.NO_OVERLAY));
    }

    public static void renderBlockEntity(net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity, double x, double y, double z, float partialTicks, int destroyStage, boolean noDistance) {
        renderBlockEntity(dispatcher, blockEntity, x, y, z, partialTicks);
    }

    /** {@code render(te, partialTicks, destroyStage)}: where it stands, seen from the camera. */
    public static void renderBlockEntity(net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher dispatcher,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity, float partialTicks, int destroyStage) {
        BlockPos p = blockEntity.getBlockPos();
        renderBlockEntity(dispatcher, blockEntity, p.getX() - xOff(), p.getY() - yOff(), p.getZ() - zOff(), partialTicks);
    }

    /**
     * The static {@code BlockEntityRenderDispatcher.xOff}: the camera's position, which 1.14 mods subtract to draw at absolute places, or what a mod set it
     * to in this frame.
     */
    public static double xOff() {
        return off(0, cameraX());
    }

    public static double yOff() {
        return off(1, cameraY());
    }

    public static double zOff() {
        return off(2, cameraZ());
    }

    private static final double[] SET_OFF = new double[3];
    private static final Object[] SET_AT = new Object[3];

    /** The camera gets a new position object in every frame, when 1.14 set these fields again. */
    private static double off(int axis, double camera) {
        return SET_AT[axis] != null && SET_AT[axis] == camera() ? SET_OFF[axis] : camera;
    }

    private static void setOff(int axis, double value) {
        SET_OFF[axis] = value;
        SET_AT[axis] = camera();
    }

    /** {@code BlockEntityRenderDispatcher.xOff = value}: block entities drawn by position in this frame stand relative to it (a preview in a GUI). */
    public static void setXOff(double value) {
        setOff(0, value);
    }

    public static void setYOff(double value) {
        setOff(1, value);
    }

    public static void setZOff(double value) {
        setOff(2, value);
    }

    /** Where 1.13.2's {@code RenderWorldLastEvent} is drawn from while its handlers run (the view entity's feet), else null. */
    private static net.minecraft.world.phys.Vec3 origin;

    /** Runs {@code draw} with these fields answering {@code from} (render thread only). */
    public static void seenFrom(net.minecraft.world.phys.Vec3 from, Runnable draw) {
        net.minecraft.world.phys.Vec3 outer = origin;
        origin = from;
        try {
            draw.run();
        } finally {
            origin = outer;
        }
    }

    private static net.minecraft.world.phys.Vec3 camera() {
        return origin != null ? origin : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** The static {@code Particle.xOff} and the entity dispatcher's: the camera's position. */
    public static double cameraX() {
        return camera().x;
    }

    public static double cameraY() {
        return camera().y;
    }

    public static double cameraZ() {
        return camera().z;
    }

    /**
     * {@code Particle.xOff = value}, written by mods that draw their own particles before they do so: the position the game wrote for the frame. The reads
     * keep to the camera, which today's view matrix stands at (1.14's old position was the viewer's feet in some mods, the eye height was in the matrix).
     */
    public static void particleOff(double value) {}

    // ------------------------------------------------------------------ models that hold something: translateToHand(scale, arm)

    /** A 1.14.4 model with its own {@code translateToHand(scale, arm)}. */
    public interface OldArmed {
        void translateToHand(float scale, net.minecraft.world.entity.HumanoidArm arm);
    }

    /** The 1.15 {@code translateToHand(arm, pose)}: what the old method did to the GL matrix is done to the pose. */
    public static void translateToHand(Object model, net.minecraft.world.entity.HumanoidArm arm, PoseStack pose) {
        if (!(model instanceof OldArmed old)) return;
        org.joml.Matrix4f change = new org.joml.Matrix4f(RenderSystem.getModelViewMatrix()).invert();
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.pushMatrix();
        try {
            old.translateToHand(Model1144.SCALE, arm);
            change.mul(RenderSystem.getModelViewMatrix());
        } finally {
            org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.popMatrix();
        }
        pose.mulPose(change);
    }

    /** A call of the old method on any model: moves the GL matrix to the hand. */
    public static void callTranslateToHand(net.minecraft.client.model.ArmedModel model, float scale, net.minecraft.world.entity.HumanoidArm arm) {
        if (model instanceof OldArmed old) {
            old.translateToHand(scale, arm);
            return;
        }
        PoseStack pose = new PoseStack();
        model.translateToHand(arm, pose);
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.multMatrix(pose.last().pose());
    }

    public static void callHumanoidTranslateToHand(net.minecraft.client.model.HumanoidModel<?> model, float scale, net.minecraft.world.entity.HumanoidArm arm) {
        callTranslateToHand(model, scale, arm);
    }

    /**
     * {@code super.translateToHand(scale, arm)} of a {@code HumanoidModel} subclass: the parent's own (a slim player's, a skeleton's and an armour stand's hands are
     * elsewhere), invoked specially: the object's method is the bridge to the mod's.
     */
    public static void superTranslateToHand(Object model, float scale, net.minecraft.world.entity.HumanoidArm arm) {
        if (!(model instanceof net.minecraft.client.model.HumanoidModel<?> humanoid)) return;
        PoseStack pose = new PoseStack();
        java.lang.invoke.MethodHandle parents = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superMethod(model,
                org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superCaller(model, "translateToHand(FLnet/minecraft/world/entity/HumanoidArm;)V"), "translateToHand",
                java.lang.invoke.MethodType.methodType(void.class, net.minecraft.world.entity.HumanoidArm.class, PoseStack.class));
        if (parents == null) {
            (arm == net.minecraft.world.entity.HumanoidArm.LEFT ? humanoid.leftArm : humanoid.rightArm).translateAndRotate(pose);
        } else {
            try {
                parents.invokeExact(arm, pose);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        }
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.multMatrix(pose.last().pose());
    }

    /** {@code LevelRenderer.skyList}, {@code starList}, {@code darkList}: 1.14 compiled them only without vertex buffers, else they stayed at -1. */
    public static int noList(net.minecraft.client.renderer.LevelRenderer renderer) {
        return -1;
    }

    /** {@code input.tick(slow, spectator)}: reads the keys, and slows the walk while sneaking or told to, but never a spectator's. */
    public static void inputTick(net.minecraft.client.player.Input input, boolean slow, boolean spectator) {
        input.tick(false, 1.0F);
        if (spectator || !slow && !input.shiftKeyDown) return;
        input.leftImpulse *= 0.3F;
        input.forwardImpulse *= 0.3F;
    }

    /** {@code image.upload(level, x, y, skipX, skipY, width, height, mipmap)}. */
    public static void upload(com.mojang.blaze3d.platform.NativeImage image, int level, int x, int y, int skipX, int skipY, int width, int height, boolean mipmap) {
        upload(image, level, x, y, skipX, skipY, width, height, false, false, mipmap);
    }

    /** {@code image.upload(level, x, y, skipX, skipY, width, height, blur, clamp, mipmap)}: 1.15 added whether the image is closed after it. */
    public static void upload(com.mojang.blaze3d.platform.NativeImage image, int level, int x, int y, int skipX, int skipY, int width, int height, boolean blur,
            boolean clamp, boolean mipmap) {
        image.upload(level, x, y, skipX, skipY, width, height, blur, clamp, mipmap, false);
    }
}
