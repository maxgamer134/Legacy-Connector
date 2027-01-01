package legacyconnector.v1_7_10.net.minecraft.command;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.ChatStyle;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.util.ScreenShotHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** What command helpers, chat styles and screenshot names answer, as 1.7.10's CommandBase, ChatStyle and ScreenShotHelper. */
class CommandsAndText1710Test {
    @BeforeAll static void boot() {
        GameForTests.living();
    }

    private static final class Sender implements ICommandSender {
        final List<IChatComponent> told = new ArrayList<>();

        @Override public String getCommandSenderName() {
            return "Tester";
        }

        @Override public void addChatMessage(IChatComponent message) {
            told.add(message);
        }

        @Override public boolean canCommandSenderUseCommand(int level, String command) {
            return true;
        }

        @Override public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(0, 0, 0);
        }
    }

    private static void warnedInGray(Sender sender, Object registryName) {
        assertEquals(1, sender.told.size());
        var line = assertInstanceOf(ChatComponentTranslation.class, sender.told.get(0));
        assertEquals("commands.generic.deprecatedId", line.getKey());
        assertEquals(registryName, line.getFormatArgs()[0]);
        assertEquals(EnumChatFormatting.GRAY, line.getChatStyle().getColor());
    }

    /** A numeric id still worked, with a warning to whoever typed it. */
    @Test void aBlockGivenByNumberIsWarnedAbout() {
        var byName = new Sender();
        assertSame(Blocks.stone, CommandBase.getBlockByText(byName, "minecraft:stone"));
        assertTrue(byName.told.isEmpty());
        var byNumber = new Sender();
        assertSame(Blocks.stone, CommandBase.getBlockByText(byNumber, String.valueOf(Block.getIdFromBlock(Blocks.stone))));
        warnedInGray(byNumber, Block.blockRegistry.getNameForObject(Blocks.stone));
    }

    @Test void anItemGivenByNumberIsWarnedAbout() {
        var sender = new Sender();
        assertSame(Items.apple, CommandBase.getItemByText(sender, String.valueOf(Item.getIdFromItem(Items.apple))));
        warnedInGray(sender, Item.itemRegistry.getNameForObject(Items.apple));
        assertThrows(NumberInvalidException.class, () -> CommandBase.getItemByText(new Sender(), "no_such_item"));
    }

    /** The codes of a style come in a fixed order, colour first; an unset part is the parent's. */
    @Test void aStylesCodes() {
        var style = new ChatStyle().setColor(EnumChatFormatting.RED).setBold(true);
        assertEquals("\u00a7c\u00a7l", style.getFormattingCode());
        assertEquals("\u00a7c\u00a7l", new ChatStyle().setParentStyle(style).getFormattingCode());
        assertEquals("\u00a7k\u00a7m", new ChatStyle().setStrikethrough(true).setObfuscated(true).getFormattingCode());
        assertEquals("", new ChatStyle().getFormattingCode());
    }

    /** A second screenshot of the same second gets a number behind its date. */
    @Test void aTakenScreenshotNameIsNumbered(@TempDir Path folder) throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            File first = ScreenShotHelper.getTimestampedPNGFileForDirectory(folder.toFile());
            assertTrue(first.getName().matches("\\d{4}-\\d\\d-\\d\\d_\\d\\d\\.\\d\\d\\.\\d\\d(_\\d+)?\\.png"), first.getName());
            if (first.getName().contains("_2.png")) continue;
            Files.createFile(first.toPath());
            File next = ScreenShotHelper.getTimestampedPNGFileForDirectory(folder.toFile());
            assertNotEquals(first, next);
            String stamp = first.getName().substring(0, 19);
            if (next.getName().startsWith(stamp)) {
                assertEquals(stamp + "_2.png", next.getName());
                return;
            }
        }
        fail("no two names within one second in five attempts");
    }
}
