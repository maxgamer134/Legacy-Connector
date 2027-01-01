package legacyconnector.v1_7_10.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient;
import legacyconnector.v1_7_10.net.minecraftforge.client.GuiIngameForge;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ArrayListDeque;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** The old chat window, book screen, title menu hook and HUD size. */
class ChatAndMenus1710Test {
    private static final class Menu extends GuiMainMenu {
        List<String> drawn;

        @Override
        public void drawString(FontRenderer font, String text, int x, int y, int color) {
            if (drawn == null) drawn = new ArrayList<>();
            drawn.add(text);
        }
    }

    private RunningGame game;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws ReflectiveOperationException {
        game = new RunningGame();
    }

    @AfterEach
    void stop() throws ReflectiveOperationException {
        game.close();
    }

    private ChatComponent chat() throws ReflectiveOperationException {
        Gui gui = Allocated.of(Gui.class);
        ChatComponent chat = Allocated.of(ChatComponent.class);
        Allocated.set(chat, ChatComponent.class, "allMessages", new ArrayList<GuiMessage>());
        Allocated.set(chat, ChatComponent.class, "trimmedMessages", new ArrayList<GuiMessage.Line>());
        Allocated.set(chat, ChatComponent.class, "recentChat", new ArrayListDeque<String>(100));
        Allocated.set(gui, Gui.class, "chat", chat);
        Allocated.set(game.minecraft, net.minecraft.client.Minecraft.class, "gui", gui);
        return chat;
    }

    @Test
    void aLineKeepsItsIdAndItsTick() {
        var line = new ChatLine(5, new ChatComponentText("a"), 7);
        assertEquals(5, line.getUpdatedCounter());
        assertEquals(7, line.getChatLineID());
    }

    /** The old list held the lines with the ids they were printed with. */
    @Test
    void theListOfLinesShowsTheIdALineWasPrintedWith() throws Exception {
        chat().allMessages.add(new GuiMessage(3, Component.literal("with id"), GuiNewChat.mcc$signature(5), GuiMessageTag.system()));
        var lines = GuiNewChat.mcc$get$chatLines(null);
        assertEquals(1, lines.size());
        assertEquals(5, lines.get(0).getChatLineID());
        assertEquals(3, lines.get(0).getUpdatedCounter());
        assertEquals("with id", lines.get(0).getChatComponent().getUnformattedText());
    }

    @Test
    void aSentLineTwiceInARowIsKeptOnce() throws Exception {
        chat();
        var window = new GuiNewChat();
        window.addToSentMessages("a");
        window.addToSentMessages("a");
        window.addToSentMessages("b");
        assertEquals(List.of("a", "b"), new ArrayList<Object>(window.getSentMessages()));
    }

    private static Object read(Object of, String name) throws ReflectiveOperationException {
        var f = GuiScreenBook.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    /** The screen works on a copy of the stack's pages and opens on the first one. */
    @Test
    void aBookScreenOpensOnACopyOfThePages() throws Exception {
        ItemStack book = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.PAPER));
        var pages = new NBTTagList();
        pages.appendTag(new NBTTagString("one"));
        pages.appendTag(new NBTTagString("two"));
        pages.appendTag(new NBTTagString("three"));
        book.setTagInfo("pages", pages);
        var screen = new GuiScreenBook(null, book, false);
        assertEquals(3, read(screen, "bookTotalPages"));
        assertEquals(0, read(screen, "currPage"));
        assertNotSame(pages, read(screen, "bookPages"));
        assertEquals(3, ((NBTTagList) read(screen, "bookPages")).tagCount());
    }

    /** A book and quill with no tag has one empty page. */
    @Test
    void anEmptyBookAndQuillHasOnePage() throws Exception {
        var screen = new GuiScreenBook(null, ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.WRITABLE_BOOK)), true);
        assertEquals(1, read(screen, "bookTotalPages"));
        assertEquals(1, ((NBTTagList) read(screen, "bookPages")).tagCount());
    }

    /** The old hook drew update notices only; the title screen drew its version lines itself. */
    @Test
    void theTitleMenuHookDrawsNoVersionLines() throws Exception {
        Menu menu = Allocated.of(Menu.class);
        ForgeHooksClient.renderMainMenu(menu, Allocated.of(FontRenderer.class), 320, 240);
        assertEquals(null, menu.drawn);
    }

    @Test
    void theHudAnswersTheSizeItLastDrewWith() throws Exception {
        GuiIngameForge hud = Allocated.of(GuiIngameForge.class);
        ScaledResolution size = Allocated.of(ScaledResolution.class);
        Allocated.set(hud, GuiIngameForge.class, "res", size);
        assertSame(size, hud.getResolution());
    }
}
