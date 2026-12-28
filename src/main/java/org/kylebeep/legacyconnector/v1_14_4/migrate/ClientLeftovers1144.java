package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodType;
import java.util.function.BiConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.object.skull.SkullModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.kylebeep.legacyconnector.mixin.BiomeColorsAccess1144;
import org.kylebeep.legacyconnector.mixin.EntityShadowAccess1144;
import org.kylebeep.legacyconnector.v1_14_4.client.OldColorResolver1144;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClientRegistry1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;

/** Client members of 1.14 that 1.15 changed, each used by a few mods. */
public final class ClientLeftovers1144 {
    private ClientLeftovers1144() {}

    // ---- what is in a minecart

    public interface OldMinecart {
        void renderMinecartContents(AbstractMinecart cart, float partialTicks, BlockState state);
    }

    /** The 1.15 method of a renderer with 1.14's: the pose goes onto the GL matrix for it. */
    public static void minecartContents(Object renderer, AbstractMinecart cart, float partialTicks, BlockState state, PoseStack pose, MultiBufferSource buffers, int light) {
        if (renderer instanceof OldMinecart old) Render1144.posed(renderer, pose, buffers, light, () -> old.renderMinecartContents(cart, partialTicks, state));
    }

    /** {@code super.renderMinecartContents(cart, partialTicks, state)}: the block, in the matrix the mod set up. */
    public static void superMinecartContents(Object renderer, AbstractMinecart cart, float partialTicks, BlockState state) {
        Render1144.emit(0.0, 0.0, 0.0, (pose, buffers, light) -> Renderers1144.superCall(renderer, "renderMinecartContents",
                MethodType.methodType(void.class, AbstractMinecart.class, float.class, BlockState.class, PoseStack.class, MultiBufferSource.class, int.class),
                cart, partialTicks, state, pose, buffers, light));
    }

    public static void renderMinecartContents(MinecartRenderer<?> renderer, AbstractMinecart cart, float partialTicks, BlockState state) {
        if (renderer instanceof OldMinecart old) old.renderMinecartContents(cart, partialTicks, state);
        else superMinecartContents(renderer, cart, partialTicks, state);
    }

    // ---- renderers, items, models

    public static BlockEntityRenderer<?> getRenderer(BlockEntityRenderDispatcher dispatcher, Class<?> blockEntityClass) {
        return ClientRegistry1165.rendererOf(dispatcher, blockEntityClass);
    }

    /** {@code itemRenderer.setupGuiItem(x, y, gui3d)}: the GL matrix for an item in a slot; the item's own drawing sets its light. */
    public static void setupGuiItem(ItemRenderer renderer, int x, int y, boolean gui3d) {
        Render1165.translatef(x, y, 100.0F);
        Render1165.translatef(8.0F, 8.0F, 0.0F);
        Render1165.scalef(1.0F, -1.0F, 1.0F);
        Render1165.scalef(16.0F, 16.0F, 16.0F);
    }

    /** {@code skullModel.render(0, 0, 0, yaw, pitch, scale)} under the texture the mod bound. */
    public static void render(SkullModel model, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch, float scale) {
        model.setupAnim(limbSwing, yaw, pitch);
        Renderers1144.immediate(scale, (pose, out) -> model.renderToBuffer(pose, out, 0xF000F0, OverlayTexture.NO_OVERLAY, -1));
    }

    public static void drawAtOnce(BiConsumer<PoseStack, VertexConsumer> draw) {
        Renderers1144.immediate(0.0625F, draw);
    }

    public static boolean shouldRenderShadow(EntityRenderDispatcher dispatcher) {
        return ((EntityShadowAccess1144) dispatcher).legacyconnector$shouldRenderShadow();
    }

    // ---- constructor arguments 1.15 added

    public static EntityRenderDispatcher entities() {
        return Minecraft.getInstance().getEntityRenderDispatcher();
    }

    public static RenderBuffers buffers() {
        return Minecraft.getInstance().renderBuffers();
    }

    public static ClientLevel level(Level level) {
        return level instanceof ClientLevel client ? client : Minecraft.getInstance().level;
    }

