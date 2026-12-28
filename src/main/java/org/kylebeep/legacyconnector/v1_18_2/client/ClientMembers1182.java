package org.kylebeep.legacyconnector.v1_18_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.server.packs.resources.ResourceManager;

/** Client members 1.19 or later changed (forward stage B, mc-calls.tsv): the arguments 1.21.1 added come from the running game. */
public final class ClientMembers1182 {
    private ClientMembers1182() {}

    /** {@code new EntityRendererProvider.Context(dispatcher, items, resources, models, font)}: 1.19 added the block renderer and the hand renderer. */
    public static EntityRendererProvider.Context entityContext(EntityRenderDispatcher dispatcher, ItemRenderer items, ResourceManager resources,
            EntityModelSet models, Font font) {
        Minecraft mc = Minecraft.getInstance();
        return new EntityRendererProvider.Context(dispatcher, items, mc.getBlockRenderer(), mc.gameRenderer.itemInHandRenderer, resources, models, font);
    }

    /** {@code new BlockEntityRendererProvider.Context(dispatcher, blocks, models, font)}: 1.19 added the item and entity renderers. */
    public static BlockEntityRendererProvider.Context blockEntityContext(BlockEntityRenderDispatcher dispatcher, BlockRenderDispatcher blocks,
            EntityModelSet models, Font font) {
        Minecraft mc = Minecraft.getInstance();
        return new BlockEntityRendererProvider.Context(dispatcher, blocks, mc.getItemRenderer(), mc.getEntityRenderDispatcher(), models, font);
    }

    /** Forge 40's {@code putBulkData(pose, quad, r, g, b, light, overlay, readExistingColor)}: opaque (alpha 1), as Forge 40 passed it on. */
    public static void putBulkData(VertexConsumer consumer, PoseStack.Pose pose, BakedQuad quad, float red, float green, float blue, int light, int overlay,
            boolean readExistingColor) {
        consumer.putBulkData(pose, quad, red, green, blue, 1.0F, light, overlay, readExistingColor);
    }

    /** A read of 1.18.2's {@code ItemFrameRenderer.minecraft} (1.19 dropped the field): the client. */
    public static net.minecraft.client.Minecraft itemFrameMinecraft(net.minecraft.client.renderer.entity.ItemFrameRenderer<?> renderer) {
        return net.minecraft.client.Minecraft.getInstance();
    }

    /**
     * 1.18's {@code Sheets.createBannerMaterial(pattern)} / {@code createShieldMaterial(pattern)}: the material of the pattern's banner or shield texture
     * on the banner or shield sheet, as 1.21.1's {@code Sheets.getBannerMaterial} builds it from the pattern's asset id (a mod that fills the material
     * maps itself, Twilight Forest for its patterns, gets the material 1.21.1 would look up).
     */
    public static net.minecraft.client.resources.model.sprite.Material bannerMaterial(net.minecraft.world.level.block.entity.BannerPattern pattern) {
        return new net.minecraft.client.resources.model.sprite.Material(net.minecraft.client.renderer.Sheets.BANNER_SHEET,
                org.kylebeep.legacyconnector.v1_16_5.migrate.Banners1165.location(pattern, true));
    }

    public static net.minecraft.client.resources.model.sprite.Material shieldMaterial(net.minecraft.world.level.block.entity.BannerPattern pattern) {
        return new net.minecraft.client.resources.model.sprite.Material(net.minecraft.client.renderer.Sheets.SHIELD_SHEET,
                org.kylebeep.legacyconnector.v1_16_5.migrate.Banners1165.location(pattern, false));
    }

