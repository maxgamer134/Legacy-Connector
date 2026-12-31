package legacyconnector.v1_7_10.net.minecraft.client.resources;

import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;

/** 1.7.10's client-side translation entry point; the same table as {@link StatCollector}. */
public class I18n {
    public static String format(String key, Object... args) {
        String text = StatCollector.translateToLocal(key);
        if (text == null || text.indexOf('%') < 0) return text;
        try {
            return String.format(text, args); // without values too: "%%" is one sign
        } catch (java.util.IllegalFormatException e) {
            return "Format error: " + text;
        }
    }
}
