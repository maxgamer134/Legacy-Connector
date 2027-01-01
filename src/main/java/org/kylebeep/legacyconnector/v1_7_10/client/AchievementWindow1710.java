package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Draws 1.7.10's achievement window ({@code Minecraft.guiAchievement}) while a mod shows one. */
public final class AchievementWindow1710 {
    private static boolean warned;

    private AchievementWindow1710() {}

    public static void render(GuiGraphics graphics) {
        var window = Minecraft.getMinecraft().guiAchievement;
        if (!window.mcc$open()) return;
        RenderContext.beginGui(graphics);
        try {
            window.updateAchievementWindow();
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            window.clearAchievements();
            if (!warned) {
                warned = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Gui").warn("A legacy achievement window failed to draw", e);
            }
        } finally {
            RenderContext.end();
        }
    }
}
