package org.kylebeep.legacyconnector.core.pack;

import java.util.Locale;
import org.kylebeep.legacyconnector.core.LegacyConfig;

/**
 * Which texture style the generated resource pack follows ({@code textures.style}): {@code modern} (legacy mods' old vanilla art is
 * modernized: texture copies, ore backgrounds, leaves), {@code legacy} (the reverse: legacy textures keep their old art, and modern mods'
 * ores are repainted onto Programmer Art's stone), or {@code auto} (legacy while the Programmer Art pack is on, else modern).
 */
public final class TextureStyle {
    private TextureStyle() {}

    /** Whether the old style is in force (client; always false on a dedicated server, which builds no resource pack). */
    public static boolean old() {
        String v = LegacyConfig.textureStyle().toLowerCase(Locale.ROOT);
        if (v.equals("legacy") || v.equals("old")) return true;
        if (v.equals("modern") || v.equals("new")) return false;
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return false;
        try {
            return Client.programmerArtOn();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static final class Client {
        static boolean programmerArtOn() {
            return net.minecraft.client.Minecraft.getInstance().getResourcePackRepository().getSelectedIds().contains("programmer_art");
        }
    }
}
