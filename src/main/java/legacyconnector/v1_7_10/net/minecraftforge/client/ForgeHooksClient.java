package legacyconnector.v1_7_10.net.minecraftforge.client;

/**
 * Forge client hooks. {@code worldRenderPass} is the world pass being meshed (0 cut out, 1 translucent): block renderers
 * that draw in both passes (BuildCraft pipes) read it to decide what to emit. -1 outside chunk meshing.
 */
public class ForgeHooksClient {
    /** The stencil bits of the game's framebuffer (the modern one has a stencil buffer of 8 bits). */
    static int stencilBits = 8;

    /** Phantom: legacy code reads it through {@link #mcc$get$worldRenderPass} (per thread, as several chunk threads mesh at once). */
    public static int worldRenderPass = -1;
    private static final ThreadLocal<int[]> WORLD_PASS = ThreadLocal.withInitial(() -> new int[] {-1});

    public static int mcc$get$worldRenderPass() {
        return WORLD_PASS.get()[0];
    }

    public static void mcc$set$worldRenderPass(int pass) {
        WORLD_PASS.get()[0] = pass;
    }

    /** Forge 1.4.7: binds a mod's texture file (a whole sprite sheet or image); the unit argument was the texture slot. */
    /**
     * Forge's addition to the title screen: the branding lines ("Minecraft 1.7.10", "Forge ...", "n mods loaded") at its bottom left. The
     * modern title screen draws its own branding, so mods that replace the legacy menu (and call this from their {@code drawScreen}) get the
     * lines drawn by the legacy screen.
     */
    public static void renderMainMenu(legacyconnector.v1_7_10.net.minecraft.client.gui.GuiMainMenu gui,
            legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer font, int width, int height) {
        java.util.List<String> brandings = new java.util.ArrayList<>(legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler.instance().getBrandings(true));
        java.util.Collections.reverse(brandings);
        for (int i = 0; i < brandings.size(); i++) {
            String brand = brandings.get(i);
            if (brand != null && !brand.isEmpty()) gui.drawString(font, brand, 2, height - (10 + i * (font.FONT_HEIGHT + 1)), 16777215);
        }
    }

    /** A handler of Forge 1.4.7 and older ({@code IRenderContextHandler}) for a sheet bound with a sub id. */
    private record Context(Runnable before, Runnable after) {}

    private static final java.util.Map<String, Context> CONTEXTS = new java.util.concurrent.ConcurrentHashMap<>();
    /** The handler whose draws are under way (render thread). */
    private static Context context;

    /**
     * Forge 1.4.7 {@code registerRenderContextHandler}: {@code before} runs when the sheet is bound with the sub id, {@code after} when another one is. Only where
     * things are drawn at once (items, entities, tile entities): a block's quads are collected into the chunk's own layers by other threads, whose GL state is the
     * game's, so there the sub id changes nothing.
     */
    public static void mcc$renderContext(String texture, int subId, Runnable before, Runnable after) {
        if (texture == null) return;
        if (before == null || after == null) CONTEXTS.remove(subId + ":" + texture);
        else CONTEXTS.put(subId + ":" + texture, new Context(before, after));
    }

    private static void endContext() {
        Context ending = context;
        context = null;
        if (ending != null) ending.after.run();
    }

    public static void bindTexture(String texture, int subId) {
        // Forge 1.4.7 drew the vertices collected so far with the old texture before the new one was bound: a renderer that draws a part per image
        // (CoFH's changeTexture: Thermal Expansion's energy cell frame then its liquid, a tesseract's frame then its core) in one Tessellator draw. Without
        // this every quad took the image bound last (the liquid sheet's transparent tiles: cell and tesseract items drew nothing). The chunk capture does it in TextureManager.
        boolean direct = !org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.capturing();
        if (direct) {
            if (context != null) endContext();
            var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
            if (t.isDrawing) {
                t.draw();
                t.startDrawingQuads();
            }
        }
        legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.bindTexture(texture);
        if (direct && !CONTEXTS.isEmpty() && texture != null) {
            context = CONTEXTS.get(subId + ":" + texture);
            if (context != null) context.before.run();
        }
    }