    /**
     * 1.17-1.18 {@code Gui.renderSlot(x, y, partialTick, player, stack, seed)} (private, widened by mods' access transformers to draw a hotbar-style
     * slot of their own): the item with its pick-up bounce, then its count and durability bar. 1.21.1's takes a {@code GuiGraphics} and a delta
     * tracker; this draws the same way through the frame's graphics, with the bounce on the model-view matrix as 1.18 put it.
     */
    public static void renderSlot(net.minecraft.client.gui.Gui gui, int x, int y, float partialTick, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.item.ItemStack stack, int seed) {
        if (stack.isEmpty()) return;
        float pop = stack.getPopTime() - partialTick;
        org.joml.Matrix4fStack view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        if (pop > 0.0F) {
            float scale = 1.0F + pop / 5.0F;
            view.pushMatrix();
            view.translate(x + 8, y + 12, 0.0F);
            view.scale(1.0F / scale, (scale + 1.0F) / 2.0F, 1.0F);
            view.translate(-(x + 8), -(y + 12), 0.0F);
        }
        try {
            org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.renderAndDecorateItem(Minecraft.getInstance().getItemRenderer(), player, stack, x, y, seed);
        } finally {
            if (pop > 0.0F) {
                view.popMatrix();
                com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
            }
        }
        Minecraft mc = Minecraft.getInstance();
        org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.renderGuiItemDecorations(mc.getItemRenderer(), mc.font, stack, x, y);
    }

    /**
     * 1.17-1.18 {@code TextureAtlasSprite.getAnimationTicker()}: the sprite's animation (1.18's {@code AnimatedTexture}, a {@code Tickable}), null for a
     * still sprite. 1.19.3 moved it into the sprite's contents; callers cast it and read its frames and each frame's index, as in 1.18 (widened in
     * the layer's access transformer).
     */
    public static net.minecraft.client.renderer.texture.SpriteContents.AnimatedTexture animationTicker(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite) {
        return sprite == null ? null : org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAtlasSprite1192.animatedTexture(sprite);
    }

    /**
     * 1.17-1.18 {@code BeaconRenderer.renderPart(pose, consumer, r, g, b, a, minY, maxY, x1, z1, ..., x4, z4, minU, maxU, minV, maxV)} (private,
     * widened by mods that draw beams of their own): the four sides of a beam segment, full bright, as 1.18 drew them. 1.21.1's is private and takes a
     * packed colour.
     */
    public static void beaconPart(PoseStack poseStack, VertexConsumer consumer, float r, float g, float b, float a, int minY, int maxY, float x1, float z1,
            float x2, float z2, float x3, float z3, float x4, float z4, float minU, float maxU, float minV, float maxV) {
        PoseStack.Pose pose = poseStack.last();
        beaconQuad(pose, consumer, r, g, b, a, minY, maxY, x1, z1, x2, z2, minU, maxU, minV, maxV);
        beaconQuad(pose, consumer, r, g, b, a, minY, maxY, x4, z4, x3, z3, minU, maxU, minV, maxV);
        beaconQuad(pose, consumer, r, g, b, a, minY, maxY, x2, z2, x4, z4, minU, maxU, minV, maxV);
        beaconQuad(pose, consumer, r, g, b, a, minY, maxY, x3, z3, x1, z1, minU, maxU, minV, maxV);
    }

    private static void beaconQuad(PoseStack.Pose pose, VertexConsumer consumer, float r, float g, float b, float a, int minY, int maxY, float minX,
            float minZ, float maxX, float maxZ, float minU, float maxU, float minV, float maxV) {
        beaconVertex(pose, consumer, r, g, b, a, maxY, minX, minZ, maxU, minV);
        beaconVertex(pose, consumer, r, g, b, a, minY, minX, minZ, maxU, maxV);
        beaconVertex(pose, consumer, r, g, b, a, minY, maxX, maxZ, minU, maxV);
        beaconVertex(pose, consumer, r, g, b, a, maxY, maxX, maxZ, minU, minV);
    }

