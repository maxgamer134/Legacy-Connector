package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.object.book.BookModel;
import net.minecraft.client.model.geom.ModelLayers;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The open book of the enchanting table's screen, as the game's own screen draws it (1.12 set up a projection of its own for it). */
public final class EnchantingBook1122 {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/enchanting_table_book.png");

    private EnchantingBook1122() {}

    /** {@code x}, {@code y}: the screen's corner; {@code open} from 0 to 1, {@code flip}: how far the pages turned. */
    public static void draw(int x, int y, float open, float flip) {
        GuiGraphicsExtractor gui = RenderContext.gui();
        if (gui == null) return;
        BookModel model = new BookModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.BOOK));
        gui.flush();
        Lighting.setupForEntityInInventory();
        var pose = gui.pose();
        pose.pushPose();
        pose.translate(x + 33.0F, y + 31.0F, 100.0F);
        pose.scale(-40.0F, 40.0F, 40.0F);
        pose.mulPose(Axis.XP.rotationDegrees(25.0F));
        pose.translate((1.0F - open) * 0.2F, (1.0F - open) * 0.1F, (1.0F - open) * 0.25F);
        pose.mulPose(Axis.YP.rotationDegrees(-(1.0F - open) * 90.0F - 90.0F));
        pose.mulPose(Axis.XP.rotationDegrees(180.0F));
        model.setupAnim(0.0F, Mth.clamp(Mth.frac(flip + 0.25F) * 1.6F - 0.3F, 0.0F, 1.0F), Mth.clamp(Mth.frac(flip + 0.75F) * 1.6F - 0.3F, 0.0F, 1.0F), open);
        model.renderToBuffer(pose, gui.bufferSource().getBuffer(model.renderType(TEXTURE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        gui.flush();
        pose.popPose();
        Lighting.setupFor3DItems();
    }
}
