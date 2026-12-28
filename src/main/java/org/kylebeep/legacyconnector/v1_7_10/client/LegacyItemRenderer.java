package org.kylebeep.legacyconnector.v1_7_10.client;

import org.kylebeep.legacyconnector.core.flags.Flags;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * Items with a Forge {@link IItemRenderer}: the legacy renderer draws them, in 1.7.10's conventions. The item model is
 * {@code builtin/entity} with item/generated display transforms, so this renderer works in a 0..1 square (y up):
 * <ul>
 *     <li>INVENTORY: 3D renderers ({@code INVENTORY_BLOCK}) get a block centred at the origin, turned like a block in a
 *     slot; 2D renderers draw in 0..16 pixels with y down.</li>
 *     <li>ENTITY: centred at the origin. EQUIPPED / EQUIPPED_FIRST_PERSON: the 0..1 cube.</li>
 * </ul>
 * A renderer that does not handle the type leaves the item invisible in that context.
 */
public class LegacyItemRenderer extends BlockEntityWithoutLevelRenderer {
    private final RenderBlocks renderBlocks = new RenderBlocks();

    /**
     * A block render handler starts from the block's item bounds (IC2's charge pad, a quarter block high, draws its faces without setting
     * any). A block whose bounds move with the world and whose class sets none for its item has whatever the last query left: full cube.
     */
    private void itemBounds(legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        renderBlocks.unlockBlockBounds();
        renderBlocks.setRenderBounds(0, 0, 0, 1, 1, 1);
        try {
            block.setBlockBoundsForItemRender();
            if (block.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter adapter && adapter.staticBounds()
                    || org.kylebeep.legacyconnector.v1_7_10.Assets1710.setsItemBounds(block.getClass())) {
                renderBlocks.setRenderBoundsFromBlock(block);
            }
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("setBlockBoundsForItemRender", block, e, null);
        }
    }
    private EntityItem entityItem;
    private Object entityItemLevel;

    public LegacyItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(net.minecraft.world.item.ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        // a deepslate ore variant is its stone ore to legacy code, drawn with deepslate icons
        DeepSprites.draw(stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.TwinOreItem1710, () -> {
            renderLegacy(stack, context, pose, buffers, light, overlay);
            return null;
        });
    }

    /**
     * Calls the renderer. In the hand it goes through Forge's {@code renderEquippedItem}, which gave it a matrix of its own above the hand's:
     * bows with a hold of their own pop that one first and turn the hand's.
     */
    static void draw(IItemRenderer renderer, ItemRenderType type, ItemStack view, boolean inHand, Object... data) {
        if (inHand) {
            legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.renderEquippedItem(type, renderer, (RenderBlocks) data[0],
                    (legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) data[1], view);
        } else {
            renderer.renderItem(type, view, data);
        }
    }

    /** Whom an {@code EQUIPPED} renderer is told the item is held by: 1.7.10 passed the entity drawn, a mob too; the player when none is known. */
    private static legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase holder() {
        net.minecraft.world.entity.LivingEntity holder = HeldItemHolder.current();
        if (holder == null) holder = Minecraft.getInstance().player;
        return EntityBridge.wrap(holder) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living ? living : null;
    }