    private static void beaconVertex(PoseStack.Pose pose, VertexConsumer consumer, float r, float g, float b, float a, int y, float x, float z, float u,
            float v) {
        consumer.addVertex(pose, x, (float) y, z).setColor(r, g, b, a).setUv(u, v)
                .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /**
     * 1.18.2's {@code CompiledChunk.hasLayer} (the layers a buffer was started for): 1.21.1's compiled section keeps one set, {@code hasBlocks}, of the
     * layers it draws, and a layer a mod marks started is one it fills.
     */
    public static java.util.Set<net.minecraft.client.renderer.rendertype.RenderType> startedLayers(net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection section) {
        return section.hasBlocks;
    }

    /** 1.18.2's {@code CompiledChunk.isCompletelyEmpty} write: 1.21.1 derives that from {@code hasBlocks}, which the mod fills as well. */
    public static void setCompletelyEmpty(net.minecraft.client.renderer.chunk.SectionRenderDispatcher.CompiledSection section, boolean empty) {
    }

    /**
     * 1.18.2's {@code CreateWorldScreen.difficultyButton}: 1.21.1 builds that cycle button in the game tab, a child of the screen while the tab shows
     * (the first tab, so at init). A detached button stands in when the tab is not showing, so a mod setting its value or lock changes nothing.
     */
    public static net.minecraft.client.gui.components.CycleButton<net.minecraft.world.Difficulty> difficultyButton(
            net.minecraft.client.gui.screens.worldselection.CreateWorldScreen screen) {
        for (net.minecraft.client.gui.components.events.GuiEventListener child : screen.children()) {
            if (child instanceof net.minecraft.client.gui.components.CycleButton<?> button && button.getValue() instanceof net.minecraft.world.Difficulty) {
                @SuppressWarnings("unchecked")
                net.minecraft.client.gui.components.CycleButton<net.minecraft.world.Difficulty> found = (net.minecraft.client.gui.components.CycleButton<net.minecraft.world.Difficulty>) button;
                return found;
            }
        }
        return net.minecraft.client.gui.components.CycleButton.builder(net.minecraft.world.Difficulty::getDisplayName)
                .withValues(net.minecraft.world.Difficulty.values()).withInitialValue(screen.getUiState().getDifficulty())
                .create(0, 0, 0, 0, net.minecraft.network.chat.Component.translatable("options.difficulty"));
    }

    /** 1.18.2's {@code CreateWorldScreen.difficulty} write: 1.21.1 keeps the world's settings in the screen's UI state, which updates the button. */
    public static void setDifficulty(net.minecraft.client.gui.screens.worldselection.CreateWorldScreen screen, net.minecraft.world.Difficulty difficulty) {
        screen.getUiState().setDifficulty(difficulty);
    }

    /** 1.16 to 1.18's {@code VideoSettingsScreen.OPTIONS}, the option list the screen laid out ({@link VideoOptions1182}): what a mod writes into it shows. */
    public static org.kylebeep.legacyconnector.v1_16_5.client.Option1165[] videoOptions() {
        return VideoOptions1182.options();
    }

    /** Forge's {@code TransformationHelper.toTransformation(itemTransform)} (gone in NeoForge): translation, XYZ degrees rotation, scale, right rotation. */
    public static com.mojang.math.Transformation toTransformation(net.minecraft.client.resources.model.cuboid.ItemTransform t) {
        if (t == null || t == net.minecraft.client.resources.model.cuboid.ItemTransform.NO_TRANSFORM) return com.mojang.math.Transformation.identity();
        return new com.mojang.math.Transformation(new org.joml.Vector3f(t.translation), xyzDegrees(t.rotation), new org.joml.Vector3f(t.scale),
                xyzDegrees(t.rightRotation));
    }

    private static org.joml.Quaternionf xyzDegrees(org.joml.Vector3f r) {
        return new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(r.x()), (float) Math.toRadians(r.y()), (float) Math.toRadians(r.z()));
    }

    /** {@code listener.handleChat(packet)} with a mod's own chat packet ({@code ChatPacket1182.chatPacket}): 1.19's system chat handler shows it. */
    public static void handleChat(net.minecraft.client.multiplayer.ClientPacketListener listener,
            net.minecraft.network.protocol.game.ClientboundSystemChatPacket packet) {
        listener.handleSystemChat(packet);
    }

    /** 1.18.2's {@code PresetFlatWorldScreen.fromString(biomes, structureSets, preset, fallback)}: a flat world from its preset string. */
    public static net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings flatFromString(
            net.minecraft.core.Registry<net.minecraft.world.level.biome.Biome> biomes,
            net.minecraft.core.Registry<net.minecraft.world.level.levelgen.structure.StructureSet> structureSets, String preset,
            net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings fallback) {
        return org.kylebeep.legacyconnector.v1_16_5.client.WorldCreation1165.fromString(biomes, preset, fallback);
    }

    /** The tessellator 1.18.2 handed a list's {@code renderHeader(pose, x, y, tesselator)} (1.20 passes a GuiGraphics only): the shared one, whatever the list. */
    public static com.mojang.blaze3d.vertex.Tesselator tesselator(Object list) {
        return com.mojang.blaze3d.vertex.Tesselator.getInstance();
    }
}
