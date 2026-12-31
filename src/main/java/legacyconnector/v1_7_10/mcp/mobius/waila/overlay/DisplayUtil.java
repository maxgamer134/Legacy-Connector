package legacyconnector.v1_7_10.mcp.mobius.waila.overlay;

import java.util.regex.Matcher;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.gui.Gui;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;

/** Waila's helpers, which mods' tooltip renderers measure and draw with. */
public class DisplayUtil {
    private static FontRenderer font() {
        return Minecraft.getMinecraft().fontRenderer;
    }

    /** The width of a tooltip line: its text without marks, 8 for every icon mark, and what the renderers named in it ask for. */
    public static int getDisplayWidth(String s) {
        if (s == null || s.isEmpty()) return 0;
        int width = 0;
        Matcher render = SpecialChars.patternRender.matcher(s);
        while (render.find()) {
            IWailaTooltipRenderer renderer = WailaBridge.INSTANCE.tooltipRenderer(render.group("name"));
            if (renderer != null) width += renderer.getSize(SpecialChars.mcc$values(render), WailaBridge.INSTANCE.looking).width;
        }
        Matcher icon = SpecialChars.patternIcon.matcher(s);
        while (icon.find()) width += 8;
        return width + font().getStringWidth(stripSymbols(s));
    }

    public static String stripSymbols(String s) {
        String out = SpecialChars.patternRender.matcher(s).replaceAll("");
        out = SpecialChars.patternMinecraft.matcher(out).replaceAll("");
        return SpecialChars.patternWaila.matcher(out).replaceAll("");
    }

    public static String stripWailaSymbols(String s) {
        return SpecialChars.patternWaila.matcher(SpecialChars.patternRender.matcher(s).replaceAll("")).replaceAll("");
    }

    public static void renderStack(int x, int y, ItemStack stack) {
        if (stack == null || stack.getItem() == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        RenderItem items = new RenderItem();
        items.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
        items.renderItemOverlayIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
    }

    public static void drawString(String text, int x, int y, int colour, boolean shadow) {
        if (shadow) font().drawStringWithShadow(text, x, y, colour);
        else font().drawString(text, x, y, colour);
    }

    /** A quad of the bound texture (256 x 256): {@code tw} x {@code th} of it from (u, v), drawn {@code w} x {@code h}. */
    public static void drawTexturedModalRect(int x, int y, int u, int v, int w, int h, int tw, int th) {
        Tessellator t = Tessellator.mcc$get$instance();
        t.startDrawingQuads();
        t.setColorOpaque_F(1.0F, 1.0F, 1.0F);
        drawRect(t, x, y, 0, w, h, u / 256.0, v / 256.0, (u + tw) / 256.0, (v + th) / 256.0);
        t.draw();
    }

    public static void drawRect(Tessellator t, int x, int y, double z, int width, int height, double minU, double minV, double maxU, double maxV) {
        t.addVertexWithUV(x, y + height, z, minU, maxV);
        t.addVertexWithUV(x + width, y + height, z, maxU, maxV);
        t.addVertexWithUV(x + width, y, z, maxU, minV);
        t.addVertexWithUV(x, y, z, minU, minV);
    }

    /** A frame {@code thickness} wide in two colours, filled unless {@code fill} is -1. */
    public static void drawThickBeveledBox(int x1, int y1, int x2, int y2, int thickness, int topLeft, int bottomRight, int fill) {
        if (fill != -1) Gui.drawRect(x1 + 1, y1 + 1, x2 - 1, y2 - 1, fill);
        Gui.drawRect(x1, y1, x2 - 1, y1 + thickness, topLeft);
        Gui.drawRect(x1, y1, x1 + thickness, y2 - 1, topLeft);
        Gui.drawRect(x2 - thickness, y1, x2, y2 - 1, bottomRight);
        Gui.drawRect(x1, y2 - thickness, x2, y2, bottomRight);
    }
}
