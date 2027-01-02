package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse;

/** Hosts a legacy {@link GuiScreen} that has no container (config screens, books, client-only GUIs). */
public class LegacyScreen extends Screen implements ScreenGuard.Host, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    public Object gapSubject() {
        return legacy;
    }

    private final GuiScreen legacy;
    private boolean failed;

    public LegacyScreen(GuiScreen legacy) {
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

    /**
     * What 1.7.10 gave its screens for the smooth part of a movement: how far the tick under way is ({@code timer.renderPartialTicks}, 0 to 1), which they add
     * to what they count in {@code updateScreen}. Since 1.12 a screen gets the length of the frame instead. {@code given} counts where no game runs.
     */
    static float partialTicks(float given) {
        var game = net.minecraft.client.Minecraft.getInstance();
        var timer = game == null ? null : game.getTimer();
        return timer == null ? given : timer.getGameTimeDeltaPartialTick(true); // screens tick while the world is frozen
    }

    @Override
    protected void init() {
        failed = !ScreenGuard.run(this, () -> legacy.setWorldAndResolution(Minecraft.getMinecraft(), width, height));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (failed) return;
        GuiScreen.mcc$beginFrame();
        RenderContext.beginGui(graphics);
        // 1.7.10's screen depth state: cleared depth, depth test on (see RenderContext.mcc$beginScreenDepth)
        RenderContext.mcc$beginScreenDepth();
        try {
            failed = !ScreenGuard.run(this, () -> legacy.drawScreen(mouseX, mouseY, partialTicks(partialTick)));
        } finally {
            RenderContext.end();
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // legacy drawScreen draws its own background (drawDefaultBackground)
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        SingleWorldUse.input(legacy, () -> legacy.mcc$input.event(() -> legacy.mcc$mouseClicked((int) x, (int) y, button)));
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        SingleWorldUse.input(legacy, () -> legacy.mcc$input.event(() -> legacy.mcc$mouseReleased((int) x, (int) y, button)));
        return true;
    }

    /** Every movement, with a button held or without: the game calls this once for each, and {@link #mouseDragged} after it for the same one. */
    @Override
    public void mouseMoved(double x, double y) {
        if (!failed) failed = !ScreenGuard.run(this, () -> SingleWorldUse.input(legacy, () -> legacy.mcc$input.event(() -> legacy.mcc$mouseMoved((int) x, (int) y))));
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return true; // the old screen had this movement in mouseMoved
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (!failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$input.event(() -> legacy.mcc$mouseScrolled((int) x, (int) y, scrollY)));
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        keyPairing.flush(this::sendKey);
        int legacyKey = LegacyKeys.toLegacy(key);
        if (legacyKey != 0 && !failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$input.key(() -> legacy.mcc$keyReleased(legacyKey)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        int legacyKey = LegacyKeys.toLegacy(key);
        if (legacyKey != 0 && !keyPairing.press(key, legacyKey, modifiers, this::sendKey)) SingleWorldUse.input(legacy, () -> legacy.mcc$input.key(() -> legacy.mcc$keyTyped(org.kylebeep.legacyconnector.core.input.KeyCharacters.control(key), legacyKey)));
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        keyPairing.character(c, this::sendKey);
        return true;
    }

    /** One legacy key event: the key and the character it typed together, as 1.7.10 delivered them. */
    private final LegacyKeyPairing keyPairing = new LegacyKeyPairing();

    private void sendKey(char c, int legacyKey) {
        SingleWorldUse.input(legacy, () -> legacy.mcc$input.key(() -> legacy.mcc$keyTyped(c, legacyKey)));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void tick() {
        keyPairing.flush(this::sendKey);
        if (!failed) failed = !ScreenGuard.run(this, () -> legacy.mcc$tick(ClientGui::open));
    }

    @Override
    public boolean isPauseScreen() {
        return legacy.doesGuiPauseGame();
    }

    @Override
    public void removed() {
        SingleWorldUse.input(legacy, legacy::onGuiClosed);
    }
}
