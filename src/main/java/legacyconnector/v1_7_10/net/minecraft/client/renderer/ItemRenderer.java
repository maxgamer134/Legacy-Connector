package legacyconnector.v1_7_10.net.minecraft.client.renderer;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** 1.7.10's first-person/held item renderer: mods' entity renderers call it to draw the item an entity holds. */
public class ItemRenderer {
    /**
     * How far the held item is raised (1 = fully up). Mods read these by reflection to place first-person models (Thaumcraft's
     * Thaumometer); missing, they read 0 and drew the item 1.5 blocks below the screen.
     */
    private float equippedProgress = 1.0F;
    private float prevEquippedProgress = 1.0F;

    public void mcc$setEquipped(float progress) {
        equippedProgress = prevEquippedProgress = progress;
    }

    public ItemRenderer() {
    }

    /** Mods make their own to draw items into GUIs and models (the Minecraft is the one client either way). */
    public ItemRenderer(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc) {
    }

    /** Starts the re-equip animation (the held item drops and comes back up), as the modern hand renderer does after use. */
    public void resetEquippedProgress() {
        equippedProgress = 0.0F;
        var mc = Minecraft.getInstance();
        if (mc.gameRenderer != null && mc.player != null) mc.gameRenderer.itemInHandRenderer.itemUsed(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    public void resetEquippedProgress2() {
        resetEquippedProgress();
    }

    /**
     * The stack drawn in first person and the hotbar slot it came from. 1.7.10's updateEquippedItem replaced them with the held item
     * every tick; mods read the field to decide whether they draw the hand themselves and write it to skip the re-equip animation
     * (HBM's guns: a gun written here stayed drawn after it was dropped or the slot changed, as nothing replaced it, #236).
     */
    public ItemStack itemToRender;
    public int equippedItemSlot = -1;
    private ItemStack mcc$lastSyncedItem;

    /** The modern hand renderer ticks the equip animation itself; the equipped stack still follows the held item. */
    public void updateEquippedItem() {
        mcc$syncEquipped();
    }

    /** {@link #itemToRender} and {@link #equippedItemSlot} from the local player's main hand (null for an empty hand). */
    public void mcc$syncEquipped() {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            mcc$clearEquipped();
            return;
        }
        net.minecraft.world.item.ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) itemToRender = null;
        else if (itemToRender == null || itemToRender.mcc$modern() != held) itemToRender = ItemStack.mcc$wrap(held);
        equippedItemSlot = player.getInventory().selected;
        // 1.7.10's updateEquippedItem moved the raise animation here every tick; the modern hand renderer owns it now, so the legacy fields follow it
        // (coremod accessors read them: FiskHeroes' getEquippedProgressSH for its offhand hand animation read a constant 1.0)
        var hand = Minecraft.getInstance().gameRenderer == null ? null : Minecraft.getInstance().gameRenderer.itemInHandRenderer;
        if (hand != null) {
            equippedProgress = hand.mainHandHeight;
            prevEquippedProgress = hand.oMainHandHeight;
        }
        mcc$lastSyncedItem = itemToRender;
    }

    /** Drops both views of the previous held stack without asking the departing player for its hand. */
    public void mcc$clearEquipped() {
        itemToRender = null;
        equippedItemSlot = -1;
        mcc$lastSyncedItem = null;
    }

    /** Whether a mod explicitly replaced {@link #itemToRender} since the last {@link #mcc$syncEquipped()}. */
    public boolean mcc$isItemToRenderOverridden() {
        return itemToRender != mcc$lastSyncedItem;
    }

    /** What the first person shows for the held stack: what a mod put into {@link #itemToRender} instead of it (null: the bare arm), else the held stack. */
    public net.minecraft.world.item.ItemStack mcc$shown(net.minecraft.world.item.ItemStack held) {
        if (!mcc$isItemToRenderOverridden()) return held;
        var other = itemToRender == null ? null : ItemStack.mcc$toModern(itemToRender);
        return other == null ? net.minecraft.world.item.ItemStack.EMPTY : other;
    }

    /**
     * Fire, in-wall and underwater screen overlays. The modern game draws them after the hands whether or not a mod
     * replaced the hand rendering (RenderHandEvent), so drawing them here would draw them twice.
     */
    public void renderOverlays(float partialTicks) {
    }

