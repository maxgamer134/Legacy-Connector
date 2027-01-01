package legacyconnector.v1_7_10.net.minecraft.client.gui;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.resources.I18n;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_7_10.net.minecraft.util.ChatAllowedCharacters;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting;
import legacyconnector.v1_7_10.org.lwjgl.input.Keyboard;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import org.kylebeep.legacyconnector.core.network.OldBookEdits;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/**
 * 1.7.10's book screen over a book stack ({@code pages}, {@code title}, {@code author} in its tag; {@code isUnsigned} for one that is written in): pages,
 * typing, signing and the page buttons. The game's own books are shown in the modern screens instead (see {@link #mcc$modern}). A tag without pages gets
 * an empty first page; 1.7.10 showed one that took no text.
 */
public class GuiScreenBook extends GuiScreen {
    private static final ResourceLocation bookGuiTextures = new ResourceLocation("textures/gui/book.png");
    /** The book's window, and the text column in it. */
    private static final int BOOK_SIZE = 192;
    private static final int TEXT_LEFT = 36;
    private static final int TEXT_TOP = 34;
    private static final int TEXT_WIDTH = 116;

    private final EntityPlayer editingPlayer;
    private final ItemStack bookObj;
    private final boolean bookIsUnsigned;
    private boolean bookIsModified;
    private boolean bookGettingSigned;
    private int updateCount;
    private int bookTotalPages = 1;
    private int currPage;
    private NBTTagList bookPages;
    private String bookTitle = "";
    private NextPageButton buttonNextPage;
    private NextPageButton buttonPreviousPage;
    private GuiButton buttonDone;
    private GuiButton buttonSign;
    private GuiButton buttonFinalize;
    private GuiButton buttonCancel;

    public GuiScreenBook(EntityPlayer player, ItemStack bookIn, boolean isUnsigned) {
        this.editingPlayer = player;
        this.bookObj = bookIn;
        this.bookIsUnsigned = isUnsigned;
        if (bookIn != null && bookIn.hasTagCompound()) {
            bookPages = (NBTTagList) bookIn.getTagCompound().getTagList("pages", 8).copy();
        } else if (isUnsigned) {
            bookPages = new NBTTagList();
        }
        if (bookPages != null) {
            if (bookPages.tagCount() < 1) bookPages.appendTag(new NBTTagString(""));
            bookTotalPages = bookPages.tagCount();
        }
    }

    /**
     * The modern screen for the game's own books: the editing screen for the book and quill in the player's hand, the reading screen for a book that is only
     * read. Null for another item that is written in: this screen itself is shown and changes the stack, as in 1.7.10.
     */
    public net.minecraft.client.gui.screens.Screen mcc$modern() {
        return ModernBook.screen(bookObj, bookPages, bookIsUnsigned);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ++updateCount;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        Keyboard.enableRepeatEvents(true);
        int middle = width / 2;
        if (bookIsUnsigned) {
            buttonList.add(buttonSign = new GuiButton(3, middle - 100, 196, 98, 20, I18n.format("book.signButton")));
            buttonList.add(buttonDone = new GuiButton(0, middle + 2, 196, 98, 20, I18n.format("gui.done")));
            buttonList.add(buttonFinalize = new GuiButton(5, middle - 100, 196, 98, 20, I18n.format("book.finalizeButton")));
            buttonList.add(buttonCancel = new GuiButton(4, middle + 2, 196, 98, 20, I18n.format("gui.cancel")));
        } else {
            buttonList.add(buttonDone = new GuiButton(0, middle - 100, 196, 200, 20, I18n.format("gui.done")));
        }
        int left = bookLeft();
        buttonList.add(buttonNextPage = new NextPageButton(1, left + 120, 156, true));
        buttonList.add(buttonPreviousPage = new NextPageButton(2, left + 38, 156, false));
        updateButtons();
    }

