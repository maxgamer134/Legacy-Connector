package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

/** {@code ChatComponent.trimmedMessages} of 1.16-1.18 read by a mod: a live list of {@code GuiMessage}s over 1.19's chat lines. */
class ChatHud1182Test {
    private static GuiMessage.Line line(int time, String text) {
        FormattedCharSequence seq = FormattedCharSequence.composite(
                FormattedCharSequence.forward(text, Style.EMPTY), FormattedCharSequence.forward("!", Style.EMPTY.applyFormat(ChatFormatting.RED)));
        return new GuiMessage.Line(time, seq, null, true);
    }

    @Test
    void theViewStandsForTheLinesAndGetMessageAnswersTheLinesText() {
        List<GuiMessage.Line> lines = new ArrayList<>(List.of(line(10, "hello"), line(20, "world")));
        List<GuiMessage> view = ChatHud1182.view(lines);

        assertEquals(2, view.size());
        GuiMessage first = view.get(0);
        assertSame(first, view.get(0));
        assertEquals(10, first.addedTime());
        assertEquals("hello!", first.content().getString());
        assertSame(lines.get(0).content(), ChatHud1182.getMessage(first));
        assertTrue(first.content().getSiblings().get(1).getStyle().getColor() != null);

        // a line added to the chat shows in the view; removing through the view removes the line
        lines.add(0, line(30, "new"));
        assertEquals(30, view.get(0).addedTime());
        assertEquals(30, view.remove(0).addedTime());
        assertEquals(2, lines.size());
        assertEquals(20, view.get(1).addedTime());
    }
}
