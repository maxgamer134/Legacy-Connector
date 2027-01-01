package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntityRendererChestHelper;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * Item form of blocks using legacy render type 22 ("chest"): the legacy {@link TileEntityRendererChestHelper}
 * draws them, exactly as 1.7.10's item renderer did.
 */
public class LegacyChestItemRenderer extends BlockEntityWithoutLevelRenderer {
    public LegacyChestItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(net.minecraft.world.item.ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ItemStack view = ItemStack.mcc$wrap(stack);
        if (view == null || !(view.getItem() instanceof ItemBlock ib)) return;
        Block block = ib.mcc$block();
        Item item = view.getItem();
        // 1.7.10 asked the stack's IItemRenderer before RenderBlocks.renderBlockAsItem reached the chest helper: a render type 22 block
        // with an item renderer of its own (GeoChests' chests, drawn by their tile entity renderer with the geode textures) is drawn by it
        if (hasItemRenderer(view, context)) {
            if (itemRenderer == null) itemRenderer = new LegacyItemRenderer();
            itemRenderer.renderByItem(stack, context, pose, buffers, light, overlay);
            return;
        }
        if (TileEntityRendererChestHelper.instance.getClass() == TileEntityRendererChestHelper.class) {
            // no mod installed its own chest helper: 1.7.10's default helper drew a vanilla chest here (blocks that extend BlockChest or
            // BlockEnderChest and bring no renderer of their own, such as Witchery's refilling chest)
            RenderContext.beginWorld(pose, buffers, light, overlay);
            Object chestSlot = context == ItemDisplayContext.GUI ? RenderContext.beginSlotItem(true) : null;
            try {
                renderVanillaChest(block, pose, RenderContext.legacyLitBuffers(), light, overlay);
            } finally {
                if (context == ItemDisplayContext.GUI) RenderContext.endSlotItem(chestSlot);
                RenderContext.end();
            }
            return;
        }
        RenderContext.beginWorld(pose, buffers, light, overlay);
        Object slot = context == ItemDisplayContext.GUI ? RenderContext.beginSlotItem(true) : null;
        try {
            TileEntityRendererChestHelper.instance.renderChest(block, view.getItemDamage(), 0.0F);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            // keep the inventory usable if a legacy renderer breaks
        } finally {
            if (context == ItemDisplayContext.GUI) RenderContext.endSlotItem(slot);
            RenderContext.end();
        }
    }

    private LegacyItemRenderer itemRenderer;

    /** Whether the stack has a Forge IItemRenderer for this display context (or, out of slots, for the dropped form, as LegacyItemRenderer falls back). */
    private static boolean hasItemRenderer(ItemStack view, ItemDisplayContext context) {
        var type = switch (context) {
            case GUI -> legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.INVENTORY;
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON;
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, HEAD -> legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED;
            default -> legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.ENTITY;
        };
        if (legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(view,
                legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$form(view, type)) != null) return true;
        return context != ItemDisplayContext.GUI && legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(view,
                legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.ENTITY) != null;
    }

    /** A chest drawn by legacy code through {@code RenderBlocks.renderBlockAsItem}, in the unit cube of the current legacy matrix. */
    public static void renderInContext(Block block, int meta, float brightness) {
        TileEntityRendererChestHelper.instance.renderChest(block, meta, brightness);
    }

    /**
     * 1.7.10's own chest helper ({@link TileEntityRendererChestHelper#renderChest}, 1.6.4's ChestItemRenderHelper): entity renderers call it
     * for a falling or carried chest (an air-dropped crate), and a mod's helper hands it the blocks it does not know.
     */
    public static void renderDefault(Block block) {
        PoseStack pose = RenderContext.pose();
        if (pose == null || block == null) return;
        // The legacy chest without a world faced south, and so does the game's: its renderer asks a chest without a level for no block state.
        // Both chest renderers of 1.7.10 set white before the model and left white behind.
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        renderVanillaChest(block, pose, RenderContext.legacyLitBuffers(), RenderContext.light(), RenderContext.overlay());
        legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void renderVanillaChest(Block block, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var pos = net.minecraft.core.BlockPos.ZERO;
        net.minecraft.world.level.block.entity.BlockEntity be;
        if (block.mcc$vanilla != null && "minecraft:ender_chest".equals(block.mcc$vanilla.legacyName())) {
            be = new net.minecraft.world.level.block.entity.EnderChestBlockEntity(pos, net.minecraft.world.level.block.Blocks.ENDER_CHEST.defaultBlockState());
        } else if (block.mcc$vanilla != null && "minecraft:trapped_chest".equals(block.mcc$vanilla.legacyName())) {
            be = new net.minecraft.world.level.block.entity.TrappedChestBlockEntity(pos, net.minecraft.world.level.block.Blocks.TRAPPED_CHEST.defaultBlockState());
        } else {
            be = new net.minecraft.world.level.block.entity.ChestBlockEntity(pos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        }
        try {
            Minecraft.getInstance().getBlockEntityRenderDispatcher().renderItem(be, pose, buffers, light, overlay);
        } catch (RuntimeException e) {
            // keep the inventory usable
        }
    }
}
