package org.kylebeep.legacyconnector.v1_19_2.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * Where a container window's place on the screen is kept while it draws its labels. Up to 1.19.3 {@code AbstractContainerScreen.render} moved the game's own
 * matrix ({@code translatef(leftPos, topPos, 0)}, since 1.17 on {@code RenderSystem.getModelViewStack()}) and handed {@code renderLabels} a stack
 * without it, so what a mod scaled or turned there with {@code GlStateManager} or {@code RenderSystem} stood inside the window. Since 1.19.4 the place is in
 * the stack, which the shader multiplies after the game's matrix: a mod's scale also scaled the way to the window (Silent Gear's crafting station: its text
 * beside the panel). Read in the class of 1.14.4, 1.15.2, 1.16.5, 1.17.1, 1.18.2, 1.19.2, 1.19.3, 1.19.4 and 1.20.1.
 */
public final class WindowMatrix1192 {
    private WindowMatrix1192() {}

    /** Whether a version's windows stood in the game's own matrix, for the versions whose mods run on the game's own classes (1.13.2 to 1.19.3). */
    static boolean inGameMatrix(String version) {
        if (version == null || !version.startsWith("1.")) return false;
        String[] parts = version.split("\\.");
        if (parts.length < 2) return false;
        try {
            int minor = Integer.parseInt(parts[1]);
            return minor >= 13 && minor < 19 || minor == 19 && (parts.length < 3 || Integer.parseInt(parts[2]) < 4);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static final ClassValue<Boolean> OLD = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            // the class whose labels are drawn decides: a mod may build on another mod's window
            var own = OwnMethods1201.nearest(type, OwnMethods1201::belowTheGame, "renderLabels", void.class, GuiGraphics.class, int.class, int.class);
            return own != null && inGameMatrix(LegacyCallers.writtenFor(own.owner()));
        }
    };

    /** Whether the labels of a window of this class were written for the place in the game's matrix. */
    public static boolean old(Class<?> screen) {
        return OLD.get(screen);
    }

    /** Draws with everything {@code graphics} was moved by in the game's own matrix, and nothing of it in the stack. */
    public static void inGameMatrix(GuiGraphics graphics, Runnable draw) {
        graphics.flush(); // what is waiting is drawn with the matrix it was made for
        PoseStack pose = graphics.pose();
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix().mul(pose.last().pose());
        RenderSystem.applyModelViewMatrix();
        pose.pushPose();
        pose.setIdentity();
        try {
            draw.run();
            graphics.flush();
        } finally {
            pose.popPose();
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
