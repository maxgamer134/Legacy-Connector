package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.item.ItemMap;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;

/**
 * The picture of a 1.7.10 mod's map item in hand: Forge drew every {@code ItemMap} as a map there, with the item's own {@code FIRST_PERSON_MAP} renderer when it has one.
 * (In an item frame 1.7.10 drew only the vanilla map as one.)
 */
public final class MapDrawing1710 {
    private MapDrawing1710() {}

    /** The mod's map item behind a modern stack, or null. */
    public static ItemMap mapItem(net.minecraft.world.item.ItemStack stack) {
        return stack != null && stack.getItem() instanceof LegacyItemHolder h && h.legacyItem() instanceof ItemMap map ? map : null;
    }

    /** The pose is where the game drew the map's background. */
    public static void inHand(net.minecraft.world.item.ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemMap map = mapItem(stack);
        if (map == null) return;
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            Minecraft mc = Minecraft.getMinecraft();
            ItemStack view = ItemStack.mcc$wrap(stack);
            var data = map.getMapData(view, Minecraft.mcc$get$theWorld(mc));
            IItemRenderer custom = MinecraftForgeClient.getItemRenderer(view, IItemRenderer.ItemRenderType.FIRST_PERSON_MAP);
            if (custom != null) custom.renderItem(IItemRenderer.ItemRenderType.FIRST_PERSON_MAP, view, Minecraft.mcc$get$thePlayer(mc), mc.getTextureManager(), data);
            else if (data != null) mc.entityRenderer.getMapItemRenderer().func_148250_a(data, false);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            if (!failed) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Maps").warn("Drawing the held map {} failed (reported once)", stack, e);
            failed = true;
        } finally {
            RenderContext.end();
        }
    }

    private static boolean failed;
}