    private static java.lang.reflect.Method mcc$renderArm;
    private static java.lang.reflect.Field mcc$mainItem, mcc$height, mcc$oHeight;
    private static boolean mcc$reflected;
    private static boolean mcc$inFirstPerson;

    private static synchronized void mcc$reflect() {
        if (mcc$reflected) return;
        mcc$reflected = true;
        try {
            Class<?> c = net.minecraft.client.renderer.ItemInHandRenderer.class;
            mcc$renderArm = c.getDeclaredMethod("renderArmWithItem", net.minecraft.client.player.AbstractClientPlayer.class, float.class, float.class,
                    net.minecraft.world.InteractionHand.class, float.class, net.minecraft.world.item.ItemStack.class, float.class,
                    com.mojang.blaze3d.vertex.PoseStack.class, net.minecraft.client.renderer.MultiBufferSource.class, int.class);
            mcc$renderArm.setAccessible(true);
            mcc$mainItem = c.getDeclaredField("mainHandItem");
            mcc$mainItem.setAccessible(true);
            mcc$height = c.getDeclaredField("mainHandHeight");
            mcc$height.setAccessible(true);
            mcc$oHeight = c.getDeclaredField("oMainHandHeight");
            mcc$oHeight.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            mcc$renderArm = null;
        }
    }

    /**
     * Draws the local player's main hand (the held item, or the bare arm) in the current pose, as the modern hand renderer
     * places it. Mods replacing the hand rendering call this after their own transforms (Witchery's transformed players);
     * it does not post RenderHandEvent again, as 1.7.10 did not.
     */
    public void renderItemInFirstPerson(float partialTicks) {
        var pose = RenderContext.pose();
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (pose == null || player == null || mc.gameRenderer == null || mcc$inFirstPerson) return;
        mcc$reflect();
        var hand = mc.gameRenderer.itemInHandRenderer;
        int light = mc.getEntityRenderDispatcher().getPackedLightCoords(player, partialTicks);
        float pitch = net.minecraft.util.Mth.lerp(partialTicks, player.xRotO, player.getXRot());
        float swing = player.swingingArm == null || player.swingingArm == net.minecraft.world.InteractionHand.MAIN_HAND ? player.getAttackAnim(partialTicks) : 0.0F;
        mcc$inFirstPerson = true;
        RenderContext.beginHeldItems();
        try {
            if (mcc$renderArm != null) {
                var stack = (net.minecraft.world.item.ItemStack) mcc$mainItem.get(hand);
                float equip = 1.0F - net.minecraft.util.Mth.lerp(partialTicks, mcc$oHeight.getFloat(hand), mcc$height.getFloat(hand));
                Object before = org.kylebeep.legacyconnector.v1_7_10.client.FirstPersonPose.begin(pose, swing, 1.0F - equip);
                try {
                    mcc$renderArm.invoke(hand, player, partialTicks, pitch, net.minecraft.world.InteractionHand.MAIN_HAND, swing, stack, equip, pose,
                            RenderContext.buffers(), light);
                } finally {
                    org.kylebeep.legacyconnector.v1_7_10.client.FirstPersonPose.end(before);
                }
            } else {
                hand.renderItem(player, player.getMainHandItem(), ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false, pose, RenderContext.buffers(), light);
            }
        } catch (ReflectiveOperationException e) {
            // nothing drawn this frame
        } finally {
            RenderContext.endHeldItems();
            mcc$inFirstPerson = false;
        }
    }

    public void renderItem(EntityLivingBase entity, ItemStack stack, int pass) {
        renderItem(entity, stack, pass, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED);
    }

    private final RenderBlocks renderBlocksIr = new RenderBlocks();

