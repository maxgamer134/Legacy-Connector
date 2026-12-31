package org.kylebeep.legacyconnector.core.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import org.apache.commons.lang3.ArrayUtils;

/**
 * Reads options.txt again for old mods while the game is starting. Up to 1.18.2 the GUI scale was a plain number: a reading took what the file says. Since 1.19
 * a running game limits it to what fits the window, and while mods load the window still has its small first size: a file read again then left the player with
 * scale 2, and the next save wrote that into the file.
 */
public final class OptionsFile {
    private OptionsFile() {}

    /**
     * Adds a key registered after the game made its list of keys (client setup was the usual place) and gives it its saved key. Forge only added it to the
     * list; the file was read once more after all mods had loaded. Only the keys, volumes and skin parts are read here, as NeoForge does after loading.
     */
    public static synchronized void addKey(Options options, KeyMapping key) {
        if (ArrayUtils.contains(options.keyMappings, key)) return;
        options.keyMappings = ArrayUtils.add(options.keyMappings, key);
        options.load(true);
        KeyMapping.resetMapping();
    }

    /** {@code loadOptions()} as a mod for 1.18.2 or older calls it: everything is read, and the GUI scale is the file's, whatever the window's size is now. */
    public static void load(Options options) {
        options.load();
        int saved = savedGuiScale(options.getFile());
        OptionInstance<Integer> scale = options.guiScale();
        if (saved >= 0 && scale.get() != saved) scale.value = saved;
    }

    /** The GUI scale the file names, or -1. */
    static int savedGuiScale(java.io.File file) {
        if (file == null || !file.isFile()) return -1;
        int found = -1;
        try {
            // malformed bytes elsewhere in the file are no reason to miss the line
            for (String line : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\\R")) {
                if (line.startsWith("guiScale:")) found = Integer.parseInt(line.substring("guiScale:".length()).strip());
            }
        } catch (IOException | NumberFormatException e) {
            return -1;
        }
        return found;
    }
}
