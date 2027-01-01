package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** 1.12.2's chat: the received lines (newest first) and the window's width for a setting of 0 to 1. */
class ChatFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
    }

    /** 1.12: floor(scale * 280 + 40). */
    @Test
    void theChatIsFortyToThreeHundredAndTwentyWide() {
        assertEquals(40, GuiNewChat.calculateChatboxWidth(0.0F));
        assertEquals(320, GuiNewChat.calculateChatboxWidth(1.0F));
        assertEquals(180, GuiNewChat.calculateChatboxWidth(0.5F));
        assertEquals(319, GuiNewChat.calculateChatboxWidth(0.999F));
    }

    /** A mod finds the line it printed with an id of its own, to take it away or to change it. */
    @Test
    void aLineKeepsTheIdItWasPrintedWith() throws Exception {
        var made = GuiNewChat.class.getDeclaredMethod("signature", int.class);
        made.setAccessible(true);
        assertEquals(5, GuiNewChat.idOf((net.minecraft.network.chat.MessageSignature) made.invoke(null, 5)));
        assertEquals(-7, GuiNewChat.idOf((net.minecraft.network.chat.MessageSignature) made.invoke(null, -7)));
        assertEquals(0, GuiNewChat.idOf(null));
        assertEquals(0, GuiNewChat.idOf(new net.minecraft.network.chat.MessageSignature(new byte[256])), "a player's line");
    }

    @Test
    void chatLinesAreTheReceivedMessagesWithTheirTicks() throws Exception {
        try (RunningGame game = new RunningGame()) {
            List<GuiMessage> messages = new ArrayList<>();
            messages.add(new GuiMessage(40, Component.literal("newest"), null, null));
            messages.add(new GuiMessage(7, Component.literal("older"), null, null));
            ChatComponent chat = Allocated.of(ChatComponent.class);
            Allocated.set(chat, ChatComponent.class, "allMessages", messages);
            var gui = Allocated.of(net.minecraft.client.gui.Gui.class);
            Allocated.set(gui, net.minecraft.client.gui.Gui.class, "chat", chat);
            Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gui", gui);

            List<ChatLine> lines = GuiNewChat.mcc$get$chatLines(null);
            assertEquals(2, lines.size());
            assertEquals("newest", lines.get(0).getChatComponent().getUnformattedText());
            assertEquals(40, lines.get(0).getUpdatedCounter());
            assertEquals("older", lines.get(1).getChatComponent().getUnformattedText());
            assertEquals(7, lines.get(1).getUpdatedCounter());
            assertSame(lines.get(0), lines.get(0));
        }
    }
}
