package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * An item as 1.7.10's RenderItem drew it when a mod draws one itself (on an altar, a pedestal, in a pipe): bobbing and turning by the entity's
 * age and {@code hoverStart}, several copies for a bigger stack, each step asking the renderer's own {@code shouldBob}, {@code shouldSpreadItems},
 * {@code getMiniBlockCount} and {@code getMiniItemCount}. The pictures come from the modern item models. The flat, camera-facing icon of the
 * "fast" graphics setting is left out: the game has no such look any more.
 */
public final class DroppedItemLook {
    private DroppedItemLook() {}

    /** How far apart the copies of a flat item lie: its thickness and the gap. */
    private static final float LAYER = 0.0625F + 0.021875F;

    public static void draw(RenderItem renderer, EntityItem entity, double x, double y, double z, float partialTicks, TextureManager textures, RenderBlocks blocks) {
        ItemStack stack = entity.getEntityItem();
        if (stack == null || stack.getItem() == null) return;
        Random random = new Random(187L);
        float age = EntityItem.mcc$get$age(entity) + partialTicks, hover = EntityItem.mcc$get$hoverStart(entity);
        GL11.glPushMatrix();
        try {
            float bob = renderer.shouldBob() ? legacyconnector.v1_7_10.net.minecraft.util.MathHelper.sin(age / 10.0F + hover) * 0.1F + 0.1F : 0.0F;
            float turn = (age / 20.0F + hover) * 57.295776F;
            int size = ItemStack.mcc$get$stackSize(stack);
            byte copies = renderer.getMiniBlockCount(stack, (byte) (size > 40 ? 5 : size > 20 ? 4 : size > 5 ? 3 : size > 1 ? 2 : 1));
            GL11.glTranslatef((float) x, (float) y + bob, (float) z);
            if (legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient.renderEntityItem(entity, stack, bob, turn, random, textures, blocks, copies)) return;
            Block block = stack.getItemSpriteNumber() == 0 && stack.getItem() instanceof ItemBlock ? Block.getBlockFromItem(stack.getItem()) : null;
            if (block != null && RenderBlocks.renderItemIn3d(block.getRenderType())) block(block, stack, turn, copies, random, textures, blocks);
            else icon(renderer, stack, turn, size);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void block(Block block, ItemStack stack, float turn, int copies, Random random, TextureManager textures, RenderBlocks blocks) {
        GL11.glRotatef(turn, 0.0F, 1.0F, 0.0F);
        if (RenderItem.renderInFrame) {
            GL11.glScalef(1.25F, 1.25F, 1.25F);
            GL11.glTranslatef(0.0F, 0.05F, 0.0F);
            GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
        }
        float scale = blockScale(block);
        boolean blend = block.getRenderBlockPass() > 0;
        if (blend) blend();
        GL11.glScalef(scale, scale, scale);
        for (int i = 0; i < copies; i++) {
            GL11.glPushMatrix();
            if (i > 0) scatter(random, 0.2F / scale);
            if (block.mcc$vanilla == null) {
                textures.bindTexture(TextureMap.locationBlocksTexture);
                blocks.renderBlockAsItem(block, stack.getItemDamage(), 1.0F);
            } else {
                // a block of the game: its own model, whose front looks north where the old one's looked south, turned by 90 degrees as the old one was
                GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
                model(stack, ItemDisplayContext.NONE);
            }
            GL11.glPopMatrix();
        }
        if (blend) GL11.glDisable(3042);
    }

    private static void icon(RenderItem renderer, ItemStack stack, float turn, int size) {
        boolean framed = RenderItem.renderInFrame;
        if (framed) {
            GL11.glScalef(0.5128205F, 0.5128205F, 0.5128205F);
            GL11.glTranslatef(0.0F, -0.05F, 0.0F);
        } else {
            GL11.glScalef(0.5F, 0.5F, 0.5F);
        }
        GL11.glRotatef(framed ? 180.0F : turn, 0.0F, 1.0F, 0.0F);
        int copies = renderer.getMiniItemCount(stack, (byte) (size < 2 ? 1 : size < 16 ? 2 : size < 32 ? 3 : 4));
        Random random = new Random(187L);
        GL11.glPushMatrix();
        GL11.glTranslatef(-0.5F, -0.25F, -(LAYER * copies / 2.0F));
        for (int i = 0; i < copies; i++) {
            if (i > 0 && renderer.shouldSpreadItems()) {
                float dx = (random.nextFloat() * 2.0F - 1.0F) * 0.3F / 0.5F;
                float dy = (random.nextFloat() * 2.0F - 1.0F) * 0.3F / 0.5F;
                random.nextFloat(); // drawn from, never used
                GL11.glTranslatef(dx, dy, LAYER);
            } else {
                GL11.glTranslatef(0.0F, 0.0F, LAYER);
            }
            // the old sheet of pixels stood in 0..1 behind z = 0, its picture facing away from z; the modern model is centred and faces z
            GL11.glPushMatrix();
            GL11.glTranslatef(0.5F, 0.5F, -0.03125F);
            GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
            model(stack, ItemDisplayContext.NONE);
            GL11.glPopMatrix();
        }
        GL11.glPopMatrix();
    }

    /** The modern item model, centred on the origin and one block wide. */
    private static void model(ItemStack stack, ItemDisplayContext context) {
        var mc = Minecraft.getInstance();
        var modern = stack.mcc$displayStack();
        if (mc == null || modern.isEmpty()) return;
        var model = mc.getItemRenderer().getModel(modern, (net.minecraft.world.level.Level) (Object) mc.level, null, 0);
        mc.getItemRenderer().render(modern, context, false, RenderContext.pose(), RenderContext.buffers(), RenderContext.light(), RenderContext.overlay(), model);
    }

    /** Forge's part: an item whose {@code IItemRenderer} draws dropped items; false when it has none. */
    public static boolean custom(EntityItem entity, ItemStack stack, float bob, float turn, Random random, TextureManager textures, RenderBlocks blocks, int count) {
        IItemRenderer custom = MinecraftForgeClient.getItemRenderer(stack, ItemRenderType.ENTITY);
        if (custom == null) return false;
        if (custom.shouldUseRenderHelper(ItemRenderType.ENTITY, stack, ItemRendererHelper.ENTITY_ROTATION)) GL11.glRotatef(turn, 0.0F, 1.0F, 0.0F);
        if (!custom.shouldUseRenderHelper(ItemRenderType.ENTITY, stack, ItemRendererHelper.ENTITY_BOBBING)) GL11.glTranslatef(0.0F, -bob, 0.0F);
        boolean cube = custom.shouldUseRenderHelper(ItemRenderType.ENTITY, stack, ItemRendererHelper.BLOCK_3D);
        if (textures != null) textures.bindTexture(stack.getItemSpriteNumber() == 0 ? TextureMap.locationBlocksTexture : TextureMap.locationItemsTexture);
        RenderContext.setSheet(LegacyItemRenderer.ownSheet(stack)); // after the bind, which forgets it: 1.4.7/1.5.2 renderers draw tile numbers of it
        try {
            drawn(custom, entity, stack, random, blocks, count, cube);
        } finally {
            RenderContext.setSheet(null);
        }
        return true;
    }

    private static void drawn(IItemRenderer custom, EntityItem entity, ItemStack stack, Random random, RenderBlocks blocks, int count, boolean cube) {
        Block block = stack.getItem() instanceof ItemBlock ? Block.getBlockFromItem(stack.getItem()) : null;
        if (cube || block != null && RenderBlocks.renderItemIn3d(block.getRenderType())) {
            float scale = block == null ? 0.5F : blockScale(block);
            boolean blend = block != null && block.getRenderBlockPass() > 0;
            if (RenderItem.renderInFrame) {
                GL11.glScalef(1.25F, 1.25F, 1.25F);
                GL11.glTranslatef(0.0F, 0.05F, 0.0F);
                GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
            }
            if (blend) blend();
            GL11.glScalef(scale, scale, scale);
            for (int i = 0; i < count; i++) {
                GL11.glPushMatrix();
                if (i > 0) scatter(random, 0.2F / scale);
                run(custom, stack, blocks, entity);
                GL11.glPopMatrix();
            }
            if (blend) GL11.glDisable(3042);
        } else {
            GL11.glScalef(0.5F, 0.5F, 0.5F);
            run(custom, stack, blocks, entity);
        }
    }

    /** The locks in the order every legacy item draw takes them (see LegacyItemRenderer), then the mod's renderer. */
    private static void run(IItemRenderer custom, ItemStack stack, RenderBlocks blocks, EntityItem entity) {
        boolean lock = RenderContext.holdItemLock();
        try {
            synchronized (custom) {
                ItemDrawHooks.before(stack);
                custom.renderItem(ItemRenderType.ENTITY, stack, blocks, entity);
            }
        } finally {
            RenderContext.releaseItemLock(lock);
        }
    }

    /** Flat block shapes (crossed squares, stems, levers, torches) are drawn at half size, everything else at a quarter. */
    static float blockScale(Block block) {
        int type = block.getRenderType();
        return type == 1 || type == 19 || type == 12 || type == 2 ? 0.5F : 0.25F;
    }

    private static void blend() {
        GL11.glAlphaFunc(516, 0.1F);
        GL11.glEnable(3042);
        OpenGlHelper.glBlendFunc(770, 771, 1, 0);
    }

    private static void scatter(Random random, float width) {
        float dx = (random.nextFloat() * 2.0F - 1.0F) * width;
        float dy = (random.nextFloat() * 2.0F - 1.0F) * width;
        float dz = (random.nextFloat() * 2.0F - 1.0F) * width;
        GL11.glTranslatef(dx, dy, dz);
    }
}
