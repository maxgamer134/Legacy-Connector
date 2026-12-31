package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;

/**
 * Client-side signature changes of Minecraft 1.20.1 to 1.21.1 (see {@code mc-calls.tsv}, {@code mc-fields.tsv}): the player skin record, nine-slice blits that
 * 1.21.1 replaced with GUI sprites, vertex format elements, multi-line labels and the checkbox builder. Kept apart from {@link MiddleCompat} so the common
 * helpers never link client classes.
 */
public final class MiddleClientCompat {

    /**
     * Forge's {@code ModelDataManager.getAt(ChunkPos)} returned one map per chunk; NeoForge keys its cache by section, so the chunk's sections
     * are collected (Paojiao134, paojiao-connector).
     */
    public static java.util.Map<net.minecraft.core.BlockPos, net.neoforged.neoforge.client.model.data.ModelData> getChunkModelData(
            net.neoforged.neoforge.client.model.data.ModelDataManager manager, net.minecraft.world.level.ChunkPos chunk) {
        net.minecraft.world.level.Level level = ((org.kylebeep.legacyconnector.mixin.ModelDataManagerAccess) manager).legacyconnector$level();
        if (!level.isClientSide()) throw new IllegalArgumentException("Cannot request model data for server level");
        java.util.Map<net.minecraft.core.BlockPos, net.neoforged.neoforge.client.model.data.ModelData> data = null;
        for (int y = level.getMinSection(), max = level.getMaxSection(); y < max; y++) {
            var section = manager.getAt(net.minecraft.core.SectionPos.of(chunk.x, y, chunk.z));
            if (section.isEmpty()) continue;
            if (data == null) data = new java.util.HashMap<>(section.size());
            for (var entry : section.long2ObjectEntrySet()) data.put(net.minecraft.core.BlockPos.of(entry.getLongKey()), entry.getValue());
        }
        return data == null ? java.util.Map.of() : data;
    }
    private MiddleClientCompat() {}

    /** A mod's override of {@code ClientPacketListener.registryAccess()} answers a plain {@code RegistryAccess}; 1.21.1 declares the frozen one. */
    public static net.minecraft.core.RegistryAccess.Frozen frozen(net.minecraft.core.RegistryAccess access) {
        if (access == null || access instanceof net.minecraft.core.RegistryAccess.Frozen) return (net.minecraft.core.RegistryAccess.Frozen) access;
        class View extends net.minecraft.core.RegistryAccess.ImmutableRegistryAccess implements net.minecraft.core.RegistryAccess.Frozen {
            View() {
                super(access.registries());
            }
        }
        return new View();
    }

    // ------------------------------------------------------------------ player skins (PlayerSkin record)

    public static ResourceLocation getSkinLocation(PlayerInfo info) {
        return info.getSkin().texture();
    }

    public static String getModelName(PlayerInfo info) {
        return info.getSkin().model().id();
    }

    public static ResourceLocation getCapeLocation(PlayerInfo info) {
        return info.getSkin().capeTexture();
    }

    public static ResourceLocation getElytraLocation(PlayerInfo info) {
        return info.getSkin().elytraTexture();
    }

    /** 1.20.1 {@code PlayerInfo.isSkinLoaded()}: the skin manager has this profile's skin (1.21.1 loads it as a future). */
    public static boolean isSkinLoaded(PlayerInfo info) {
        return CallGapsClient1201.skinLoaded(info.getProfile());
    }

    public static String getModelName(AbstractClientPlayer player) {
        return player.getSkin().model().id();
    }

    public static ResourceLocation getCloakTextureLocation(AbstractClientPlayer player) {
        return player.getSkin().capeTexture();
    }

    /** 1.20.1's body: {@code getCapeLocation() != null}. */
    public static boolean isCapeLoaded(PlayerInfo info) {
        return getCapeLocation(info) != null;
    }

    /** To 1.20.1 whether the player has a list entry, not whether there is a cape; a mod's own player class may answer itself. */
    public static boolean isCapeLoaded(AbstractClientPlayer player) {
        return player instanceof LegacyCapeLoaded1201 own ? own.isCapeLoaded() : LegacyPlayerSkin1201.gameCapeLoaded(player);
    }