    private int bookLeft() {
        return (width - BOOK_SIZE) / 2;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private void updateButtons() {
        boolean reading = !bookGettingSigned;
        buttonNextPage.visible = reading && (bookIsUnsigned || currPage < bookTotalPages - 1);
        buttonPreviousPage.visible = reading && currPage > 0;
        buttonDone.visible = reading || !bookIsUnsigned;
        if (!bookIsUnsigned) return;
        buttonSign.visible = reading;
        buttonCancel.visible = bookGettingSigned;
        buttonFinalize.visible = bookGettingSigned;
        buttonFinalize.enabled = !bookTitle.trim().isEmpty();
    }

    /**
     * The edited pages go into the stack and to the server. 1.7.10 sent the whole stack on the channel MC|BEdit or MC|BSign, and its server took it for the
     * book and quill in the main hand only; the modern packet can target either hand.
     */
    private void sendBookToServer(boolean publish) {
        if (!bookIsUnsigned || !bookIsModified || bookPages == null) return;
        while (bookPages.tagCount() > 1 && bookPages.getStringTagAt(bookPages.tagCount() - 1).isEmpty()) bookPages.removeTag(bookPages.tagCount() - 1);
        List<String> pages = new ArrayList<>();
        for (int i = 0; i < bookPages.tagCount(); i++) pages.add(bookPages.getStringTagAt(i));
        String title = bookTitle.trim();
        // Resolve the slot before signing replaces the stack behind the legacy wrapper.
        var edit = ModernBook.editPacket(bookObj, pages, publish ? title : null);
        bookObj.setTagInfo("pages", bookPages);
        if (publish) {
            bookObj.setTagInfo("author", new NBTTagString(editingPlayer.getCommandSenderName()));
            bookObj.setTagInfo("title", new NBTTagString(title));
            bookObj.setItem(Items.written_book);
        }
        if (edit != null) ModernBook.send(edit);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (!button.enabled) return;
        switch (button.id) {
            case 0 -> {
                mc.displayGuiScreen(null);
                sendBookToServer(false);
            }
            case 1 -> {
                if (currPage >= bookTotalPages - 1 && bookIsUnsigned) addNewPage();
                if (currPage < bookTotalPages - 1) ++currPage;
            }
            case 2 -> {
                if (currPage > 0) --currPage;
            }
            case 3 -> {
                if (bookIsUnsigned) bookGettingSigned = true;
            }
            case 4 -> bookGettingSigned = false;
            case 5 -> {
                if (bookGettingSigned) {
                    sendBookToServer(true);
                    mc.displayGuiScreen(null);
                }
            }
            default -> { }
        }
        updateButtons();
    }

    private void addNewPage() {
        if (bookPages == null || bookPages.tagCount() >= 50) return;
        bookPages.appendTag(new NBTTagString(""));
        ++bookTotalPages;
        bookIsModified = true;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        super.keyTyped(typedChar, keyCode);
        if (!bookIsUnsigned) return;
        if (bookGettingSigned) keyTypedInTitle(typedChar, keyCode);
        else keyTypedInBook(typedChar, keyCode);
    }

    private void keyTypedInBook(char typedChar, int keyCode) {
        if (typedChar == 22 || isCtrlKeyDown() && keyCode == 47) { // Ctrl+V
            pageInsertIntoCurrent(getClipboardString());
        } else if (keyCode == 14) { // backspace
            String page = pageGetCurrent();
            if (!page.isEmpty()) pageSetCurrent(page.substring(0, page.length() - 1));
        } else if (keyCode == 28 || keyCode == 156) { // the enter keys
            pageInsertIntoCurrent("\n");
        } else if (ChatAllowedCharacters.isAllowedCharacter(typedChar)) {
            pageInsertIntoCurrent(Character.toString(typedChar));
        }
    }

    private void keyTypedInTitle(char typedChar, int keyCode) {
        if (keyCode == 14) {
            if (bookTitle.isEmpty()) return;
            bookTitle = bookTitle.substring(0, bookTitle.length() - 1);
            updateButtons();
        } else if (keyCode == 28 || keyCode == 156) {
            if (bookTitle.isEmpty()) return;
            sendBookToServer(true);
            mc.displayGuiScreen(null);
        } else if (bookTitle.length() < 16 && ChatAllowedCharacters.isAllowedCharacter(typedChar)) {
            bookTitle += typedChar;
            updateButtons();
            bookIsModified = true;
        }
    }

    private boolean onPage() {
        return bookPages != null && currPage >= 0 && currPage < bookPages.tagCount();
    }

    private String pageGetCurrent() {
        return onPage() ? bookPages.getStringTagAt(currPage) : "";
    }

    private void pageSetCurrent(String text) {
        if (!onPage()) return;
        bookPages.setTag(currPage, new NBTTagString(text));
        bookIsModified = true;
    }

    /** Adds the text when the page still fits the book with it (its lines, and under 256 characters). */
    private void pageInsertIntoCurrent(String text) {
        String page = pageGetCurrent() + text;
        if (page.length() < 256 && fontRendererObj.splitStringWidth(page + EnumChatFormatting.BLACK + "_", 118) <= 118) pageSetCurrent(page);
    }

    private String caret() {
        return (updateCount / 6 % 2 == 0 ? EnumChatFormatting.BLACK : EnumChatFormatting.GRAY) + "_";
    }

    private void drawCentred(String colour, String text, int y) {
        fontRendererObj.drawString(colour + text, bookLeft() + TEXT_LEFT + (TEXT_WIDTH - fontRendererObj.getStringWidth(text)) / 2, y, 0);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(bookGuiTextures);
        int left = bookLeft();
        drawTexturedModalRect(left, 2, 0, 0, BOOK_SIZE, BOOK_SIZE);
        if (bookGettingSigned) {
            drawCentred("", I18n.format("book.editTitle"), 34);
            drawCentred("", bookIsUnsigned ? bookTitle + caret() : bookTitle, 50);
            drawCentred(EnumChatFormatting.DARK_GRAY.toString(), I18n.format("book.byAuthor", editingPlayer.getCommandSenderName()), 60);
            fontRendererObj.drawSplitString(I18n.format("book.finalizeWarning"), left + TEXT_LEFT, 82, TEXT_WIDTH, 0);
        } else {
            String page = pageGetCurrent();
            if (bookIsUnsigned) page += fontRendererObj.getBidiFlag() ? "_" : caret();
            String indicator = I18n.format("book.pageIndicator", currPage + 1, bookTotalPages);
            fontRendererObj.drawString(indicator, left + BOOK_SIZE - 44 - fontRendererObj.getStringWidth(indicator), 18, 0);
            fontRendererObj.drawSplitString(page, left + TEXT_LEFT, TEXT_TOP, TEXT_WIDTH, 0);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** The game's own client classes: mods name this screen on a dedicated server too, which has none of them. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    static final class ModernBook {
        private ModernBook() {}

        static net.minecraft.client.gui.screens.Screen screen(ItemStack stack, NBTTagList written, boolean unsigned) {
            if (unsigned) {
                var player = net.minecraft.client.Minecraft.getInstance().player;
                var book = ItemStack.mcc$toModern(stack);
                if (player == null) return null;
                var hand = OldBookEdits.handOf(player.getInventory(), book);
                return hand == null ? null : new net.minecraft.client.gui.screens.inventory.BookEditScreen(player, book, hand);
            }
            List<net.minecraft.network.chat.Component> pages = new ArrayList<>();
            if (written != null) {
                for (int i = 0; i < written.tagCount(); i++) pages.add(net.minecraft.network.chat.Component.literal(written.getStringTagAt(i)));
            }
            if (pages.isEmpty()) pages.add(net.minecraft.network.chat.Component.empty());
            return new net.minecraft.client.gui.screens.inventory.BookViewScreen(new net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess(pages));
        }

        static ServerboundEditBookPacket editPacket(ItemStack stack, List<String> pages, String title) {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            return player == null ? null : OldBookEdits.heldPacket(player.getInventory(), ItemStack.mcc$toModern(stack), pages, title);
        }

        static void send(ServerboundEditBookPacket edit) {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (connection != null) connection.send(edit);
        }
    }

    /** The arrows that turn the pages, from the book's own texture. */
    static class NextPageButton extends GuiButton {
        private final boolean field_146151_o;

        public NextPageButton(int buttonId, int x, int y, boolean forward) {
            super(buttonId, x, y, 23, 13, "");
            this.field_146151_o = forward;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY) {
            if (!visible) return;
            boolean under = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
            RenderContext.color(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager().bindTexture(bookGuiTextures);
            drawTexturedModalRect(xPosition, yPosition, under ? 23 : 0, field_146151_o ? BOOK_SIZE : BOOK_SIZE + 13, 23, 13);
        }
    }
}
