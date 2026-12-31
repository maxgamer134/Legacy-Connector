package legacyconnector.v1_12_2.mcp.mobius.waila.overlay;

import java.util.regex.Matcher;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaTooltipRenderer;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;

/** Waila's text helpers, which mods' tooltip renderers measure and draw their text with. */
public class DisplayUtil {
    private static FontRenderer font() {
        return Minecraft.getMinecraft().fontRenderer;
    }

    /** The lines of an item's tooltip, the name in the colour of its rarity; an item that throws is "Unnamed". */
    public static java.util.List<String> itemDisplayNameMultiline(legacyconnector.v1_12_2.net.minecraft.item.ItemStack itemstack) {
        java.util.List<String> lines = null;
        try {
            var mc = net.minecraft.client.Minecraft.getInstance() == null ? null : Minecraft.getMinecraft();
            lines = itemstack.getTooltip(mc == null ? null : Minecraft.mcc$get$player(mc), legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);
        } catch (RuntimeException | LinkageError e) {
            // stays unnamed
        }
        lines = lines == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(lines);
        if (lines.isEmpty()) lines.add("Unnamed");
        if (lines.get(0) == null || lines.get(0).isEmpty()) lines.set(0, "Unnamed");
        lines.set(0, itemstack.getRarity().color + lines.get(0));
        return lines;
    }

    /** The name line of Waila's tooltip for an item. */
    public static String itemDisplayNameShort(legacyconnector.v1_12_2.net.minecraft.item.ItemStack itemstack) {
        return String.format(legacyconnector.v1_12_2.mcp.mobius.waila.config.FormattingConfig.blockFormat, itemDisplayNameMultiline(itemstack).get(0));
    }

    /** The width of a tooltip line: its text without Waila's marks, 8 for every icon mark, and what the renderers named in it ask for. */
    public static int getDisplayWidth(String s) {
        if (s == null || s.isEmpty()) return 0;
        int width = 0;
        for (String part : s.split(SpecialChars.WailaSplitter)) {
            Matcher render = SpecialChars.patternRender.matcher(part);
            while (render.find()) {
                IWailaTooltipRenderer renderer = ModuleRegistrar.instance().getTooltipRenderer(render.group("name"));
                if (renderer == null) continue;
                width += renderer.getSize(render.group("args").split("\\+,"), ModuleRegistrar.instance().mcc$looking()).width;
                s = s.replace(part, "");
            }
        }
        Matcher icon = SpecialChars.patternIcon.matcher(s);
        while (icon.find()) width += 8;
        return width + font().getStringWidth(stripWailaSymbols(s));
    }

    public static String stripSymbols(String s) {
        String out = SpecialChars.patternRender.matcher(s).replaceAll("");
        out = SpecialChars.patternMinecraft.matcher(out).replaceAll("");
        return SpecialChars.patternWaila.matcher(out).replaceAll("");
    }

    public static String stripWailaSymbols(String s) {
        return SpecialChars.patternRender.matcher(SpecialChars.patternWaila.matcher(s).replaceAll("")).replaceAll("");
    }

    public static void drawString(String text, int x, int y, int colour, boolean shadow) {
        if (shadow) font().drawStringWithShadow(text, x, y, colour);
        else font().drawString(text, x, y, colour);
    }
}
