package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * A mod's question for a held key, {@code InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), key)}, in code that runs on both sides (a mod maker's
 * effect tick asking whether a grabbed player struggles). In single player the server thread shares the client's window. A dedicated server has neither the classes nor
 * a keyboard: loading Minecraft there ended the server's tick. No key is down there. The loader sends the question here ({@code KeyQuestions1201}).
 */
public final class HeldKeys1201 {
    private HeldKeys1201() {}

    /** {@code Minecraft.getInstance().getWindow().getWindow()}; 0 on a dedicated server. */
    public static long window() {
        return FMLEnvironment.getDist().isClient() ? Client.window() : 0L;
    }

    /** {@code InputConstants.isKeyDown(window, key)}; false on a dedicated server. */
    public static boolean isKeyDown(long window, int key) {
        return FMLEnvironment.getDist().isClient() && Client.isKeyDown(window, key);
    }

    /** Loaded on a client only. */
    private static final class Client {
        static long window() {
            return Minecraft.getInstance().getWindow().getWindow();
        }

        static boolean isKeyDown(long window, int key) {
            return InputConstants.isKeyDown(window, key);
        }
    }
}
