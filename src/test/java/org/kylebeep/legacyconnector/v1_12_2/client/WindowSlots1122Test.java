package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_12_2.net.minecraft.inventory.Slot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** The slots of the game's own windows pass the old GuiContainer.drawSlot, where a mod's mixin may stand: its code runs, and the game draws the slot once. */
class WindowSlots1122Test {
    private static final List<String> TOLD = new ArrayList<>();
    private static String how;

    /** What a mixin makes of the method: code before the old drawing, or instead of it. */
    private static class Mixed extends GuiContainer {
        Mixed() {
            super(null);
        }

        @Override
        public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}

        @Override
        public void drawSlot(Slot slot) {
            TOLD.add("mod");
            if (how.equals("throws before")) throw new IllegalStateException("test");
            if (!how.equals("cancels")) super.drawSlot(slot);
            if (how.equals("throws after")) throw new IllegalStateException("test");
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        TOLD.clear();
    }

    private static List<String> drawn(String does) throws ReflectiveOperationException {
        how = does;
        var graphics = Allocated.of(GuiGraphics.class);
        Allocated.set(graphics, GuiGraphics.class, "pose", new PoseStack());
        var window = Allocated.of(Mixed.class);
        WindowSlots1122.through(Allocated.of(ContainerScreen.class), graphics, window, Allocated.of(Slot.class), () -> TOLD.add("game"));
        assertNull(window.mcc$modernSlotDrawer, "the window keeps nothing of this drawing");
        assertFalse(RenderContext.active(), "the frame is closed again");
        return TOLD;
    }

    @Test
    void theModsCodeRunsBeforeTheGamesDrawing() throws ReflectiveOperationException {
        assertEquals(List.of("mod", "game"), drawn("adds"));
    }

    @Test
    void aModThatDrawsTheSlotItselfKeepsTheGameOut() throws ReflectiveOperationException {
        assertEquals(List.of("mod"), drawn("cancels"));
    }

    @Test
    void aModThatFailsDoesNotCostTheSlot() throws ReflectiveOperationException {
        assertEquals(List.of("mod", "game"), drawn("throws before"));
        TOLD.clear();
        assertEquals(List.of("mod", "game"), drawn("throws after"));
    }

    @Test
    void withoutAMixinTheGameDrawsAlone() throws ReflectiveOperationException {
        assertFalse(WindowSlots1122.mixedInto());
        WindowSlots1122.draw(Allocated.of(ContainerScreen.class), null, null, () -> TOLD.add("game"));
        assertEquals(List.of("game"), TOLD);
    }
}
