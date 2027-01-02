package org.kylebeep.legacyconnector.core;

import java.util.Arrays;

/**
 * Nightlies of Legacy Connector dropped the blank lines of a list in a Forge configuration when they read it (1.12.2 until 2026-12-05, 1.7.10 until
 * 2026-12-31) and saved the file without them. A mod whose list has a fixed shape with a blank entry in it then finds one entry too few in every start
 * (RFTools: "Something went wrong parsing the spawnamount setting" for each mob). Forge keeps those lines, and so does the layer now.
 */
public final class ConfigBlankLines {
    private ConfigBlankLines() {}

    /**
     * Whether {@code saved} is {@code defaults} with its blank entries gone: then the file lost them and the defaults are what it held. A list that holds
     * anything else, and an emptied one, is the player's own.
     */
    public static boolean lost(String[] saved, String[] defaults) {
        if (saved == null || defaults == null || saved.length == 0 || saved.length >= defaults.length) return false;
        return Arrays.equals(saved, Arrays.stream(defaults).filter(s -> s != null && !s.isBlank()).toArray(String[]::new));
    }
}
