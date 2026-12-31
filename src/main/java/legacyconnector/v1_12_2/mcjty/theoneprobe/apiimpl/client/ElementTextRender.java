package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.client;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.TextStyleClass;
import legacyconnector.v1_12_2.mcjty.theoneprobe.config.Config;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;

/** How The One Probe drew and measured a text; mods' own elements draw theirs with it. */
public class ElementTextRender {
    /** White with a shadow, over what is there; TOP's marks for translations and text classes are resolved first. */
    public static void render(String text, int x, int y) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 32.0F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.disableBlend();
        Minecraft.getMinecraft().fontRenderer.drawStringWithShadow(mcc$styled(text, key -> I18n.format(key)), x, y, 0xFFFFFF);
        GlStateManager.enableDepth();
        GlStateManager.enableBlend();
        GlStateManager.popMatrix();
        GlStateManager.disableLighting();
    }

    public static int getWidth(String text) {
        return Minecraft.getMinecraft().fontRenderer.getStringWidth(mcc$styled(text, key -> I18n.format(key)));
    }

    /** TOP's {@code stylifyString}: translations between marks, then the codes of each text class; a "context" class takes the first other one's. */
    public static String mcc$styled(String text, java.util.function.UnaryOperator<String> translate) {
        while (text.contains("{*") && text.contains("*}")) {
            int start = text.indexOf("{*");
            int end = text.indexOf("*}");
            if (start >= end) break;
            text = text.substring(0, start) + translate.apply(text.substring(start + 2, end)).trim() + text.substring(end + 2);
        }
        if (!text.contains("{=")) return text;
        List<TextStyleClass> fromContext = new ArrayList<>();
        TextStyleClass context = null;
        for (TextStyleClass style : Config.textStyleClasses.keySet()) {
            if (!text.contains(style.toString())) continue;
            String codes = Config.getTextStyle(style);
            if ("context".equals(codes)) {
                fromContext.add(style);
                continue;
            }
            if (context == null) context = style;
            text = text.replace(style.toString(), codes);
        }
        if (context != null) for (TextStyleClass style : fromContext) text = text.replace(style.toString(), Config.getTextStyle(context));
        return text;
    }
}