    public static PoseStack pose() {
        return new PoseStack();
    }

    public static MultiBufferSource source() {
        return Minecraft.getInstance().renderBuffers().bufferSource();
    }

    public static int light() {
        return Render1144.light();
    }

    // ---- the outline of the block looked at

    /** {@code levelRenderer.renderHitOutline(camera, hit, pass)}. */
    public static void renderHitOutline(LevelRenderer renderer, Camera camera, HitResult hit, int pass) {
        Level level = Minecraft.getInstance().level;
        if (pass != 0 || level == null || !(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = block.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !level.getWorldBorder().isWithinBounds(pos)) return;
        Vec3 eye = camera.getPosition();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        Draw1144.renderShape(state.getShape(level, pos, CollisionContext.of(camera.getEntity())), pos.getX() - eye.x, pos.getY() - eye.y, pos.getZ() - eye.z,
                0.0F, 0.0F, 0.0F, 0.4F);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** 1.14's stonecutter kept the items it takes for shift-clicks; since 1.15 it asks the recipes, so a mod's list is not needed. */
    public static void validItems(ImmutableList<?> items) {}

    // ---- biome colours

    private static OldColorResolver1144 old(ColorResolver resolver) {
        return resolver instanceof OldColorResolver1144 own ? own : (biome, pos) -> resolver.getColor(biome, pos.getX(), pos.getZ());
    }

    public static OldColorResolver1144 grass() {
        return old(BiomeColors.GRASS_COLOR_RESOLVER);
    }

    public static OldColorResolver1144 foliage() {
        return old(BiomeColors.FOLIAGE_COLOR_RESOLVER);
    }

    public static OldColorResolver1144 water() {
        return old(BiomeColors.WATER_COLOR_RESOLVER);
    }

    public static void setGrass(OldColorResolver1144 resolver) {
        BiomeColorsAccess1144.legacyconnector$setGrass(resolver);
    }

    public static void setFoliage(OldColorResolver1144 resolver) {
        BiomeColorsAccess1144.legacyconnector$setFoliage(resolver);
    }

    public static void setWater(OldColorResolver1144 resolver) {
        BiomeColorsAccess1144.legacyconnector$setWater(resolver);
    }

    // ---- second round

    public static ItemRenderer items() {
        return Minecraft.getInstance().getItemRenderer();
    }

    /** {@code new DisconnectedScreen(parent, titleKey, reason)}. */
    public static net.minecraft.network.chat.Component title(String key) {
        return net.minecraft.network.chat.Component.translatable(key);
    }

    /** The search trees belong to the connection now and are built when the creative tabs are. */
    public static void createSearchTrees(Minecraft minecraft) {}

    /** The sprite of an empty slot, or null. */
    public static net.minecraft.client.renderer.texture.TextureAtlasSprite getBackgroundSprite(net.minecraft.world.inventory.Slot slot) {
        var icon = slot.getNoItemIcon();
        return icon == null ? null : Minecraft.getInstance().getTextureAtlas(icon.getFirst()).apply(icon.getSecond());
    }

    /** {@code layer.translateToHand(arm)}: the arm of the layer's model onto the GL matrix. */
    public static void translateToHand(net.minecraft.client.renderer.entity.layers.ItemInHandLayer<?, ?> layer, net.minecraft.world.entity.HumanoidArm arm) {
        if (layer.getParentModel() instanceof net.minecraft.client.model.ArmedModel model) Draw1144.callTranslateToHand(model, 0.0625F, arm);
    }

    /** {@code renderBeaconBeam(x, y, z, partialTicks, textureScale, gameTime, yOffset, height, colour, beamRadius, glowRadius)}, with the beacon's own texture. */
    public static void renderBeaconBeam(double x, double y, double z, double partialTicks, double textureScale, long gameTime, int yOffset, int height, float[] colour,
            double beamRadius, double glowRadius) {
        int packed = net.minecraft.util.ARGB.ARGB32.colorFromFloat(1.0F, colour[0], colour[1], colour[2]);
        Render1144.emit(x, y, z, (pose, buffers, light) -> net.minecraft.client.renderer.blockentity.BeaconRenderer.renderBeaconBeam(pose, buffers,
                net.minecraft.client.renderer.blockentity.BeaconRenderer.BEAM_LOCATION, (float) partialTicks, (float) textureScale, gameTime, yOffset, height, packed,
                (float) beamRadius, (float) glowRadius));
    }

    public static net.minecraft.util.RandomSource random() {
        return net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom();
    }

    /** {@code super.render(entity, limbSwing, limbSwingAmount, partialTicks, age, headYaw, headPitch, scale)} of a layer that extends one of the game's layers. */
    public static void superItemInHand(Object layer, net.minecraft.world.entity.LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTicks, float age,
            float headYaw, float headPitch, float scale) {
        Render1144.emit(0.0, 0.0, 0.0, (pose, buffers, light) -> Renderers1144.superCall(layer, "render",
                MethodType.methodType(void.class, PoseStack.class, MultiBufferSource.class, int.class, net.minecraft.world.entity.LivingEntity.class, float.class, float.class,
                        float.class, float.class, float.class, float.class),
                pose, buffers, light, entity, limbSwing, limbSwingAmount, partialTicks, age, headYaw, headPitch));
    }

    /** The camera's place for the entity renderers: they are given the difference since 1.15. */
    public static void setPosition(EntityRenderDispatcher dispatcher, double x, double y, double z) {}

    private static String coat(net.minecraft.world.entity.animal.equine.Horse horse) {
        return switch (horse.getVariant()) {
            case WHITE -> "white";
            case CREAMY -> "creamy";
            case CHESTNUT -> "chestnut";
            case BROWN -> "brown";
            case BLACK -> "black";
            case GRAY -> "gray";
            case DARK_BROWN -> "darkbrown";
        };
    }

    private static String markings(net.minecraft.world.entity.animal.equine.Horse horse) {
        return switch (horse.getMarkings()) {
            case NONE -> null;
            case WHITE -> "white";
            case WHITE_FIELD -> "whitefield";
            case WHITE_DOTS -> "whitedots";
            case BLACK_DOTS -> "blackdots";
        };
    }

    /** {@code horse.getLayeredTextureHashName()}: a texture name of its own for each coat and marking. */
    public static String getLayeredTextureHashName(net.minecraft.world.entity.animal.equine.Horse horse) {
        String markings = markings(horse);
        return "horse/" + coat(horse) + (markings == null ? "" : "_" + markings);
    }

    /** {@code horse.getLayeredTextureLayers()}: the coat, and the markings or null. */
    public static String[] getLayeredTextureLayers(net.minecraft.world.entity.animal.equine.Horse horse) {
        String markings = markings(horse);
        return new String[] {"textures/entity/horse/horse_" + coat(horse) + ".png", markings == null ? null : "textures/entity/horse/horse_markings_" + markings + ".png"};
    }

    /** The shader program manager was one object made on demand; it has only static methods now. */
    public static void createProgramManager() {}

    public static com.mojang.blaze3d.shaders.ProgramManager programManager() {
        return new com.mojang.blaze3d.shaders.ProgramManager();
    }

    /** {@code shieldModel.render()} under the texture the mod bound: the plate and the handle. */
    public static void render(net.minecraft.client.model.object.equipment.ShieldModel model) {
        Renderers1144.immediate(0.0625F, (pose, out) -> model.renderToBuffer(pose, out, 0xF000F0, OverlayTexture.NO_OVERLAY, -1));
    }

    /** 1.14 drew an entity in its team's colour for the outline pass; the outline has its own buffer since 1.15. */
    public static void setSolidRendering(EntityRenderDispatcher dispatcher, boolean solid) {}

    /** {@code new Variant(model, rotation, uvLock, weight)}: the rotation as its transformation. */
    public static com.mojang.math.Transformation rotation(net.minecraft.client.renderer.block.dispatch.BlockModelRotation rotation) {
        return rotation.getRotation();
    }
}