    private void renderLegacy(net.minecraft.world.item.ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        ItemStack view = ItemStack.mcc$wrap(stack);
        if (view == null || view.getItem() == null) return;
        if (context == ItemDisplayContext.GUI) light = legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture.FULL_BRIGHT; // 1.7.10's slot pipeline was full-bright whatever the caller passed
        ItemRenderType type = switch (context) {
            case GUI -> ItemRenderType.INVENTORY;
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> ItemRenderType.EQUIPPED_FIRST_PERSON;
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, HEAD -> ItemRenderType.EQUIPPED;
            default -> ItemRenderType.ENTITY;
        };
        IItemRenderer renderer = MinecraftForgeClient.getItemRenderer(view, type);
        // 1.7.10 asked the item's IItemRenderer first and the block's rendering handler only without one (Thaumcraft's banner
        // handler draws the plain crimson banner, its item renderer the stack's colour and aspect)
        if (renderer == null && view.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib
                && renderIsbrhItem(ib, view, context, pose, buffers, light, overlay)) return;
        // in a slot an item whose renderer has no INVENTORY form shows its icon (Crafting Dead's guns have a held-model renderer
        // only: the 3D model of the ENTITY form overflowed the slot)
        if (renderer == null && type != ItemRenderType.ENTITY && context != ItemDisplayContext.GUI) {
            type = ItemRenderType.ENTITY; // e.g. renderers that only draw dropped/held forms
            renderer = MinecraftForgeClient.getItemRenderer(view, type);
        }
        if (renderer == null) {
            if (context != ItemDisplayContext.GUI) {
                renderIcon(view, pose, buffers, light, overlay, true);
                return;
            }
            // RenderItem drew a slot's icon with lighting off; lit it took half the light
            Object slot = RenderContext.beginSlotItem(false);
            try {
                renderIcon(view, pose, buffers, light, overlay, true);
            } finally {
                RenderContext.endSlotItem(slot);
            }
            return;
        }
        if (context == ItemDisplayContext.GUI && LOGGED.add("gui-pose:" + renderer.getClass().getName())) {
            // Diagnostic: the matrix a legacy renderer starts from in a slot (translation, scale) - items drawn away from their slot
            var m = pose.last().pose();
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").info("GUI item {} ({}): pose translate ({}, {}, {}) scale ({}, {}, {}), type {}",
                    renderer.getClass().getName(), view.getItem().getClass().getSimpleName(), m.m30(), m.m31(), m.m32(), m.m00(), m.m11(), m.m22(), type);
        }
        // Lock order render lock -> handler monitor on every thread (the chunk mesher's ISBRH capture too, IsbrhBlockModel.capture). A renderer
        // can be item renderer and block handler at once (Thermal Expansion's RenderTesseract), and an item may be drawn inside another
        // legacy frame that already holds the render lock: any other order deadlocks with a mesh thread.
        boolean itemLock = RenderContext.holdItemLock(); // capture lock first, then the renderer's monitor (RenderContext.holdItemLock)
        try {
        synchronized (renderer) {
        pose.pushPose();
        int outer = RenderContext.saveCull();
        RenderContext.beginItem(pose, buffers, light, overlay);
        try {
            RenderContext.setCull(culls(context, view, (outer & 1) != 0));
            // 1.7.10's RenderItem / ItemRenderer bound the stack's sprite sheet (blocks or items atlas) before calling an IItemRenderer, so
            // renderers that never bind one (CoFH's cells, tesseracts: RenderUtils.preItemRender only sets blend and light) drew on it. Without
            // this they drew on whatever the thread's state still held: nothing at first, then the texture the previous item's renderer left
            // bound (a Thermal Strongbox's, tinting every following item in the inventory, #293).
            try {
                var textures = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
                textures.bindTexture(textures.getResourceLocation(view.getItemSpriteNumber()));
                // 1.4.7/1.5.2 face renderers take tile indices of "the bound sheet" (RenderContext.sheet): one left by an earlier draw on this thread made
                // Thermal Expansion 1.4.7's Machine Frame draw the vanilla terrain tile (sandstone, #248); with none they use the block's own file.
                RenderContext.setSheet(ownSheet(view));
                if (type != ItemRenderType.ENTITY) {
                    // ForgeHooksClient.renderInventoryItem, RenderBiped/RenderPlayer and renderItemInFirstPerson set the stack's colour (pass 0) first:
                    // a renderer that draws a tinted item without setting it (dyed or coloured variants) drew white
                    int rgb = view.getItem().getColorFromItemStack(view, 0);
                    RenderContext.color((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1.0F);
                }
            } catch (RuntimeException | LinkageError e) {
                logOnce(renderer.getClass().getName() + "#bind", e);
            }
            Object[] data;
            boolean flatInventory = false;
            if (drawnByCoremod(type, view, stack, context, pose)) return;
            boolean inHand = false; // the pose is 1.7.10's hand: Forge's renderEquippedItem goes on from there
            switch (type) {
                case INVENTORY -> {
                    if (helper(renderer, type, view, ItemRendererHelper.INVENTORY_BLOCK)) {
                        pose.translate(0.5, 0.5, 0.5);
                        pose.scale(0.625F, 0.625F, 0.625F);
                        pose.mulPose(Axis.XP.rotationDegrees(30));
                        pose.mulPose(Axis.YP.rotationDegrees(-45)); // 1.7.10: rotate(45) then rotate(-90) about Y
                    } else {
                        if (context == ItemDisplayContext.GUI) RenderContext.setFlatSlot(pose.last().copy());
                        pose.translate(0, 1, 0);
                        pose.scale(1 / 16F, -1 / 16F, 1 / 16F);
                        flatInventory = true;
                    }
                    data = new Object[] {renderBlocks};
                }
                case ENTITY -> {
                    pose.translate(0.5, 0.5, 0.5);
                    if (helper(renderer, type, view, ItemRendererHelper.BLOCK_3D)) pose.scale(0.5F, 0.5F, 0.5F);
                    data = new Object[] {renderBlocks, entityItem(view)};
                }
                default -> {
                    if (context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
                        ThirdPersonPose.apply(pose, stack, view.getItem(), helper(renderer, type, view, ItemRendererHelper.BLOCK_3D));
                        inHand = true;
                    }
                    if (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
                        inHand = FirstPersonPose.apply(pose);
                        legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().entityRenderer.itemRenderer.mcc$setEquipped(FirstPersonPose.equipProgress());
                    }
                    data = new Object[] {renderBlocks, holder()};
                }
            }
            // a renderer that is also a block handler (CodeChickenLib models keep their draw state in statics: Thermal Dynamics' ducts) is not
            // run by the render thread while a mesh thread captures its blocks: ISBRH capture locks the handler (IsbrhBlockModel.capture)
            // Forge 1.7.10 (ForgeHooksClient.renderInventoryItem) drew a 2D inventory renderer with GL lighting off: lit, the sprite
            // sheets of Reika's items took only the ambient light of the slot's flat lighting and came out darker than in 1.7.10
            boolean lightingBefore = RenderContext.isLightingEnabled();
            if (flatInventory) RenderContext.setLighting(false);
            Object slot = context == ItemDisplayContext.GUI ? RenderContext.beginSlotItem(!flatInventory) : null;
            try {
                ItemDrawHooks.before(view);
                boolean audit = org.kylebeep.legacyconnector.core.degraded.RenderAudit.sampling(renderer.getClass());
                long quads0 = audit ? RenderContext.quadCount() : 0;
                Object outerDrawing = DRAWING.get();
                DRAWING.set(type == ItemRenderType.INVENTORY ? view.getItem() : outerDrawing);
                try {
                    draw(renderer, type, view, inHand, data);
                } finally {
                    DRAWING.set(outerDrawing);
                }
                if (audit) org.kylebeep.legacyconnector.core.degraded.RenderAudit.sampled("item", renderer.getClass(), RenderContext.quadCount() - quads0, RenderContext.texture());
            } finally {
                if (context == ItemDisplayContext.GUI) RenderContext.endSlotItem(slot);
                if (flatInventory) RenderContext.setLighting(lightingBefore);
            }
        } catch (RuntimeException | LinkageError e) {
            // a broken legacy renderer must not take the inventory down
            logOnce(renderer.getClass().getName(), e);
        } finally {
            RenderContext.setFlatSlot(null);
            RenderContext.restoreCull(outer); // an item drawn inside a legacy screen or tile renderer leaves its state alone
            RenderContext.endItem();
            pose.popPose();
        }
        }
        } finally {
            RenderContext.releaseItemLock(itemLock);
        }
    }