    /**
     * As 1.7.10 (with Forge): the item in the caller's own space, which its renderer (RenderBiped.renderEquippedItems, a mod's entity renderer)
     * has already moved to the hand. An IItemRenderer for the type draws it (placed by ForgeHooksClient.renderEquippedItem), a 3D
     * block is a unit cube centred on the origin, anything else is the flat item turned by 1.7.10's fixed held-icon transform. No modern hand
     * transform is added: one on top of the caller's made held items small and upright.
     */
    public void renderItem(EntityLivingBase entity, ItemStack stack, int pass, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType type) {
        var pose = RenderContext.pose();
        if (pose == null || stack == null || stack.getItem() == null) return;
        type = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$form(stack, type);
        var custom = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(stack, type);
        if (custom != null) {
            RenderContext.push();
            // 1.7.10 switched blending on for a see-through block before its renderer ran, and off again after it
            boolean seeThrough = mcc$seeThroughBlock(stack);
            var before = RenderContext.mark();
            try {
                if (seeThrough) {
                    RenderContext.setBlend(true);
                    RenderContext.setCull(true);
                    RenderContext.setBlendFunc(770, 771, 1, 0);
                }
                var textures = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().getTextureManager();
                textures.bindTexture(textures.getResourceLocation(stack.getItemSpriteNumber()));
                // render lock before the renderer's monitor, the order every thread keeps (LegacyItemRenderer)
                boolean itemLock = RenderContext.holdItemLock();
                try {
                    synchronized (custom) {
                        legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.renderEquippedItem(type, custom, renderBlocksIr, entity, stack);
                    }
                } finally {
                    RenderContext.releaseItemLock(itemLock);
                }
            } catch (RuntimeException | LinkageError e) {
                RenderContext.back(before);
                org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("IItemRenderer.renderItem", custom, e, null);
            } finally {
                if (seeThrough) RenderContext.setBlend(false);
                RenderContext.pop();
            }
            return;
        }
        // the modern stack's model draws every layer at once: once, for the first pass
        if (pass != 0) return;
        var modern = ItemStack.mcc$toModern(stack);
        if (modern == null || modern.isEmpty()) return;
        var mc = Minecraft.getInstance();
        LivingEntity living = entity != null && entity.mcc$entity instanceof LivingEntity l ? l : null;
        boolean block3d = false;
        float turn = 0.0F;
        if (stack.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock) {
            try {
                var block = legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(stack.getItem());
                block3d = block != null && RenderBlocks.renderItemIn3d(block.getRenderType());
                // what has a renderer calls renderBlockAsItem, which turns by itself
                if (block3d && !mc.getItemRenderer().getModel(modern, (net.minecraft.world.level.Level) (Object) mc.level, living, 0).isCustomRenderer()) turn = org.kylebeep.legacyconnector.v1_7_10.HeldDisplay1710.turn(block);
            } catch (RuntimeException | LinkageError ignored) {
                // a block that cannot answer its render type is drawn flat
            }
        }
        RenderContext.push();
        try {
            if (turn != 0.0F) RenderContext.rotate(turn, 0.0F, 1.0F, 0.0F);
            if (!block3d) {
                // 1.7.10's held icon: renderItemIn2D (0..1, 1/16 deep behind z = 0, the icon's u mirrored) after these turns
                RenderContext.translate(0.0F, -0.3F, 0.0F);
                RenderContext.scale(1.5F, 1.5F, 1.5F);
                RenderContext.rotate(50.0F, 0.0F, 1.0F, 0.0F);
                RenderContext.rotate(335.0F, 0.0F, 0.0F, 1.0F);
                RenderContext.translate(-0.9375F, -0.0625F, 0.0F);
                // the flat item model spans -0.5..0.5 around the origin: moved onto that square, turned so its back (the mirrored icon) faces +z
                RenderContext.translate(0.5F, 0.5F, -1.0F / 32.0F);
                RenderContext.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            }
            mc.getItemRenderer().renderStatic(living, modern, ItemDisplayContext.NONE, false, pose, RenderContext.buffers(),
                    (net.minecraft.world.level.Level) (Object) mc.level, RenderContext.light(), RenderContext.overlay(), 0);
        } finally {
            RenderContext.pop();
        }
    }

