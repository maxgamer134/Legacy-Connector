package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.18.2 mods were told the chat begins 48 above the bottom edge, and one that leaves it alone leaves it where it is. */
class ChatPlace1182Test {
    private static CustomizeGuiOverlayEvent.Chat chat() throws Exception {
        GameForTests.boot();
        return new CustomizeGuiOverlayEvent.Chat(null, Allocated.of(GuiGraphics.class), DeltaTracker.ONE, 0, 240 - 40);
    }

    @Test
    void aHandlerSeesTheOldPlaceAndMovesFromThere() throws Exception {
        var left = chat();
        int[] seen = new int[1];
        GuiEvents1182.chatPlace(left, old -> seen[0] = old.getPosY());
        assertEquals(240 - 48, seen[0]);
        assertEquals(240 - 40, left.getPosY());
        var moved = chat();
        GuiEvents1182.chatPlace(moved, old -> old.setPosY(old.getPosY() - 20));
        assertEquals(240 - 60, moved.getPosY());
    }

    /** 1.19.2's event is read and written by the mod itself. */
    @Test
    void aHandlerOf1192SeesTheOldPlaceToo() throws Exception {
        var chat = chat();
        int y = org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.chatPosY(chat);
        assertEquals(240 - 48, y);
        org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.setChatPosY(chat, y);
        assertEquals(240 - 40, chat.getPosY());
    }
}
