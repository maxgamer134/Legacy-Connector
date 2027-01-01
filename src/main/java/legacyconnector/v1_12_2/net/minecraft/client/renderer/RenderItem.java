package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.client.Models1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.12.2's item renderer: items are drawn by the game's item renderer into the render context (a screen's GuiGraphics for the GUI
 * methods, the current matrix and buffers elsewhere), so models, overrides, tints and the enchantment glint are the game's.
 */
public class RenderItem implements legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManagerReloadListener {
    private static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation RES_ITEM_GLINT =
            new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/misc/enchanted_item_glint.png");
    private static RenderItem instance;
    public float zLevel;
    private final ItemModelMesher itemModelMesher;
    private final TextureManager textureManager;
    private final ItemColors itemColors;
    private boolean notRenderingEffectsInGUI = true;

    public RenderItem(TextureManager p_i46552_1_, ModelManager p_i46552_2_, ItemColors p_i46552_3_) {
        textureManager = p_i46552_1_;
        itemModelMesher = new legacyconnector.v1_12_2.net.minecraftforge.client.ItemModelMesherForge(p_i46552_2_);
        itemColors = p_i46552_3_;
    }

    /** Resource reload: the modern game reloads its own item models, so nothing to rebuild here. */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager resourceManager) {
    }

    /** The game's item renderer (Minecraft.getRenderItem()). */
    public static synchronized RenderItem mcc$instance() {
        if (instance == null) instance = new RenderItem(TextureManager.mcc$instance(), ModelManager.mcc$instance(), ItemColors.mcc$instance());
        return instance;
    }

    public ItemModelMesher getItemModelMesher() {
        return itemModelMesher;
    }

    public void isNotRenderingEffectsInGUI(boolean isNot) {
        notRenderingEffectsInGUI = isNot;
    }

    private static net.minecraft.client.renderer.entity.ItemRenderer modernRenderer() {
        return net.minecraft.client.Minecraft.getInstance().getItemRenderer();
    }

    /** Draws a model at the current matrix with no display transform (the caller applied it). */
    public void renderItem(ItemStack stack, IBakedModel model) {
        if (stack == null || stack.isEmpty() || model == null) return;
        var pose = RenderContext.pose();
        if (pose == null) return;
        pose.pushPose();
        try {
            // (the modern renderer moves the model by half a block itself, as vanilla's renderItem did)
            var modern = Models1122.modern(model);
            org.kylebeep.legacyconnector.v1_12_2.client.ItemDraws18.before(pose, modern);
            modernRenderer().render(Stacks1122.toModern(stack), ItemDisplayContext.NONE, false, pose, RenderContext.buffers(), RenderContext.vertexLight(),
                    RenderContext.overlay(), modern);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item model", e);
        } finally {
            pose.popPose();
        }
    }

    public boolean shouldRenderItemIn3D(ItemStack stack) {
        IBakedModel model = itemModelMesher.getItemModel(stack);
        return model != null && model.isGui3d();
    }

    public void renderItem(ItemStack stack, ItemCameraTransforms.TransformType cameraTransformType) {
        renderStatic(stack, cameraTransformType, false, null);
    }

    public IBakedModel getItemModelWithOverrides(ItemStack stack, World worldIn, EntityLivingBase entitylivingbaseIn) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        var living = entitylivingbaseIn != null && entitylivingbaseIn.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
        return Models1122.legacy(modernRenderer().getModel(Stacks1122.toModern(stack), level, living, 0));
    }

    public void renderItem(ItemStack stack, EntityLivingBase entitylivingbaseIn, ItemCameraTransforms.TransformType transform, boolean leftHanded) {
        renderStatic(stack, transform, leftHanded, entitylivingbaseIn);
    }

    private void renderStatic(ItemStack stack, ItemCameraTransforms.TransformType type, boolean leftHanded, EntityLivingBase entity) {
        if (stack == null || stack.isEmpty()) return;
        var pose = RenderContext.pose();
        if (pose == null) return;
        try {
            var living = entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
            var modernStack = Stacks1122.toModern(stack);
            var model = modernRenderer().getModel(modernStack, net.minecraft.client.Minecraft.getInstance().level, living, 0);
            // coremod hook site (no-op unless listed): the modern draw asks the held-item hooks for this stack and holder (CoremodSitesRender1122.itemDraw)
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.staticDrawStart(living, modernStack);
            pose.pushPose();
            try {
                org.kylebeep.legacyconnector.v1_12_2.client.ItemDraws18.before(pose, type.mcc$modern(), model);
                modernRenderer().render(modernStack, type.mcc$modern(), leftHanded, pose, RenderContext.buffers(), RenderContext.vertexLight(), RenderContext.overlay(), model);
            } finally {
                pose.popPose();
                org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.staticDrawEnd();
            }
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item", e);
        }
    }

    public void renderItemIntoGUI(ItemStack stack, int x, int y) {
        // 1.12.2's renderItemIntoGUI skipped the effect hooks of renderItemAndEffectIntoGUI (CoremodSitesRender1122.guiItem)
        boolean plain = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.plainGuiItem;
        org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.plainGuiItem = true;
        try {
            if (mcc$ownGuiModel(getClass())) renderItemModelIntoGUI(stack, x, y, getItemModelWithOverrides(stack, null, null));
            else renderGui(stack, x, y, null);
        } finally {
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.plainGuiItem = plain;
        }
    }

    public void renderItemAndEffectIntoGUI(ItemStack stack, int xPosition, int yPosition) {
        var minecraft = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        renderItemAndEffectIntoGUI(legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$player(minecraft), stack, xPosition, yPosition);
    }

    public void renderItemAndEffectIntoGUI(EntityLivingBase entity, ItemStack stack, int x, int y) {
        float previousZ = zLevel;
        // Vanilla raised this entry point by 50; world renderers include that depth in their face transforms.
        zLevel += 50.0F;
        try {
            if (stack == null || stack.isEmpty()) return;
            if (mcc$ownGuiModel(getClass())) renderItemModelIntoGUI(stack, x, y, getItemModelWithOverrides(stack, null, entity));
            else renderGui(stack, x, y, entity);
        } finally {
            zLevel = previousZ;
        }
    }

    /** Through the screen's GuiGraphics (the item is drawn at once, in front of what came before, at the legacy z level). */
    private void renderGui(ItemStack stack, int x, int y, EntityLivingBase entity) {
        if (stack == null || stack.isEmpty()) return;
        var gui = RenderContext.gui();
        if (gui == null) {
            var holder = entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l ? l : null;
            renderGuiInWorld(stack, x, y, modernRenderer().getModel(Stacks1122.toModern(stack), net.minecraft.client.Minecraft.getInstance().level, holder, 0));
            return;
        }
        gui.pose().pushPose();
        try {
            // GuiGraphics already starts at 150; the legacy base transform starts at 100.
            if (zLevel != 50.0F) gui.pose().translate(0.0F, 0.0F, zLevel - 50.0F);
            // the holder the caller named decides what a model shows (a drawn bow, a compass); with none, the game draws it for nobody
            if (entity != null && entity.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) gui.renderItem(l, Stacks1122.toModern(stack), x, y, 0);
            else gui.renderFakeItem(Stacks1122.toModern(stack), x, y);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item in a screen", e);
        } finally {
            gui.pose().popPose();
        }
    }

    /**
     * A GUI item drawn from a world renderer: 1.12's method was only a transform and the model, so tile entity renderers scaled the matrix to a
     * pixel and drew the slot icon flat onto a block face (Thermal Expansion's Cache, #311).
     */
    private void renderGuiInWorld(ItemStack stack, int x, int y, net.minecraft.client.resources.model.BakedModel given) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null) return;
        pose.pushPose();
        try {
            var modern = Stacks1122.toModern(stack);
            var minecraft = net.minecraft.client.Minecraft.getInstance();
            var model = given != null ? given : modernRenderer().getModel(modern, minecraft.level, null, 0);
            pose.translate(x + 8.0F, y + 8.0F, 100.0F + zLevel);
            pose.scale(16.0F, -16.0F, 16.0F);
            mcc$guiLit(model.isGui3d(), () -> RenderContext.guiItemInWorld(() -> modernRenderer().render(modern, ItemDisplayContext.GUI, false, pose, buffers,
                    RenderContext.vertexLight(), RenderContext.overlay(), model)));
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing a GUI item in the world", e);
        } finally {
            pose.popPose();
        }
    }

    /** A solid rectangle of one colour (durability bars). */
    public void draw(BufferBuilder renderer, int x, int y, int width, int height, int red, int green, int blue, int alpha) {
        renderer.begin(7, legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR);
        renderer.pos(x, y, 0.0D).color(red, green, blue, alpha).endVertex();
        renderer.pos(x, y + height, 0.0D).color(red, green, blue, alpha).endVertex();
        renderer.pos(x + width, y + height, 0.0D).color(red, green, blue, alpha).endVertex();
        renderer.pos(x + width, y, 0.0D).color(red, green, blue, alpha).endVertex();
        Tessellator.getInstance().draw();
    }

    // ------------------------------------------------------------------ overlays and raw model drawing (area R1)

    /** The stack count, durability bar and cooldown shade over a slot (the modern GUI's item decorations). */
    public void renderItemOverlays(legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer fr, ItemStack stack, int xPosition, int yPosition) {
        renderItemOverlayIntoGUI(fr, stack, xPosition, yPosition, null);
    }

    public void renderItemOverlayIntoGUI(legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer fr, ItemStack stack, int xPosition, int yPosition, String text) {
        if (stack == null || stack.isEmpty()) return;
        var gui = RenderContext.gui();
        if (gui == null) return;
        gui.pose().pushPose();
        try {
            if (zLevel != 0) gui.pose().translate(0.0F, 0.0F, zLevel);
            // a mod's own font writes the count; chosen there: two font types joined here would load the client's Font on a dedicated server
            gui.renderItemDecorations(org.kylebeep.legacyconnector.v1_12_2.client.LegacyFont1122.orGame(fr), Stacks1122.toModern(stack), xPosition, yPosition, text);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing item overlays", e);
        } finally {
            gui.pose().popPose();
        }
    }

    /** A model's quads at the current matrix with the stack's tints (no display transform, no glint). */
    public void renderModel(IBakedModel model, ItemStack stack) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null || model == null) return;
        var takenSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.ITEM_TAKEN_MODEL; // coremod hook site (no-op unless listed)
        if (takenSite.listed() && takenSite.active() && takenSite.cancels(stack, null, ItemCameraTransforms.TransformType.GUI, true)) return;
        try {
            // a model baked with a mod's private sprite (uvs over a texture of its own, which the mod bound before drawing: Techguns' OBJ guns)
            // draws with the bound texture; through the block atlas its uvs sampled a corner of the atlas and the gun came out black
            var buffer = mcc$ownSheet(model) ? org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.modelBuffer()
                    : buffers.getBuffer(RenderContext.gui() != null && !RenderContext.isLightingEnabled()
                            ? org.kylebeep.legacyconnector.v1_7_10.client.LegacyRenderTypes.guiUnlit(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS)
                            : org.kylebeep.legacyconnector.client.DrawnInOrder.of(net.minecraft.client.renderer.Sheets.translucentItemSheet()));
            modernRenderer().renderModelLists(Models1122.modern(model), stack == null ? net.minecraft.world.item.ItemStack.EMPTY : Stacks1122.toModern(stack),
                    RenderContext.vertexLight(), RenderContext.overlay(), pose, buffer);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item model's quads", e);
        }
    }

    /** Whether the model's quads use a sprite spanning a texture of its own ({@code TextureAtlasSprite.mcc$ownSheet}). */
    private static boolean mcc$ownSheet(IBakedModel model) {
        if (model instanceof org.kylebeep.legacyconnector.v1_12_2.client.Models1122.LegacyView) return false;
        try {
            for (var quad : model.getQuads(null, null, 0L)) {
                return quad.getSprite() != null && quad.getSprite().mcc$ownSheet();
            }
            for (legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.values()) {
                for (var quad : model.getQuads(null, side, 0L)) {
                    return quad.getSprite() != null && quad.getSprite().mcc$ownSheet();
                }
            }
        } catch (RuntimeException e) {
            // a model that cannot list its quads without a state: the atlas, as before
        }
        return false;
    }

    /** 1.12's quad loop: each quad into the buffer, tinted by the stack's item colours (or the given colour where the quad has no tint). */
    public void renderQuads(BufferBuilder renderer, java.util.List<legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad> quads, int color,
            ItemStack stack) {
        boolean flag = color == -1 && stack != null && !stack.isEmpty();
        for (var quad : quads) {
            int i = color;
            if (flag && quad.hasTintIndex()) {
                i = legacyconnector.v1_12_2.net.minecraft.client.renderer.color.ItemColors.mcc$instance().colorMultiplier(stack, quad.getTintIndex());
                i = i | -16777216;
            }
            legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline.LightUtil.renderQuadColor(renderer, quad, i);
        }
    }

    /** A model's quads in one ARGB colour. */
    public void renderModel(IBakedModel model, int color) {
        mcc$quads(model, org.kylebeep.legacyconnector.client.DrawnInOrder.of(net.minecraft.client.renderer.Sheets.translucentItemSheet()), color);
    }

    /** 1.12's renderModel(model, color, stack): in one colour, or with the stack's tints when the colour is -1 (mixins shadow it). */
    public void renderModel(IBakedModel model, int color, ItemStack stack) {
        if (color == -1 && stack != null && !stack.isEmpty()) renderModel(model, stack);
        else renderModel(model, color);
    }

    /**
     * The enchantment glint over a model. 1.12.2 drew it in the colour -8372020 (both passes), which coremods answered instead; another colour draws
     * the tinted glint (TintedGlint1122), as the game's own item glint does then.
     */
    public void renderEffect(IBakedModel model) {
        // coremod hook site (no-op unless listed): the glint colour hooks (CoremodSitesR8A1122.GLINT_TINT)
        int color = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.glintColor();
        net.minecraft.client.renderer.RenderType tinted = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.vanillaGlint(color) ? null
                : org.kylebeep.legacyconnector.v1_12_2.client.TintedGlint1122.tinted(net.minecraft.client.renderer.RenderType.glint(), RenderContext.buffers());
        if (tinted != null) mcc$quads(model, tinted, color | 0xFF000000);
        else mcc$quads(model, net.minecraft.client.renderer.RenderType.glint(), -1);
    }

    private void mcc$quads(IBakedModel model, net.minecraft.client.renderer.RenderType type, int color) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null || model == null) return;
        try {
            var modern = Models1122.modern(model);
            var buffer = RenderContext.legacyLit(buffers.getBuffer(type));
            var random = net.minecraft.util.RandomSource.create();
            float a = (color >> 24 & 255) / 255.0F, r = (color >> 16 & 255) / 255.0F, g = (color >> 8 & 255) / 255.0F, b = (color & 255) / 255.0F;
            if (color == -1) a = r = g = b = 1.0F;
            float alpha = a, red = r, green = g, blue = b;
            org.kylebeep.legacyconnector.v1_12_2.client.PerspectiveDraw1122.asked(model, () -> {
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                    random.setSeed(42L);
                    var quads = modern.getQuads(null, d, random);
                    org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.markDrawn(quads);
                    for (var quad : quads) buffer.putBulkData(pose.last(), quad, red, green, blue, alpha, RenderContext.vertexLight(), RenderContext.overlay());
                }
                random.setSeed(42L);
                var rest = modern.getQuads(null, null, random);
                org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.markDrawn(rest);
                for (var quad : rest) buffer.putBulkData(pose.last(), quad, red, green, blue, alpha, RenderContext.vertexLight(), RenderContext.overlay());
            });
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item model's quads", e);
        }
    }

    // ------------------------------------------------------------------ registration and model drawing (runtime list, client)

    /** Shows {@code item}'s subtype with the item model of that name ({@code <identifier>#inventory}). */
    public void registerItem(legacyconnector.v1_12_2.net.minecraft.item.Item itm, int subType, String identifier) {
        itemModelMesher.register(itm, subType, new legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation(identifier, "inventory"));
    }

    /** {@link #registerItem} for a block's item; a block without one has nothing to show. */
    public void registerBlock(legacyconnector.v1_12_2.net.minecraft.block.Block blk, int subType, String identifier) {
        var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(blk);
        if (item != null) registerItem(item, subType, identifier);
    }

    /** Draws a stack with the given model under a display transform, at the current matrix. */
    public void renderItemModel(ItemStack stack, IBakedModel bakedmodel, ItemCameraTransforms.TransformType transform, boolean leftHanded) {
        if (stack == null || stack.isEmpty() || bakedmodel == null) return;
        var pose = RenderContext.pose();
        if (pose == null) return;
        var displaySite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.ITEM_DISPLAY_MODEL; // coremod hook site (no-op unless listed)
        if (displaySite.listed() && displaySite.active()) displaySite.fire(stack, bakedmodel, transform, leftHanded);
        boolean rescaled = RenderContext.rescaleNormal();
        pose.pushPose();
        try {
            RenderContext.setRescaleNormal(true); // as 1.12.2 had it for every item model
            var modern = Models1122.modern(bakedmodel);
            var context = transform == null ? ItemDisplayContext.NONE : transform.mcc$modern();
            org.kylebeep.legacyconnector.v1_12_2.client.ItemDraws18.before(pose, context, modern);
            modernRenderer().render(Stacks1122.toModern(stack), context, leftHanded, pose, RenderContext.buffers(), RenderContext.vertexLight(), RenderContext.overlay(), modern);
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item model", e);
        } finally {
            pose.popPose();
            RenderContext.setRescaleNormal(rescaled);
        }
    }

    private static final ClassValue<Boolean> OWN_GUI_MODEL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != RenderItem.class; c = c.getSuperclass()) {
                try {
                    c.getDeclaredMethod("renderItemModelIntoGUI", ItemStack.class, int.class, int.class, IBakedModel.class);
                    return true;
                } catch (NoSuchMethodException e) {
                    // the class above may have it
                } catch (LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    /** Whether a mod's item renderer draws GUI items its own way, so the two entry points have to ask it, as 1.12.2's did. */
    static boolean mcc$ownGuiModel(Class<?> type) {
        return OWN_GUI_MODEL.get(type);
    }

    /** Draws a stack with the given model in a GUI slot at (x, y), as the screen draws items (16x16, GUI transform, flat lighting for 2D models). */
    public void renderItemModelIntoGUI(ItemStack stack, int x, int y, IBakedModel bakedmodel) {
        if (stack == null || stack.isEmpty() || bakedmodel == null) return;
        var modelSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.GUI_ITEM_MODEL; // coremod hook site (no-op unless listed)
        if (modelSite.listed() && modelSite.active()) modelSite.fire(stack, x, y, bakedmodel);
        var gui = RenderContext.gui();
        if (gui == null) {
            renderGuiInWorld(stack, x, y, Models1122.modern(bakedmodel));
            return;
        }
        var modern = Models1122.modern(bakedmodel);
        gui.pose().pushPose();
        try {
            gui.pose().translate((float) (x + 8), (float) (y + 8), 100.0F + zLevel);
            gui.pose().scale(16.0F, -16.0F, 16.0F);
            boolean flat = !modern.usesBlockLight();
            if (flat) com.mojang.blaze3d.platform.Lighting.setupForFlatItems();
            modernRenderer().render(Stacks1122.toModern(stack), ItemDisplayContext.GUI, false, gui.pose(), gui.bufferSource(), 15728880,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, modern);
            gui.flush();
            if (flat) com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        } catch (RuntimeException e) {
            org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("drawing an item model in a screen", e);
        } finally {
            gui.pose().popPose();
        }
    }

    /** The GUI slot transform 1.12 applied before drawing an item model: to the slot's centre, y flipped, 16 units per block. */
    public void setupGuiTransform(int xPosition, int yPosition, boolean isGui3d) {
        GlStateManager.translate((float) xPosition, (float) yPosition, 100.0F + zLevel);
        GlStateManager.translate(8.0F, 8.0F, 0.0F);
        GlStateManager.scale(1.0F, -1.0F, 1.0F);
        GlStateManager.scale(16.0F, 16.0F, 16.0F);
        guiLighting(isGui3d);
    }

    /** Draws a GUI item in the world with the lighting and normals 1.8.9 to 1.12.2 drew it with, and leaves both off after it as they did. */
    static void mcc$guiLit(boolean isGui3d, Runnable item) {
        if (!GlStateManager.mcc$rescaleHidden) GlStateManager.enableRescaleNormal();
        guiLighting(isGui3d);
        item.run();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableLighting();
    }

    /** The end of setupGuiTransform in 1.8.9 to 1.12.2: a 3D model is lit and a flat one is not, whatever the caller had set. */
    private static void guiLighting(boolean isGui3d) {
        if (isGui3d) GlStateManager.enableLighting();
        else GlStateManager.disableLighting();
    }
}
