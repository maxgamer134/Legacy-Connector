package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 1.12.2's key list puts its scroll bar 35 pixels right of where a plain list has it (up to 1.8.9 it was 15). */
class KeyListScrollBar1122Test {
    @Test
    void besideTheWiderButtons() throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var list = (GuiKeyBindingList) ((sun.misc.Unsafe) field.get(null)).allocateInstance(GuiKeyBindingList.class); // the constructor needs a game
        list.width = 524;
        assertEquals(524 / 2 + 124 + 35, list.getScrollBarX());
    }
}
