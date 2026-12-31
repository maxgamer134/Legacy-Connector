package legacyconnector.v1_12_2.mcjty.theoneprobe.config;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfig;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.TextStyleClass;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.ProbeConfig;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;

/** TOP's settings, at the values a default install had (the fields mods read for their bar colours and formats). */
public class Config {
    public static int rfbarFilledColor = 0xffdd0000;
    public static int rfbarAlternateFilledColor = 0xff430000;
    public static int rfbarBorderColor = 0xff555555;
    public static NumberFormat rfFormat = NumberFormat.COMPACT;
    public static int tankbarFilledColor = 0xff0000dd;
    public static int tankbarAlternateFilledColor = 0xff000043;
    public static int tankbarBorderColor = 0xff555555;
    public static NumberFormat tankFormat = NumberFormat.COMPACT;
    public static int chestContentsBorderColor = 0xff006699;
    public static boolean compactEqualStacks = true;
    public static boolean harvestStyleVanilla = true;
    public static int needsProbe = 0;
    public static boolean extendedInMain = false;

    /** The style of each text class, as in TOP's config file: colours and style names, comma separated, or "context". */
    public static Map<TextStyleClass, String> textStyleClasses = new HashMap<>();

    static {
        textStyleClasses.put(TextStyleClass.NAME, "white");
        textStyleClasses.put(TextStyleClass.MODNAME, "blue,italic");
        textStyleClasses.put(TextStyleClass.ERROR, "red,bold");
        textStyleClasses.put(TextStyleClass.WARNING, "yellow");
        textStyleClasses.put(TextStyleClass.OK, "green");
        textStyleClasses.put(TextStyleClass.INFO, "white");
        textStyleClasses.put(TextStyleClass.INFOIMP, "blue");
        textStyleClasses.put(TextStyleClass.OBSOLETE, "gray,strikethrough");
        textStyleClasses.put(TextStyleClass.LABEL, "gray");
        textStyleClasses.put(TextStyleClass.PROGRESS, "white");
    }

    /** The section-sign codes of a text class; "context" stays that word, "" for a class without a style. */
    public static String getTextStyle(TextStyleClass styleClass) {
        String style = textStyleClasses.get(styleClass);
        if (style == null) return "";
        if ("context".equals(style)) return "context";
        StringBuilder codes = new StringBuilder();
        for (String name : style.split(",")) {
            TextFormatting format = name.isEmpty() ? null : TextFormatting.getValueByName(name);
            if (format != null) codes.append(format);
        }
        return codes.toString();
    }

    private static final ProbeConfig DEFAULT = new ProbeConfig();
    private static IProbeConfig real = DEFAULT;

    public static ProbeConfig getDefaultConfig() {
        return DEFAULT;
    }

    public static IProbeConfig getRealConfig() {
        return real;
    }

    /** The settings of the look that is being answered, after the mods' config providers. */
    public static void setRealConfig(IProbeConfig config) {
        real = config;
    }
}
