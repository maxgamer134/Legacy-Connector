package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** Item rendering through the modern item renderer, into the active render context. */
public class RenderItem extends Render {
    public boolean renderWithColor = true;
    public float zLevel;
    public static boolean renderInFrame;

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (entity instanceof EntityItem item) doRender(item, x, y, z, yaw, partialTicks);
    }

    public void doRender(EntityItem entity, double x, double y, double z, float yaw, float partialTicks) {
        mcc$renderItem(entity, x, y, z, partialTicks, false);
    }

    public void mcc$renderIngredientPreview(EntityItem entity, double x, double y, double z, float yaw, float partialTicks) {
        mcc$renderItem(entity, x, y, z, partialTicks, true);
    }

    private void mcc$renderItem(EntityItem entity, double x, double y, double z, float partialTicks, boolean preview) {
        ItemStack stack = entity.getEntityItem();
        var pose = RenderContext.pose();
        if (stack == null || pose == null) return;
        if (!preview) {
            // a mod's own item entity in the world looks like any other, unless its renderer has a say in it
            if (!renderInFrame && getClass() == RenderItem.class && HostedVanillaDraw.item(entity, x, y, z, partialTicks)) return;
            var textures = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
            bindEntityTexture(entity);
            org.kylebeep.legacyconnector.v1_7_10.client.DroppedItemLook.draw(this, entity, x, y, z, partialTicks, textures, field_147909_c);
            bindEntityTexture(entity);
            return;
        }
        var modern = stack.mcc$modern();
        if (modern.isEmpty()) return;
        var mc = Minecraft.getInstance();
        var renderer = mc.getItemRenderer();
        var model = renderer.getModel(modern, (net.minecraft.world.level.Level) (Object) mc.level, null, 0);
        pose.pushPose();
        try {
            pose.translate(x, y, z);
            if (shouldBob()) pose.translate(0, Math.sin(((entity.mcc$entity == null ? 0 : entity.mcc$entity.tickCount) + partialTicks) / 10.0F) * 0.1F + 0.1F, 0);
            if (!model.isGui3d()) pose.mulPose(mc.gameRenderer.getMainCamera().rotation());
            // The GROUND transform supplies the dropped size for both items and blocks.
            renderer.render(modern, ItemDisplayContext.GROUND, false, pose, RenderContext.buffers(), RenderContext.light(), RenderContext.overlay(), model);
        } finally {
            pose.popPose();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        if (!(entity instanceof EntityItem item) || item.getEntityItem() == null) return null;
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager().getResourceLocation(item.getEntityItem().getItemSpriteNumber());
    }

    /** Draws the item alone: 1.7.10 left an enchanted item's shimmer to {@link #renderItemAndEffectIntoGUI}. */
    public void renderItemIntoGUI(FontRenderer font, TextureManager tm, ItemStack stack, int x, int y) {
        renderItemIntoGUI(font, tm, stack, x, y, false);
    }

    /** A GUI drew its slot items at {@code zLevel} 100; anything it raised above that (the stack on the mouse: 200) goes in front of them. */
    private void raised(Runnable draw) {
        var gui = RenderContext.gui();
        float lift = zLevel - 100.0F;
        if (gui == null || lift <= 0.0F) {
            draw.run();
            return;
        }
        gui.pose().pushPose();
        try {
            gui.pose().translate(0.0F, 0.0F, lift);
            draw.run();
        } finally {
            gui.pose().popPose();
        }
    }

    /**
     * Draws a stack in the active screen. 1.7.10 set glColor to the item's colour first when drawing in colour, so the colour
     * left by earlier text does not tint it (Tinkers' manual drew its recipe items black after its black captions).
     */
    public static void drawInGui(ItemStack stack, int x, int y, boolean inColor) {
        drawInGui(stack, x, y, inColor, 0.0F, true);
    }

    /** The stack as it is drawn, without the enchanted shimmer when that was not asked for. */
    private static net.minecraft.world.item.ItemStack mcc$shown(ItemStack stack, boolean effect) {
        var shown = stack.mcc$displayStack();
        if (effect || !shown.hasFoil()) return shown;
        var plain = shown.copy();
        plain.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        return plain;
    }

    private static void drawInGui(ItemStack stack, int x, int y, boolean inColor, float depth, boolean effect) {
        if (stack == null) return;
        if (inColor) RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
        var gui = RenderContext.gui();
        if (gui != null && mcc$isItemless(stack)) mcc$drawFlat(gui, stack, x, y);
        else if (gui != null) gui.renderItem(mcc$shown(stack, effect), x, y);
        else drawGuiIconInWorld(stack, x, y, depth);
        if (mcc$lightOnAfter(stack)) RenderContext.setLighting(true);
    }

    /**
     * Whether 1.7.10 left GL_LIGHTING on after the stack in a slot, however the caller had it: after every flat icon (renderItemIntoGUI) and after a
     * renderer of the mod's own without INVENTORY_BLOCK (Forge's renderInventoryItem). A block in 3D and a renderer with INVENTORY_BLOCK left it alone.
     */
    static boolean mcc$lightOnAfter(ItemStack stack) {
        var item = stack.getItem();
        if (item == null) return false;
        var type = legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.INVENTORY;
        // a renderer drawing its own stack's plain icon is not asked again
        var own = org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer.isDrawingInventory(item) ? null
                : legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(stack, type);
        try {
            if (own != null) return !own.shouldUseRenderHelper(type, stack, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.INVENTORY_BLOCK);
            return mcc$flat(stack);
        } catch (RuntimeException | LinkageError e) {
            return false; // the drawing itself has reported a renderer or block that fails
        }
    }

    /** A block the game has no item for any more (water, lava, fire, a portal): 1.7.10 had one, with an icon (the Infernal Furnace's lava, #152). */
    static boolean mcc$isItemless(ItemStack stack) {
        return stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock && stack.mcc$modern().isEmpty()
                && org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.toModern(stack.getItem(), 1, stack.getItemDamage()).isEmpty();
    }

    /** As 1.7.10 drew an item that is no block in 3D: its icon, 16 by 16. */
    private static void mcc$drawFlat(net.minecraft.client.gui.GuiGraphics gui, ItemStack stack, int x, int y) {
        var icon = stack.getIconIndex();
        if (icon == null) return;
        RenderContext.bindTexture(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.locationBlocksTexture.mcc$modern());
        gui.pose().pushPose();
        try {
            gui.pose().translate(0.0F, 0.0F, 150.0F); // where the game draws an item
            new legacyconnector.v1_7_10.net.minecraft.client.gui.Gui().drawTexturedModelRectFromIcon(x, y, icon, 16, 16);
        } finally {
            gui.pose().popPose();
        }
    }

    /** Nesting of {@link #drawGuiIconInWorld}: an item renderer drawing its own stack this way must not recurse. */
    private static int mcc$worldIconDepth;

    /**
     * A GUI item drawn outside a screen: tile entity renderers scaled the matrix down to pixels and drew the slot icon flat onto a
     * block face (a cache block showing its contents, #293). The slot transform of a screen, applied to the current matrix; the model
     * is moved in front of the origin so a flattened block icon does not sink into the face.
     */
    private static void drawGuiIconInWorld(ItemStack stack, int x, int y, float depth) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null || mcc$worldIconDepth > 1) return;
        var modern = stack.mcc$displayStack();
        if (modern.isEmpty()) return;
        if (org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer.isDrawingInventory(stack.getItem())) {
            // an IItemRenderer drawing its own stack's plain icon first (it then adds overlays): not the renderer again
            pose.pushPose();
            try {
                pose.translate(x + 8.0F, y + 8.0F, 8.5F + Math.max(0.0F, depth));
                pose.scale(16.0F, -16.0F, 16.0F);
                pose.translate(-0.5F, -0.5F, -0.5F);
                org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer.drawPlainIcon(stack, pose, buffers, RenderContext.vertexLight(), RenderContext.overlay());
            } finally {
                pose.popPose();
            }
            return;
        }
        pose.pushPose();
        mcc$worldIconDepth++;
        try {
            var minecraft = Minecraft.getInstance();
            var renderer = minecraft.getItemRenderer();
            var model = renderer.getModel(modern, (net.minecraft.world.level.Level) (Object) minecraft.level, null, 0);
            pose.translate(x + 8.0F, y + 8.0F, 8.5F + Math.max(0.0F, depth));
            pose.scale(16.0F, -16.0F, 16.0F);
            boolean own = org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer.hasInventoryRenderer(stack);
            mcc$guiLit(own || model.isGui3d(), () -> RenderContext.guiItemInWorld(() -> renderer.render(modern, ItemDisplayContext.GUI, false, pose, buffers,
                    RenderContext.vertexLight(), RenderContext.overlay(), model)));
        } finally {
            mcc$worldIconDepth--;
            pose.popPose();
        }
    }

    /**
     * renderItemIntoGUI's lighting: a block in 3D is lit as the caller has it, a flat icon is not lit and leaves the lighting on after it. An item with a
     * renderer of its own ({@code keep} too) has it switched where that one is called.
     */
    static void mcc$guiLit(boolean keep, Runnable item) {
        if (!keep) RenderContext.setLighting(false);
        item.run();
        if (!keep) RenderContext.setLighting(true);
    }

    public void renderItemAndEffectIntoGUI(FontRenderer font, TextureManager tm, ItemStack stack, int x, int y) {
        renderItemIntoGUI(font, tm, stack, x, y, true);
    }

    public void renderItemOverlayIntoGUI(FontRenderer font, TextureManager tm, ItemStack stack, int x, int y) {
        renderItemOverlayIntoGUI(font, tm, stack, x, y, null);
    }

    public void renderItemOverlayIntoGUI(FontRenderer font, TextureManager tm, ItemStack stack, int x, int y, String text) {
        var gui = RenderContext.gui();
        if (gui != null && stack != null) raised(() -> gui.renderItemDecorations(mcc$font(font), stack.mcc$count() > 0 ? stack.mcc$modern() : stack.mcc$asOne(), x, y, text));
    }

    /** The font that writes the count: a mod's own, or the game's. */
    private static net.minecraft.client.gui.Font mcc$font(FontRenderer font) {
        var own = org.kylebeep.legacyconnector.v1_7_10.client.LegacyFont1710.of(font);
        return own != null ? own : Minecraft.getInstance().font;
    }

    /** Forge hooks that custom renderers override. */
    public boolean shouldBob() {
        return true;
    }

    public boolean shouldSpreadItems() {
        return true;
    }

    public byte getMiniBlockCount(ItemStack stack, byte original) {
        return original;
    }

    public byte getMiniItemCount(ItemStack stack, byte original) {
        return original;
    }

    /** 1.6.4: how many copies of a dropped block are drawn for a stack (1 to 5, by its size). */
    public byte getMiniBlockCount(ItemStack stack) {
        int size = ItemStack.mcc$get$stackSize(stack);
        return (byte) (size > 40 ? 5 : size > 20 ? 4 : size > 5 ? 3 : size > 1 ? 2 : 1);
    }

    /** 1.6.4: how many copies of a dropped item are drawn for a stack (1 to 4, by its size). */
    public byte getMiniItemCount(ItemStack stack) {
        int size = ItemStack.mcc$get$stackSize(stack);
        return (byte) (size > 31 ? 4 : size > 15 ? 3 : size > 1 ? 2 : 1);
    }

    private static RenderItem mcc$instance;

    public static synchronized RenderItem getInstance() {
        if (mcc$instance == null) mcc$instance = new RenderItem();
        return mcc$instance;
    }

    public void renderIcon(int x, int y, legacyconnector.v1_7_10.net.minecraft.util.IIcon icon, int width, int height) {
        legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.mcc$iconAt(x, y, icon, width, height, zLevel);
    }

    /**
     * The enchantment glint over a GUI item at (x, y): a 20x20 quad (2 pixels of margin) in the modern glint render type,
     * which scrolls the glint texture and only touches pixels the item drew at this depth (1.7.10 drew it with depth EQUAL).
     */
    public void renderEffect(TextureManager manager, int x, int y) {
        var pose = RenderContext.pose();
        var buffers = RenderContext.buffers();
        if (pose == null || buffers == null) return;
        var vc = buffers.getBuffer(net.minecraft.client.renderer.RenderType.glint());
        var last = pose.last();
        float x0 = x - 2, y0 = y - 2, x1 = x0 + 20, y1 = y0 + 20;
        vc.addVertex(last, x0, y1, zLevel).setUv(0.0F, 1.0F);
        vc.addVertex(last, x1, y1, zLevel).setUv(1.0F, 1.0F);
        vc.addVertex(last, x1, y0, zLevel).setUv(1.0F, 0.0F);
        vc.addVertex(last, x0, y0, zLevel).setUv(0.0F, 0.0F);
    }

    private static final ClassValue<Boolean> OWN_EFFECT = legacyconnector.v1_7_10.net.minecraft.client.gui.Gui.mcc$overrides(RenderItem.class, "renderEffect",
            TextureManager.class, int.class, int.class);

    /** Whether 1.7.10 drew the stack as an icon, not as a block in 3D. */
    static boolean mcc$flat(ItemStack stack) {
        var block = stack.getItem() == null ? null : legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(stack.getItem());
        return stack.getItemSpriteNumber() != 0 || block == null
                || !legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(block.getRenderType());
    }

    public void renderItemIntoGUI(FontRenderer font, TextureManager tm, ItemStack stack, int x, int y, boolean renderEffect) {
        // a subclass with a shimmer of its own draws that one, on flat icons as 1.7.10 did
        boolean own = renderEffect && stack != null && OWN_EFFECT.get(getClass()) && stack.mcc$displayStack().hasFoil() && mcc$flat(stack);
        raised(() -> {
            drawInGui(stack, x, y, renderWithColor, zLevel, renderEffect && !own);
            if (own) this.renderEffect(tm, x, y);
        });
    }

    /** A plain quad in the given colour (the bar of a damaged item). */
    private void renderQuad(legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator tessellator, int x, int y, int width, int height, int color) {
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(color);
        tessellator.addVertex(x, y, 0.0D);
        tessellator.addVertex(x, y + height, 0.0D);
        tessellator.addVertex(x + width, y + height, 0.0D);
        tessellator.addVertex(x + width, y, 0.0D);
        tessellator.draw();
    }
}