    /** Forge 1.4.7: back to the block sheet. */
    public static void unbindTexture() {
        if (context != null && !org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.capturing()) {
            // here the original draws first and ends the handler then (binding does it the other way round); with nothing collected it leaves it to the next bind
            var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
            if (t.isDrawing) {
                t.draw();
                endContext();
                t.startDrawingQuads();
            }
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.bindTexture("/terrain.png");
            return;
        }
        bindTexture("/terrain.png", 0); // draws what was collected under the mod's sheet first, as binding does
    }

    /**
     * The entity / tile entity render pass legacy renderers query through {@code MinecraftForgeClient.getRenderPass()}: 0 or 1 while
     * the world's entities and tile entities are drawn, -1 everywhere else (item renderers then draw every part: ChromatiCraft's
     * altar item showed only its dish with 0, or only its crystal with a 1 left over from the world). Phantom: read and written
     * through {@link #mcc$get$renderPass} per thread, so a renderer on another thread can never leave its pass set for the render
     * thread's GUI items.
     */
    public static int renderPass = -1;
    private static final ThreadLocal<int[]> RENDER_PASS = ThreadLocal.withInitial(() -> new int[] {-1});

    public static int mcc$get$renderPass() {
        return RENDER_PASS.get()[0];
    }

    public static void mcc$set$renderPass(int pass) {
        RENDER_PASS.get()[0] = pass;
    }

    /** Sets this thread's pass and returns the previous one, for the caller to put back in a finally block. */
    public static int mcc$swapRenderPass(int pass) {
        int[] p = RENDER_PASS.get();
        int previous = p[0];
        p[0] = pass;
        return previous;
    }

    public static void setRenderPass(int pass) {
        mcc$set$renderPass(pass);
    }

    public static int getWorldRenderPass() {
        return mcc$get$worldRenderPass();
    }

    /** Draws the stack as a GUI icon through the item's modern model; true when drawn. */
    public static boolean renderInventoryItem(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks blocks,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager textures,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, boolean inColor, float zLevel, float x, float y) {
        if (stack == null || stack.getItem() == null) return false;
        legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem.drawInGui(stack, (int) x, (int) y, inColor);
        return true;
    }

    /** The item's own armor texture for the slot and layer type, else the default. */
    public static String getArmorTexture(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack armor,
            String defaultTexture, int slot, String type) {
        if (armor == null || armor.getItem() == null) return defaultTexture;
        String result = armor.getItem().getArmorTexture(armor, entity, slot, type);
        return result != null ? result : defaultTexture;
    }

    /** The item's own armor model for the slot, else the default. */
    public static legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped getArmorModel(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, int slot, legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped defaultModel) {
        if (stack == null || stack.getItem() == null) return defaultModel;
        var model = stack.getItem().getArmorModel(entity, stack, slot);
        return model == null ? defaultModel : model;
    }

