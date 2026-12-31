package legacyconnector.v1_12_2.net.minecraftforge.fml.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code GuiScrollingList.drawScreen} asks the list's owner to draw its background first. */
class GuiScrollingListDraw1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    private static final class Rows extends GuiScrollingList {
        int backgrounds;

        Rows() {
            super((Minecraft) null, 100, 100, 0, 100, 0, 10, 200, 200);
        }

        @Override public int getSize() { return 0; }
        @Override public void elementClicked(int index, boolean doubleClick) { }
        @Override public boolean isSelected(int index) { return false; }
        @Override public void drawBackground() { backgrounds++; }
        @Override public void drawSlot(int slotIdx, int entryRight, int slotTop, int slotBuffer, Tessellator tess) { }
    }

    @Test
    void drawingTheListDrawsItsBackgroundOnce() {
        var rows = new Rows();
        rows.drawScreen(0, 0, 0.0F);
        assertEquals(1, rows.backgrounds);
    }
}