    /** Whether the stack is the item of a block drawn in another render pass than the first. */
    private static boolean mcc$seeThroughBlock(ItemStack stack) {
        try {
            var block = legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(stack.getItem());
            return block != null && block.getRenderBlockPass() != 0;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Draws an item icon as a flat sprite with thickness: the front and back faces, and one strip per pixel along each edge
     * (the thick look of held tools). {@code u1..v2} are the icon's atlas coordinates, {@code width}/{@code height} its pixels.
     */
    public static void renderItemIn2D(Tessellator t, float u1, float v1, float u2, float v2, int width, int height, float thickness) {
        t.startDrawingQuads();
        t.setNormal(0.0F, 0.0F, 1.0F);
        t.addVertexWithUV(0.0D, 0.0D, 0.0D, u1, v2);
        t.addVertexWithUV(1.0D, 0.0D, 0.0D, u2, v2);
        t.addVertexWithUV(1.0D, 1.0D, 0.0D, u2, v1);
        t.addVertexWithUV(0.0D, 1.0D, 0.0D, u1, v1);
        t.draw();
        t.startDrawingQuads();
        t.setNormal(0.0F, 0.0F, -1.0F);
        t.addVertexWithUV(0.0D, 1.0D, -thickness, u1, v1);
        t.addVertexWithUV(1.0D, 1.0D, -thickness, u2, v1);
        t.addVertexWithUV(1.0D, 0.0D, -thickness, u2, v2);
        t.addVertexWithUV(0.0D, 0.0D, -thickness, u1, v2);
        t.draw();
        float halfU = 0.5F * (u1 - u2) / width;
        float halfV = 0.5F * (v2 - v1) / height;
        t.startDrawingQuads();
        t.setNormal(-1.0F, 0.0F, 0.0F);
        for (int k = 0; k < width; ++k) {
            float x = (float) k / width;
            float u = u1 + (u2 - u1) * x - halfU;
            t.addVertexWithUV(x, 0.0D, -thickness, u, v2);
            t.addVertexWithUV(x, 0.0D, 0.0D, u, v2);
            t.addVertexWithUV(x, 1.0D, 0.0D, u, v1);
            t.addVertexWithUV(x, 1.0D, -thickness, u, v1);
        }
        t.draw();
        t.startDrawingQuads();
        t.setNormal(1.0F, 0.0F, 0.0F);
        for (int k = 0; k < width; ++k) {
            float x = (float) k / width;
            float u = u1 + (u2 - u1) * x - halfU;
            float x2 = x + 1.0F / width;
            t.addVertexWithUV(x2, 1.0D, -thickness, u, v1);
            t.addVertexWithUV(x2, 1.0D, 0.0D, u, v1);
            t.addVertexWithUV(x2, 0.0D, 0.0D, u, v2);
            t.addVertexWithUV(x2, 0.0D, -thickness, u, v2);
        }
        t.draw();
        t.startDrawingQuads();
        t.setNormal(0.0F, 1.0F, 0.0F);
        for (int k = 0; k < height; ++k) {
            float y = (float) k / height;
            float v = v2 + (v1 - v2) * y - halfV;
            float y2 = y + 1.0F / height;
            t.addVertexWithUV(0.0D, y2, 0.0D, u1, v);
            t.addVertexWithUV(1.0D, y2, 0.0D, u2, v);
            t.addVertexWithUV(1.0D, y2, -thickness, u2, v);
            t.addVertexWithUV(0.0D, y2, -thickness, u1, v);
        }
        t.draw();
        t.startDrawingQuads();
        t.setNormal(0.0F, -1.0F, 0.0F);
        for (int k = 0; k < height; ++k) {
            float y = (float) k / height;
            float v = v2 + (v1 - v2) * y - halfV;
            t.addVertexWithUV(1.0D, y, 0.0D, u2, v);
            t.addVertexWithUV(0.0D, y, 0.0D, u1, v);
            t.addVertexWithUV(0.0D, y, -thickness, u1, v);
            t.addVertexWithUV(1.0D, y, -thickness, u2, v);
        }
        t.draw();
    }

    /** Phantom: the game. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc;

    public static legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc$get$mc(ItemRenderer e) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation RES_ITEM_GLINT = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/misc/enchanted_item_glint.png");
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation RES_MAP_BACKGROUND = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/map/map_background.png");
    private static final legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation RES_UNDERWATER_OVERLAY = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("textures/misc/underwater.png");
}