    public static ResourceLocation getElytraTextureLocation(AbstractClientPlayer player) {
        return player.getSkin().elytraTexture();
    }

    public static boolean isElytraLoaded(AbstractClientPlayer player) {
        return LegacyPlayerSkin1201.gameCapeLoaded(player); // the list entry here too
    }

    // ------------------------------------------------------------------ nine-slice blits (1.21.1 draws GUI sprites instead)

    private static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, int u, int v, int w, int h, int tw, int th) {
        g.blit(tex, x, y, (float) u, (float) v, w, h, tw, th);
    }

    public static void blitRepeating(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int u, int v, int rw, int rh) {
        blitRepeating(g, tex, x, y, w, h, u, v, rw, rh, 256, 256);
    }

    public static void blitRepeating(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int u, int v, int rw, int rh, int tw, int th) {
        if (rw <= 0 || rh <= 0) return;
        int px = x;
        for (int ix; px < x + w; px += ix) {
            ix = Math.min(rw, x + w - px);
            int py = y;
            for (int iy; py < y + h; py += iy) {
                iy = Math.min(rh, y + h - py);
                blit(g, tex, px, py, u, v, ix, iy, tw, th);
            }
        }
    }

    public static void blitNineSliced(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int corner, int rw, int rh, int u, int v) {
        blitNineSlicedSized(g, tex, x, y, w, h, corner, corner, corner, corner, rw, rh, u, v, 256, 256);
    }

    public static void blitNineSliced(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int cw, int ch, int rw, int rh, int u, int v) {
        blitNineSlicedSized(g, tex, x, y, w, h, cw, ch, cw, ch, rw, rh, u, v, 256, 256);
    }

    public static void blitNineSliced(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int left, int top, int right, int bottom, int rw, int rh,
            int u, int v) {
        blitNineSlicedSized(g, tex, x, y, w, h, left, top, right, bottom, rw, rh, u, v, 256, 256);
    }

    public static void blitNineSlicedSized(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int corner, int rw, int rh, int u, int v, int tw, int th) {
        blitNineSlicedSized(g, tex, x, y, w, h, corner, corner, corner, corner, rw, rh, u, v, tw, th);
    }

    public static void blitNineSlicedSized(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int cw, int ch, int rw, int rh, int u, int v, int tw, int th) {
        blitNineSlicedSized(g, tex, x, y, w, h, cw, ch, cw, ch, rw, rh, u, v, tw, th);
    }

    /** 1.20.1's {@code GuiGraphics.blitNineSliced}: the corners as they are, the edges and the middle tiled. */
    public static void blitNineSlicedSized(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int left, int top, int right, int bottom, int rw, int rh,
            int u, int v, int tw, int th) {
        left = Math.min(left, w / 2);
        right = Math.min(right, w / 2);
        top = Math.min(top, h / 2);
        bottom = Math.min(bottom, h / 2);
        if (w == rw && h == rh) {
            blit(g, tex, x, y, u, v, w, h, tw, th);
        } else if (h == rh) {
            blit(g, tex, x, y, u, v, left, h, tw, th);
            blitRepeating(g, tex, x + left, y, w - right - left, h, u + left, v, rw - right - left, rh, tw, th);
            blit(g, tex, x + w - right, y, u + rw - right, v, right, h, tw, th);
        } else if (w == rw) {
            blit(g, tex, x, y, u, v, w, top, tw, th);
            blitRepeating(g, tex, x, y + top, w, h - bottom - top, u, v + top, rw, rh - bottom - top, tw, th);
            blit(g, tex, x, y + h - bottom, u, v + rh - bottom, w, bottom, tw, th);
        } else {
            blit(g, tex, x, y, u, v, left, top, tw, th);
            blitRepeating(g, tex, x + left, y, w - right - left, top, u + left, v, rw - right - left, top, tw, th);
            blit(g, tex, x + w - right, y, u + rw - right, v, right, top, tw, th);
            blit(g, tex, x, y + h - bottom, u, v + rh - bottom, left, bottom, tw, th);
            blitRepeating(g, tex, x + left, y + h - bottom, w - right - left, bottom, u + left, v + rh - bottom, rw - right - left, bottom, tw, th);
            blit(g, tex, x + w - right, y + h - bottom, u + rw - right, v + rh - bottom, right, bottom, tw, th);
            blitRepeating(g, tex, x, y + top, left, h - bottom - top, u, v + top, left, rh - bottom - top, tw, th);
            blitRepeating(g, tex, x + left, y + top, w - right - left, h - bottom - top, u + left, v + top, rw - right - left, rh - bottom - top, tw, th);
            blitRepeating(g, tex, x + w - right, y + top, left, h - bottom - top, u + rw - right, v + top, right, rh - bottom - top, tw, th);
        }
    }

    // ------------------------------------------------------------------ vertex format elements (looked up by constant now)

    public static VertexFormatElement elementPosition() {
        return VertexFormatElement.POSITION;
    }

    public static VertexFormatElement elementColor() {
        return VertexFormatElement.COLOR;
    }

    public static VertexFormatElement elementUv0() {
        return VertexFormatElement.UV0;
    }

    public static VertexFormatElement elementUv() {
        return VertexFormatElement.UV;
    }

    public static VertexFormatElement elementUv1() {
        return VertexFormatElement.UV1;
    }

    public static VertexFormatElement elementUv2() {
        return VertexFormatElement.UV2;
    }

    public static VertexFormatElement elementNormal() {
        return VertexFormatElement.NORMAL;
    }

    // ------------------------------------------------------------------ vertex formats, quads, entity previews, models

    public static com.google.common.collect.ImmutableList<VertexFormatElement> getElements(com.mojang.blaze3d.vertex.VertexFormat format) {
        return com.google.common.collect.ImmutableList.copyOf(format.getElements());
    }

    public static com.google.common.collect.ImmutableList<String> getElementAttributeNames(com.mojang.blaze3d.vertex.VertexFormat format) {
        return com.google.common.collect.ImmutableList.copyOf(format.getElementAttributeNames());
    }

    public static int getIntegerSize(com.mojang.blaze3d.vertex.VertexFormat format) {
        return format.getVertexSize() / 4;
    }

    /** {@code VertexFormat.getOffset(int index)}: the byte offset of the index-th element. */
    public static int getOffset(com.mojang.blaze3d.vertex.VertexFormat format, int index) {
        return format.getOffset(format.getElements().get(index));
    }

    /** {@code new VertexFormat(ImmutableMap<String, VertexFormatElement>)}. */
    public static com.mojang.blaze3d.vertex.VertexFormat newVertexFormat(com.google.common.collect.ImmutableMap<String, VertexFormatElement> elements) {
        com.mojang.blaze3d.vertex.VertexFormat.Builder builder = com.mojang.blaze3d.vertex.VertexFormat.builder();
        elements.forEach((name, element) -> Round10ClientCompat.addTo(builder, name, element));
        return builder.build();
    }

    /** {@code consumer.putBulkData(pose, quad, r, g, b, light, overlay)}: fully opaque. */
    public static void putBulkData(com.mojang.blaze3d.vertex.VertexConsumer consumer, com.mojang.blaze3d.vertex.PoseStack.Pose pose,
            net.minecraft.client.renderer.block.model.BakedQuad quad, float r, float g, float b, int light, int overlay) {
        consumer.putBulkData(pose, quad, r, g, b, 1.0F, light, overlay);
    }

    public static int vertexElementTypeSize(VertexFormatElement.Type type) {
        return type.size();
    }

    /** {@code MultiPlayerGameMode.getPickRange()}. */
    public static float getPickRange(net.minecraft.client.multiplayer.MultiPlayerGameMode mode) {
        var player = Minecraft.getInstance().player;
        return player == null ? 4.5F : (float) player.blockInteractionRange();
    }

    /** {@code InventoryScreen.renderEntityInInventoryFollowsMouse(g, x, y, scale, mouseX, mouseY, entity)}: x and y were the feet, the mouse an offset. */
    public static void renderEntityInInventoryFollowsMouse(GuiGraphics g, int x, int y, int scale, float mouseX, float mouseY,
            net.minecraft.world.entity.LivingEntity entity) {
        int centerY = y - Math.round(entity.getBbHeight() * scale / 2.0F);
        int[] box = previewBox(x, centerY);
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(g, box[0], box[1], box[2], box[3], scale, 0.0625F,
                x - mouseX, centerY - mouseY, entity);
    }

    /** {@code InventoryScreen.renderEntityInInventoryFollowsAngle(g, x, y, scale, angleX, angleY, entity)}: same box as the mouse variant, the angles are passed as they are. */
    public static void renderEntityInInventoryFollowsAngle(GuiGraphics g, int x, int y, int scale, float angleX, float angleY,
            net.minecraft.world.entity.LivingEntity entity) {
        int centerY = y - Math.round(entity.getBbHeight() * scale / 2.0F);
        int[] box = previewBox(x, centerY);
        net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsAngle(g, box[0], box[1], box[2], box[3], scale, 0.0625F,
                angleX, angleY, entity);
    }

    /**
     * 1.21.1's preview methods place the entity at the centre of a box AND scissor the drawing to that box (1.20.1 had a point and no scissor), so
     * a box around the point alone clips the whole entity to a dot. The box is centred on the point and large enough to cover the whole screen.
     */
    private static int[] previewBox(int cx, int cy) {
        var window = Minecraft.getInstance().getWindow();
        int hw = Math.max(cx, window.getGuiScaledWidth() - cx) + 1;
        int hh = Math.max(cy, window.getGuiScaledHeight() - cy) + 1;
        return new int[] {cx - hw, cy - hh, cx + hw, cy + hh};
    }

    public static ResourceLocation getDefaultSkin() {
        return net.minecraft.client.resources.DefaultPlayerSkin.getDefaultTexture();
    }

    public static String getSkinModelName(java.util.UUID id) {
        return net.minecraft.client.resources.DefaultPlayerSkin.get(id).model().id();
    }

    public static void moveCursorToStart(net.minecraft.client.gui.components.EditBox box) {
        box.moveCursorToStart(EditBoxShift1201.shiftPressed(box)); // 1.20.1 read the box's shiftPressed
    }

    public static void putNonPlayerEntity(net.minecraft.client.multiplayer.ClientLevel level, int id, net.minecraft.world.entity.Entity entity) {
        replaceNonPlayerEntity(id, entity, level::getEntity,
                existingId -> level.removeEntity(existingId, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED),
                replacement -> {
                    replacement.setId(id);
                    level.addEntity(replacement);
                });
    }

    /**
     * Replaces an existing client-only entity occupying a synthetic network ID before
     * inserting its successor. Palladium's EnergyBeamEffect uses ID 0 for local
     * transformation effects, so repeated activations must not leave an older
     * EffectEntity registered under the same ID as the new one.
     */
    static <T> void replaceNonPlayerEntity(int id, T entity,
                                           java.util.function.IntFunction<T> getExisting,
                                           java.util.function.IntConsumer removeExisting,
                                           java.util.function.Consumer<T> add) {
        T existing = getExisting.apply(id);
        if (existing == entity) {
            return;
        }
        if (existing != null) {
            removeExisting.accept(id);
        }
        add.accept(entity);
    }

    public static net.minecraft.core.RegistryAccess registryAccess(net.minecraft.client.multiplayer.ClientPacketListener listener) {
        var level = Minecraft.getInstance().level;
        return level != null ? level.registryAccess() : MigrateContext.registries();
    }

    /** The model location a 1.20.1 {@code new ModelResourceLocation(namespace, path, variant)} named. */
    public static ResourceLocation modelId(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    public static String modelPath(net.minecraft.client.resources.model.ModelResourceLocation location) {
        return location.id().getPath();
    }

    /**
     * {@code Gui.GUI_ICONS_LOCATION}: the sheet 1.20.2 split into HUD sprites. A mod drawing its own hearts, armor or attack indicator from it found
     * no texture ("Failed to load texture: minecraft:textures/gui/icons.png", ATM9 pack run); the sheet is composed from the 1.21.1 sprites at the
     * old positions the first time the field is read on the render thread (as for the 1.7.10 and 1.12.2 mods).
     */
    public static ResourceLocation guiIcons() {
        org.kylebeep.legacyconnector.v1_7_10.client.LegacyIcons.ensure();
        return org.kylebeep.legacyconnector.v1_7_10.client.LegacyIcons.LOCATION;
    }

    // ------------------------------------------------------------------ widgets and render types

    /** {@code MultiLineLabel.create(Font, FormattedText, int width)}. */
    public static MultiLineLabel createLabel(Font font, FormattedText text, int width) {
        Component component = text instanceof Component c ? c : Component.literal(text.getString());
        return MultiLineLabel.create(font, component, width);
    }

    /** {@code label.renderCentered(g, x, y)} returned the y below the last line. */
    public static int renderCentered(MultiLineLabel label, GuiGraphics g, int x, int y) {
        label.renderCentered(g, x, y);
        return y + label.getLineCount() * 9;
    }

    public static int renderCentered(MultiLineLabel label, GuiGraphics g, int x, int y, int lineHeight, int color) {
        label.renderCentered(g, x, y, lineHeight, color);
        return y + label.getLineCount() * lineHeight;
    }

    public static int renderLeftAligned(MultiLineLabel label, GuiGraphics g, int x, int y, int lineHeight, int color) {
        label.renderLeftAligned(g, x, y, lineHeight, color);
        return y + label.getLineCount() * lineHeight;
    }

    /**
     * {@code RenderType.glintDirect()}: the item glint; 1.21.1's getFoilBufferDirect takes {@code glint()} where 1.20.1 took this one. A render type of
     * its own that draws exactly as {@code glint()}: mods key maps by the glint types ({@code Map.of(glint, ..., glintDirect, ...)} threw on a
     * duplicate key when both were the same object).
     */
    public static RenderType glintDirect() {
        RenderType t = glintDirect;
        if (t == null) glintDirect = t = twin("legacy_glint_direct", RenderType.glint());
        return t;
    }

    /** {@code RenderType.armorGlint()} (gone in 1.21.1): draws as {@code armorEntityGlint()}, a type of its own for the same reason as {@link #glintDirect}. */
    public static RenderType armorGlint() {
        RenderType t = armorGlint;
        if (t == null) armorGlint = t = twin("legacy_armor_glint", RenderType.armorEntityGlint());
        return t;
    }

    private static volatile RenderType glintDirect;
    private static volatile RenderType armorGlint;

    /** A render type of its own name that sets up, clears and buffers exactly as {@code base}. */
    static RenderType twin(String name, RenderType base) {
        return new RenderType(name, base.format(), base.mode(), base.bufferSize(), base.affectsCrumbling(), base.sortOnUpload(),
                base::setupRenderState, base::clearRenderState) {
            @Override
            public java.util.Optional<RenderType> outline() {
                return base.outline();
            }

            @Override
            public boolean isOutline() {
                return base.isOutline();
            }

            @Override
            public boolean canConsolidateConsecutiveGeometry() {
                return base.canConsolidateConsecutiveGeometry();
            }
        };
    }

    /**
     * The model location 1.20.1 passed to {@code IUnbakedGeometry.bake}/{@code addQuads} (1.21.1 dropped the parameter): the baking context's model
     * name, the model being baked. Loaders read models relative to it and compare it, so it is never null (a context without a name gives a
     * placeholder location of the layer's).
     */
    public static net.minecraft.resources.ResourceLocation modelLocation(net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext context) {
        String name = context == null ? null : context.getModelName();
        net.minecraft.resources.ResourceLocation id = name == null ? null : net.minecraft.resources.ResourceLocation.tryParse(name.replace('#', '_'));
        return id != null ? id : net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "unnamed_geometry");
    }

    // ---- glyph bounds: 1.20.1 measured a glyph's upper edge 3 below the line's (BakedGlyph drew at up - 3), 1.21.1 measures it from the line

    /** {@code SheetGlyphInfo.getUp()}. */
    public static float glyphUp(com.mojang.blaze3d.font.SheetGlyphInfo glyph) {
        return glyph.getTop() + 3.0F;
    }

    /** {@code SheetGlyphInfo.getDown()}. */
    public static float glyphDown(com.mojang.blaze3d.font.SheetGlyphInfo glyph) {
        return glyph.getBottom() + 3.0F;
    }

    /** {@code SheetGlyphInfo.getBearingY()}, the same edge. */
    public static float glyphBearingY(com.mojang.blaze3d.font.SheetGlyphInfo glyph) {
        return 10.0F - glyph.getBearingTop();
    }
}
