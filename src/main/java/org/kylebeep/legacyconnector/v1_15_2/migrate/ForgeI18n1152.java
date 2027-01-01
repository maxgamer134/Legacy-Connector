package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.Map;
import org.kylebeep.legacyconnector.core.ForgeMessages;

/** Forge's translation helper of 1.13.2 to 1.16.1, which writes exceptions in another form (see {@link ForgeMessages}). */
public class ForgeI18n1152 {
    public static String getPattern(String patternName) {
        return ForgeMessages.getPattern(patternName);
    }

    /** The game's language is asked directly, so there is nothing to keep. */
    public static void loadLanguageData(Map<String, String> properties) {
    }

    public static String parseMessage(String i18nMessage, Object... args) {
        return ForgeMessages.TO_1_16_1.parseMessage(i18nMessage, args);
    }

    public static String parseFormat(String format, Object... args) {
        return ForgeMessages.TO_1_16_1.parseFormat(format, args);
    }
}
