package org.kylebeep.legacyconnector.v1_14_4.client;

import net.minecraft.client.Minecraft;

/** The game's helper class {@code net.minecraft.realms.Realms} of 1.14, as far as mods used it. */
public class Realms1143 {
    public static void setClipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    public static boolean isTouchScreen() {
        return Minecraft.getInstance().options.touchscreen().get();
    }

    public static long currentTimeMillis() {
        return net.minecraft.util.Util.getMillis();
    }

    public static String getName() {
        return Minecraft.getInstance().getUser().getName();
    }

    public static String getGameDirectoryPath() {
        return Minecraft.getInstance().gameDirectory.getAbsolutePath();
    }
}