    /**
     * Draws a held item with its custom renderer, placed in the hand as 1.7.10 did: a renderer using the equipped-block
     * helper draws centred on the origin, others get the flat item's hold transform.
     */
    public static void renderEquippedItem(legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType type,
            legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer customRenderer, legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks renderBlocks,
            legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack item) {
        if (customRenderer == null) return;
        var held = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.HELD_ITEM; // a coremod place
        if (held.active() && held.cancels(type, customRenderer, renderBlocks, entity, item)) return;
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            if (customRenderer.shouldUseRenderHelper(type, item, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.EQUIPPED_BLOCK)) {
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            } else {
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTranslatef(0.0F, -0.3F, 0.0F);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glScalef(1.5F, 1.5F, 1.5F);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(50.0F, 0.0F, 1.0F, 0.0F);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef(335.0F, 0.0F, 0.0F, 1.0F);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glTranslatef(-0.9375F, -0.0625F, 0.0F);
            }
            customRenderer.renderItem(type, item, renderBlocks, entity);
        } finally {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private static int skyX;
    private static int skyZ;
    private static boolean skyInit;
    private static int skyRGBMultiplier;

    /**
     * The sky colour at the player, blended over the biomes around (as far as the modern biome blend setting reaches), as
     * 1.7.10 computed it for the sky renderer; cached while the player stays in the same column.
     */
    public static int getSkyBlendColour(legacyconnector.v1_7_10.net.minecraft.world.World world, int playerX, int playerY, int playerZ) {
        if (skyInit && playerX == skyX && playerZ == skyZ) return skyRGBMultiplier;
        var level = world == null ? null : world.mcc$fullLevel();
        if (level == null) return 0x78A7FF;
        int distance = 0;
        try {
            distance = net.minecraft.client.Minecraft.getInstance().options.biomeBlendRadius().get();
        } catch (RuntimeException | LinkageError e) {
            // no client options: no blending
        }
        int r = 0, g = 0, b = 0, count = 0;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = -distance; x <= distance; ++x) {
            for (int z = -distance; z <= distance; ++z) {
                pos.set(playerX + x, playerY, playerZ + z);
                int colour = level.getBiome(pos).value().getSkyColor();
                r += (colour & 0xFF0000) >> 16;
                g += (colour & 0x00FF00) >> 8;
                b += colour & 0x0000FF;
                count++;
            }
        }
        skyX = playerX;
        skyZ = playerZ;
        skyInit = true;
        skyRGBMultiplier = (r / count & 255) << 16 | (g / count & 255) << 8 | b / count & 255;
        return skyRGBMultiplier;
    }

    /** The 1.6.4 form, without the stack count. */
    public static boolean renderEntityItem(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack,
            float bobing, float rotation, java.util.Random random, legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager textures,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks blocks) {
        return renderEntityItem(entity, stack, bobing, rotation, random, textures, blocks, stack == null ? 1 : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(stack));
    }

    /** Draws an item with its own renderer for dropped items; false when it has none and the caller draws it. */
    public static boolean renderEntityItem(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem entity, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack,
            float bobing, float rotation, java.util.Random random, legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager textures,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks blocks, int count) {
        if (stack == null) return false;
        Boolean drawn = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient.droppedItem(entity, stack, bobing, rotation, random, textures, blocks, count); // a coremod place
        return drawn != null ? drawn : org.kylebeep.legacyconnector.v1_7_10.client.DroppedItemLook.custom(entity, stack, bobing, rotation, random, textures, blocks, count);
    }

    /** Asks the mods whether they draw the outline of the block looked at themselves: posts {@code DrawBlockHighlightEvent}, true when one cancelled it. */
    public static boolean onDrawBlockHighlight(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal context,
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition target, int subID,
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack currentItem, float partialTicks) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_7_10.net.minecraftforge.client.event.DrawBlockHighlightEvent(context, player, target, subID, currentItem, partialTicks));
    }

    /** The end of the world pass: mods' RenderWorldLastEvent listeners draw. */
    public static void dispatchRenderLast(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal context, float partialTicks) {
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderWorldLastEvent(context, partialTicks));
    }

    /** Posts RenderHandEvent; true when a handler cancelled the hand. */
    public static boolean renderFirstPersonHand(legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal context, float partialTicks, int renderPass) {
        return legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new legacyconnector.v1_7_10.net.minecraftforge.client.event.RenderHandEvent(context, partialTicks, renderPass));
    }

    /** Turns the camera to the bed's direction while the entity sleeps in a bed the block says is one. */
    public static void orientBedCamera(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity) {
        int x = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(entity));
        int y = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(entity));
        int z = legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(entity));
        legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(mc);
        legacyconnector.v1_7_10.net.minecraft.block.Block block = world.getBlock(x, y, z);
        if (block != null && block.isBed(world, x, y, z, entity)) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glRotatef((float) (block.getBedDirection(world, x, y, z) * 90), 0.0F, 1.0F, 0.0F);
        }
    }
}
