package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.ScreenGuard;

/** Hosts a 1.12.2 {@link GuiScreen} that has no container (config screens, manuals, client-only GUIs). */
public class LegacyScreen1122 extends Screen implements ScreenGuard.Host, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return legacy;
    }

    private final GuiScreen legacy;
    private final KeyRouter1122 keys = new KeyRouter1122(true);
    private boolean failed;

    public LegacyScreen1122(GuiScreen legacy) {
        super(Component.empty());
        this.legacy = legacy;
    }

    public GuiScreen legacy() {
        return legacy;
    }

    @Override
    public Object mcc$hosted() {
        return legacy;
    }

    private void guard(Runnable code) {
        if (!failed) failed = !ScreenGuard.run(this, code);
    }

    /** initGui is not entered again from inside itself (a resize the init caused rebuilds the screen, #470). */
    private final ReentryGuard initGuard = new ReentryGuard();

    @Override
    protected void init() {
        if (initGuard.running()) return;
        failed = false;
        initGuard.run(() -> guard(() -> {
            if (resizing) legacy.onResize(Minecraft.getMinecraft(), width, height);
            else legacy.setWorldAndResolution(Minecraft.getMinecraft(), width, height);
        }));
    }

    /** The window changed its size: 1.12 called {@code onResize} then, whose base sets the screen up again (a mod keeps its typed text or page there). */
    private boolean resizing;

    @Override
    public void resize(net.minecraft.client.Minecraft minecraft, int width, int height) {
        resizing = true;
        try {
            super.resize(minecraft, width, height);
        } finally {
            resizing = false;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (failed) return;
        RenderContext.beginGui(graphics);
        try {
            guard(() -> {
                if (ScreenEvents1122.drawPre(legacy, mouseX, mouseY, partialTick)) legacy.drawScreen(mouseX, mouseY, partialTick);
                ScreenEvents1122.drawPost(legacy, mouseX, mouseY, partialTick); // also when a handler drew the screen itself
            });
        } finally {
            RenderContext.end();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // legacy drawScreen draws its own background (drawDefaultBackground)
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        keys.flush(legacy);
        guard(() -> legacy.mcc$input.event(() -> legacy.mcc$mouseClicked((int) x, (int) y, button)));
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        guard(() -> legacy.mcc$input.event(() -> legacy.mcc$mouseReleased((int) x, (int) y, button)));
        return true;
    }

    /** Every movement, with a button held or without: the game calls this once for each, and {@link #mouseDragged} after it for the same one. */
    @Override
    public void mouseMoved(double x, double y) {
        guard(() -> legacy.mcc$input.event(() -> legacy.mcc$mouseMoved((int) x, (int) y)));
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return true; // the old screen had this movement in mouseMoved
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        guard(() -> legacy.mcc$input.event(() -> legacy.mcc$mouseScrolled((int) x, (int) y, scrollY)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        guard(() -> keys.keyPressed(legacy, key, modifiers));
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        guard(() -> keys.keyReleased(legacy, key));
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        guard(() -> keys.charTyped(legacy, c));
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void tick() {
        guard(() -> {
            keys.flush(legacy);
            legacy.mcc$tick(() -> net.minecraft.client.Minecraft.getInstance().screen);
        });
    }

    @Override
    public boolean isPauseScreen() {
        return legacy.doesGuiPauseGame();
    }

    @Override
    public void removed() {
        ScreenGuard.runQuiet(this, legacy::onGuiClosed);
    }
}
