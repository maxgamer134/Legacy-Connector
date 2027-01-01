package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * {@code File.listFiles()} in legacy 1.20.1 code: Forge kept every mod jar in {@code mods/}; the layer keeps legacy jars in version folders
 * ({@code mods/1.20.1/}, {@code mods/1.19.2/}...). Code that lists the game's mods folder to find a jar by name (a service that checks its companion
 * mod's version in that jar's {@code mods.toml}) sees the jars of the 1.20.1 pipeline's folders there too, as on Forge. Any other folder is listed as
 * it is. Names no game class: the call runs in every legacy class, early code included.
 */
public final class ModsFolder1201 {
    private ModsFolder1201() {}

    /** The version folders of the in-place pipeline (Mc1165Jars to the 1.20.1 folder in the loader). */
    static final List<String> FOLDERS = List.of("1.20.6", "1.20.5", "1.20.4", "1.20.3", "1.20.2", "1.20.1", "1.19.2", "1.18.2", "1.17.1", "1.16.5", "1.15.2", "1.14.4", "1.13.2");

    public static File[] listFiles(File dir) {
        File[] base = dir.listFiles();
        if (base == null || !isModsFolder(dir)) return base;
        List<File> out = new ArrayList<>(Arrays.asList(base));
        Set<String> names = new java.util.HashSet<>();
        for (File f : base) names.add(f.getName());
        for (String folder : FOLDERS) {
            File[] jars = new File(dir, folder).listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".jar"));
            if (jars == null) continue;
            for (File jar : jars) if (names.add(jar.getName())) out.add(jar);
        }
        return out.toArray(new File[0]);
    }

    /** The game's mods folder (a folder named mods holding one of the version folders). */
    static boolean isModsFolder(File dir) {
        if (!dir.getName().equals("mods")) return false;
        for (String folder : FOLDERS) if (new File(dir, folder).isDirectory()) return true;
        return false;
    }
}
