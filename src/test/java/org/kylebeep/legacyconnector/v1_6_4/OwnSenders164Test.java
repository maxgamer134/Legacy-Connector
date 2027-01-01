package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_6_4.net.minecraft.util.ChatMessageComponent;
import legacyconnector.v1_7_10.net.minecraft.command.CommandBase;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.BossStatus;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.IBossDisplayData;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Redirects164;

/** Senders, commands and bosses that have only the methods of 1.4.7 to 1.6.4, and the chat classes between them and the shim. */
class OwnSenders164Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** What 1.5.2's interface asked for, and the bridge's addChatMessage. */
    private static final class Sender implements ICommandSender {
        @Override
        public String getCommandSenderName() {
            return "Machine";
        }

        @Override
        public void addChatMessage(IChatComponent message) {}

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return true;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(1, 2, 3);
        }
    }

    private static final class Command extends CommandBase {
        @Override
        public String getCommandName() {
            return "machine";
        }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {}

        @Override
        public int compareTo(Object other) {
            return 0;
        }
    }

    private static class Boss implements IBossDisplayData {
        @Override
        public float getMaxHealth() {
            return 200;
        }

        @Override
        public float getHealth() {
            return 100;
        }

        @Override
        public IChatComponent getFormattedCommandSenderName() {
            return new ChatComponentText("Boss");
        }
    }

    private static final class ShieldedBoss extends Boss {
        @Override
        public float mcc$bossHealth() {
            return 50;
        }
    }

    @Test
    void whatOldSendersAndCommandsLackHasAnAnswer() {
        assertEquals("Machine", new Sender().getFormattedCommandSenderName().getUnformattedText());
        assertNull(new Sender().getEntityWorld(), "no server runs here");
        assertEquals("/machine", new Command().getCommandUsage(new Sender()));
    }

    @Test
    void theBarShowsTheBosssOwnNumber() {
        BossStatus.setBossStatus(new Boss(), false);
        assertEquals(0.5F, BossStatus.healthScale);
        BossStatus.setBossStatus(new ShieldedBoss(), false);
        assertEquals(0.25F, BossStatus.healthScale);
    }

    @Test
    void messagesAndTextsBecomeComponentsAndBack() {
        IChatComponent chat = (IChatComponent) Redirects164.messageToChat(ChatMessageComponent.createFromText("fell"));
        assertEquals("fell", chat.getUnformattedText());
        assertEquals("fell", ((ChatMessageComponent) Redirects164.chatToMessage(chat)).toString());
        assertEquals("fell", ((IChatComponent) Redirects164.textToChat("fell")).getUnformattedText());
        assertEquals("fell", Redirects164.chatToText(chat));
        IChatComponent red = new ChatComponentText("fell");
        red.getChatStyle().setColor(EnumChatFormatting.RED);
        assertEquals("\u00a7cfell\u00a7r", Redirects164.chatToText(red));
        assertNull(Redirects164.messageToChat(null));
        assertNull(Redirects164.chatToMessage(null));
        assertNull(Redirects164.textToChat(null));
        assertNull(Redirects164.chatToText(null));
    }
}