    /**
     * The coremod places at the start of Forge's renderInventoryItem and renderEntityItem: a handler there draws the item itself, from the matrix those methods
     * were called with (a slot's pixels, y down; the dropped item's own place and size). True when one did. The held item has its place in renderEquippedItem.
     */
    private boolean drawnByCoremod(ItemRenderType type, ItemStack view, net.minecraft.world.item.ItemStack stack, ItemDisplayContext context, PoseStack pose) {
        boolean slot = type == ItemRenderType.INVENTORY && CoremodSitesClient.SLOT_ITEM.active();
        boolean dropped = type == ItemRenderType.ENTITY && context == ItemDisplayContext.GROUND && CoremodSitesClient.DROPPED_ITEM.active();
        if (!slot && !dropped) return false;
        var textures = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
        Object light = slot ? RenderContext.beginSlotItem(true) : null;
        pose.pushPose();
        try {
            ItemDrawHooks.before(view);
            if (slot) {
                pose.translate(0, 1, 0);
                pose.scale(1 / 16F, -1 / 16F, 1 / 16F);
                return CoremodSitesClient.SLOT_ITEM.result(renderBlocks, textures, view, true, 0F, 0F, 0F) != null;
            }
            // the game has raised the item by a quarter of the model's size (ItemEntityRenderer) and applied the model's ground transform; the old code did its own
            pose.translate(0.5, 0.5, 0.5);
            var ground = Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0).getTransforms().getTransform(ItemDisplayContext.GROUND);
            if (ground.scale.x() != 0 && ground.scale.y() != 0 && ground.scale.z() != 0) pose.scale(1 / ground.scale.x(), 1 / ground.scale.y(), 1 / ground.scale.z());
            pose.translate(-ground.translation.x(), -ground.translation.y() - 0.25F * ground.scale.y(), -ground.translation.z());
            return CoremodSitesClient.droppedItem(entityItem(view), view, 0F, 0F, new java.util.Random(187L), textures, renderBlocks, 1) != null;
        } finally {
            pose.popPose();
            if (slot) RenderContext.endSlotItem(light);
        }
    }

    /**
     * 1.7.10 drew an item as its icon wherever its IItemRenderer declined the type (Fisk's Heroes' suit pieces have a renderer
     * for locked suits in slots only, and were invisible when dropped, worn on a stand or held): the icon as a sprite one pixel
     * thick, where item/generated puts it.
     */
    private static final ThreadLocal<Object> DRAWING = new ThreadLocal<>();

    /**
     * Whether an {@code IItemRenderer} is drawing a slot icon of this item right now. A renderer that draws its item's plain icon first through
     * {@code RenderItem.renderItemIntoGUI(stack)} (Caveworld's tools, then a small base-tool icon and a level on top) meant the icon: in 1.7.10 that
     * call did not ask the renderer again, so it must not here either (it drew the renderer's overlays again and never the icon).
     */
    public static boolean isDrawingInventory(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        return item != null && DRAWING.get() == item;
    }

    /** The stack's plain icon in the 0..1 square of an item model (what a slot draws when no renderer is asked), for {@code RenderItem}'s self-draw. */
    public static void drawPlainIcon(ItemStack view, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        renderIcon(view, pose, buffers, light, overlay, false);
    }

    private static void renderIcon(ItemStack view, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean shimmer) {
        var item = view.getItem();
        pose.pushPose();
        RenderContext.beginWorld(pose, buffers, light, overlay);
        try {
            var textures = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
            textures.bindTexture(textures.getResourceLocation(view.getItemSpriteNumber()));
            pose.translate(0, 0, 8.5F / 16F);
            int passes = item.requiresMultipleRenderPasses() ? item.getRenderPasses(view.getItemDamage()) : 1;
            // a held item's icon came from the holder in 1.7.10 (EntityPlayer.getItemIcon): getIcon(stack, pass, player, usingItem,
            // useRemaining) - a mod bow's pulling icons, with the arrow on them, were chosen there
            var holder = HeldItemHolder.current() instanceof net.minecraft.world.entity.player.Player pl ? pl : null;
            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer legacyHolder = null;
            ItemStack usingItem = null;
            int useRemaining = 0;
            if (holder != null) {
                legacyHolder = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(holder);
                if (holder.isUsingItem()) {
                    usingItem = ItemStack.mcc$wrap(holder.getUseItem());
                    useRemaining = org.kylebeep.legacyconnector.client.ItemUseFrame.remaining(holder);
                }
            }
            for (int pass = 0; pass < passes; pass++) {
                var icon = legacyHolder != null ? item.getIcon(view, pass, legacyHolder, usingItem, useRemaining)
                        : item.requiresMultipleRenderPasses() ? item.getIcon(view, pass) : view.getIconIndex();
                if (icon == null) continue;
                int color = item.getColorFromItemStack(view, pass);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
                legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer.renderItemIn2D(legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance(),
                        icon.getMinU(), icon.getMinV(), icon.getMaxU(), icon.getMaxV(), icon.getIconWidth(), icon.getIconHeight(), 1F / 16F);
                if (shimmer && item.hasEffect(view, pass) && !Boolean.FALSE.equals(view.mcc$modern().get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE))) {
                    shimmer(icon.getIconWidth(), icon.getIconHeight());
                    textures.bindTexture(textures.getResourceLocation(view.getItemSpriteNumber()));
                }
            }
        } catch (RuntimeException | LinkageError e) {
            logOnce(item.getClass().getName() + "#icon", e);
        } finally {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1F, 1F, 1F, 1F);
            RenderContext.end();
            pose.popPose();
        }
    }

    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation GLINT =
            new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/misc/enchanted_item_glint.png");

    /**
     * 1.7.10's shimmer of an icon with thickness ({@code ItemRenderer.renderItem}): the same faces twice more with the scrolling enchantment texture, additive,
     * where the icon has pixels (depth EQUAL). The game adds no shimmer to an item that draws itself, and an icon drawn here is one.
     */
    private static void shimmer(int width, int height) {
        legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(GLINT);
        boolean lighting = RenderContext.isLightingEnabled();
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthFunc(514); // GL_EQUAL
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(false);
        RenderContext.setLighting(false);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(768, 1); // GL_SRC_COLOR, GL_ONE
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(0.38F, 0.19F, 0.608F, 1F);
        long now = net.minecraft.util.Util.getMillis();
        for (int k = 0; k < 2; k++) {
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5890); // GL_TEXTURE
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPushMatrix();
            RenderContext.scale(0.125F, 0.125F, 0.125F);
            RenderContext.translate(k == 0 ? now % 3000L / 3000F * 8F : -(now % 4873L / 4873F * 8F), 0F, 0F);
            RenderContext.rotate(k == 0 ? -50F : 10F, 0F, 0F, 1F);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5888); // GL_MODELVIEW
            legacyconnector.v1_7_10.net.minecraft.client.renderer.ItemRenderer.renderItemIn2D(legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance(),
                    0F, 0F, 1F, 1F, width, height, 1F / 16F);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5890);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glPopMatrix();
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glMatrixMode(5888);
        }
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glBlendFunc(770, 771);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDisable(3042);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthMask(true);
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glDepthFunc(515);
        RenderContext.setLighting(lighting);
    }

    /**
     * GL_CULL_FACE as 1.7.10 had it when an item renderer or a block handler started: on in slots, in the first-person hand, for dropped items and in
     * item frames ({@code EntityRenderer.renderWorld} switched it on, nothing on those paths off). {@code RendererLivingEntity.doRender} switched it
     * off around an entity and what it holds or wears; there {@code ItemRenderer.renderItem} switched it on again only for a block of a render
     * pass other than 0. NONE is legacy code calling {@code ItemRenderer.renderItem} itself: the caller's state, with the same exception.
     */
    static boolean culls(ItemDisplayContext context, int blockRenderPass, boolean outer) {
        return switch (context) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, HEAD -> blockRenderPass != 0;
            case NONE -> outer || blockRenderPass != 0;
            default -> true;
        };
    }

    private static boolean culls(ItemDisplayContext context, ItemStack view, boolean outer) {
        int pass = 0;
        try {
            var block = legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(view.getItem());
            if (block != null) pass = block.getRenderBlockPass();
        } catch (RuntimeException | LinkageError e) {
            logOnce(view.getItem().getClass().getName() + "#pass", e);
        }
        return culls(context, pass, outer);
    }

    /** A block drawn by an ISimpleBlockRenderingHandler, in inventories/hands/drops (3D handlers only). */
    private boolean renderIsbrhItem(legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib, ItemStack view, ItemDisplayContext context,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var block = ib.mcc$block();
        int renderId;
        try {
            renderId = block.getRenderType();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        if (legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.mcc$hasItemShape(renderId)) return false; // the game's own shape, no handler was asked
        var handler = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(renderId);
        if (handler == null) return false;
        boolean itemLock = RenderContext.holdItemLock(); // capture lock first, then the renderer's monitor (RenderContext.holdItemLock)
        try {
        synchronized (handler) {
        pose.pushPose();
        int outer = RenderContext.saveCull();
        RenderContext.beginItem(pose, buffers, light, overlay);
        try {
            RenderContext.setCull(culls(context, view, (outer & 1) != 0));
            if (!handler.shouldRender3DInInventory(renderId)) return false;
            RenderContext.bindTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
            // 1.4.7/1.5.2: Forge bound the block's own sprite sheet before an inventory handler ran; one that draws raw sheet UVs itself (Applied
            // Energistics' Level Emitter torch) needs them mapped onto the cut tiles, as the world path does (#359)
            RenderContext.setSheet(ownSheet(view));
            pose.translate(0.5, 0.5, 0.5);
            if (context == ItemDisplayContext.GUI) {
                pose.scale(0.625F, 0.625F, 0.625F);
                pose.mulPose(Axis.XP.rotationDegrees(30));
                pose.mulPose(Axis.YP.rotationDegrees(-45)); // 1.7.10: rotate(45) then rotate(-90) about Y
            }
            long before = RenderContext.quadCount();
            boolean debug = context == ItemDisplayContext.GUI && DEBUG_BOUNDS;
            if (debug) RenderContext.setBounds(new double[] {1e9, 1e9, 1e9, -1e9, -1e9, -1e9});
            if (renderBlocks.useInventoryTint) legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.mcc$inventoryTint(block, view.getItemDamage(), 1.0F);
            itemBounds(block);
            Object slot = context == ItemDisplayContext.GUI ? RenderContext.beginSlotItem(true) : null;
            // RenderItem and ItemRenderer switched blending on for a block of the second render pass (coloured glass), RenderItem with the alpha
            // test at 0.1; without it a see-through texture came out as a solid cube
            boolean blend = block.getRenderBlockPass() != 0;
            if (blend) {
                RenderContext.pushAttrib(0x4000); // GL_COLOR_BUFFER_BIT: blending and the alpha test
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glEnable(3042);
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glBlendFunc(770, 771, 1, 0);
                if (context == ItemDisplayContext.GUI) legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glAlphaFunc(516, 0.1F);
            }
            try {
                handler.renderInventoryBlock(block, view.getItemDamage(), renderId, renderBlocks); // RenderItem passed the damage, not getMetadata (Factorization's ItemBlock answers 15 for every subtype)
            } finally {
                if (blend) RenderContext.popAttrib();
                if (context == ItemDisplayContext.GUI) RenderContext.endSlotItem(slot);
            }
            if (debug) {
                var b = RenderContext.bounds();
                RenderContext.setBounds(null);
                if (LOGGED.add("bounds:" + block.getClass().getName())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").info(
                        "Inventory bounds of {}: x {}..{} y {}..{} z {}..{}", block.getClass().getName(), b[0], b[3], b[1], b[4], b[2], b[5]);
            }
            // AE2: renderInventoryBlock does nothing, its block items are drawn by an IItemRenderer instead.
            return RenderContext.quadCount() != before;
        } catch (RuntimeException | LinkageError e) {
            logOnce(handler.getClass().getName(), e);
            return true; // a broken legacy renderer must not take the inventory down
        } finally {
            RenderContext.setSheet(null);
            RenderContext.setFlatSlot(null);
            RenderContext.restoreCull(outer); // an item drawn inside a legacy screen or tile renderer leaves its state alone
            RenderContext.endItem();
            pose.popPose();
        }
        }
        } finally {
            RenderContext.releaseItemLock(itemLock);
        }
    }

    private static final java.util.Set<String> LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** {@code -Dlegacyconnector.debugItemBounds=true} or {@code LC_DEBUG}: logs the inventory bounds of each block handler once. */
    private static final boolean DEBUG_BOUNDS = Flags.DEBUG_ITEM_BOUNDS.on() || System.getenv("LC_DEBUG") != null;

    private static void logOnce(String renderer, Throwable e) {
        org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 item renderer", null, e);
        if (LOGGED.add(renderer)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").error("Legacy item renderer {} failed (logged once)", renderer, e);
    }

    /**
     * The mod sprite sheet a pre-1.6 stack names (its item's texture file, or its block's for a block item): Forge bound it before the item renderer ran,
     * and 1.4.7 face renderers take tile indices of it. Null for 1.6.4/1.7.10 items and the vanilla sheets (no sheet is bound then, and a stale one must not stay).
     */
    private static String ownSheet(ItemStack view) {
        var item = view.getItem();
        String sheet = item.getTextureFile();
        if (isModSheet(sheet)) return sheet;
        if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib) {
            sheet = ib.mcc$block().getTextureFile();
            if (isModSheet(sheet)) return sheet;
        }
        return null;
    }

    private static boolean isModSheet(String sheet) {
        return sheet != null && !sheet.equals("/terrain.png") && !sheet.equals("/gui/items.png")
                && org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.isCutSheet(sheet);
    }

    private static boolean helper(IItemRenderer r, ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
        try {
            return r.shouldUseRenderHelper(type, stack, helper);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private EntityItem entityItem(ItemStack stack) {
        var level = Minecraft.getInstance().level;
        if (level == null) return null;
        try {
            if (entityItem == null || entityItemLevel != level) {
                entityItem = new EntityItem(World.mcc$wrap(level));
                entityItemLevel = level;
            }
            entityItem.setEntityItemStack(stack);
            return entityItem;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }
}
