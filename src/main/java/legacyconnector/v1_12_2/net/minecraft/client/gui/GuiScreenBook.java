package legacyconnector.v1_12_2.net.minecraft.client.gui;

import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.ItemWrittenBook;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_12_2.net.minecraft.util.ChatAllowedCharacters;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import legacyconnector.v1_12_2.net.minecraft.util.text.event.ClickEvent;
import legacyconnector.v1_12_2.org.lwjgl.input.Keyboard;

/**
 * The book screen for a written or writable book. Displaying it shows the modern book screen for the stack: the reading screen, or the
 * editing screen for a writable book in the player's hand when {@code isUnsigned}. A mod's subclass, or this class with a mod's mixin in it,
 * is shown as the legacy screen it is, so 1.12.2's own book runs under it: pages, typing, signing, links and the page buttons.
 */
public class GuiScreenBook extends GuiScreen {
    private static final ResourceLocation BOOK_GUI_TEXTURES = new ResourceLocation("textures/gui/book.png");
    /** The book's window, and the text column in it. */
    private static final int BOOK_SIZE = 192;
    private static final int TEXT_LEFT = 36;
    private static final int TEXT_TOP = 34;
    private static final int TEXT_WIDTH = 116;
    private static final int TEXT_HEIGHT = 128;

    private final EntityPlayer editingPlayer;
    private final ItemStack book;
    private final boolean bookIsUnsigned;
    private boolean bookIsModified;
    private boolean bookGettingSigned;
    private int updateCount;
    private int bookTotalPages = 1;
    private int currPage;
    private NBTTagList bookPages;
    private String bookTitle = "";
    private List<ITextComponent> cachedComponents;
    private int cachedPage = -1;
    private NextPageButton buttonNextPage;
    private NextPageButton buttonPreviousPage;
    private GuiButton buttonDone;
    private GuiButton buttonSign;
    private GuiButton buttonFinalize;
    private GuiButton buttonCancel;

    public GuiScreenBook(EntityPlayer player, ItemStack bookIn, boolean isUnsigned) {
        this.editingPlayer = player;
        this.book = bookIn;
        this.bookIsUnsigned = isUnsigned;
        if (bookIn != null && bookIn.hasTagCompound()) {
            bookPages = bookIn.getTagCompound().getTagList("pages", 8).copy();
        } else if (isUnsigned) {
            bookPages = new NBTTagList();
        }
        if (bookPages != null) {
            if (bookPages.tagCount() < 1) bookPages.appendTag(new NBTTagString(""));
            bookTotalPages = bookPages.tagCount();
        }
    }

    /** The modern book screen this one stands for (null when there is no book to show). */
    public net.minecraft.client.gui.screens.Screen mcc$modern() {
        var stack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(book);
        if (stack.isEmpty()) return null;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (bookIsUnsigned && player != null && stack.is(net.minecraft.world.item.Items.WRITABLE_BOOK)) {
            // the book the mod gave; it is written back to the hand that holds it, else to the first one with a book and quill
            net.minecraft.world.InteractionHand into = null;
            for (var hand : net.minecraft.world.InteractionHand.values()) {
                var held = player.getItemInHand(hand);
                if (held == stack || into == null && held.is(net.minecraft.world.item.Items.WRITABLE_BOOK)) into = hand;
            }
            if (into != null) return new net.minecraft.client.gui.screens.inventory.BookEditScreen(player, stack, into);
        }
        var access = net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(stack);
        return access == null ? null : new net.minecraft.client.gui.screens.inventory.BookViewScreen(access);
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
            buttonSign = addButton(new GuiButton(3, middle - 100, 196, 98, 20, I18n.format("book.signButton")));
            buttonDone = addButton(new GuiButton(0, middle + 2, 196, 98, 20, I18n.format("gui.done")));
            buttonFinalize = addButton(new GuiButton(5, middle - 100, 196, 98, 20, I18n.format("book.finalizeButton")));
            buttonCancel = addButton(new GuiButton(4, middle + 2, 196, 98, 20, I18n.format("gui.cancel")));
        } else {
            buttonDone = addButton(new GuiButton(0, middle - 100, 196, 200, 20, I18n.format("gui.done")));
        }
        int left = bookLeft();
        buttonNextPage = addButton(new NextPageButton(1, left + 120, 156, true));
        buttonPreviousPage = addButton(new NextPageButton(2, left + 38, 156, false));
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
     * The edited pages go to the held stack and to the server. 1.12.2 sent the whole stack on the channel MC|BEdit or MC|BSign; the modern
     * server takes pages and title in a packet of its own and writes the author itself, so that packet is sent.
     */
    private void sendBookToServer(boolean publish) throws IOException {
        if (!bookIsUnsigned || !bookIsModified || bookPages == null) return;
        for (int last = bookPages.tagCount() - 1; last > 0 && bookPages.getStringTagAt(last).isEmpty(); last--) bookPages.removeTag(last);
        List<String> pages = new ArrayList<>();
        for (int i = 0; i < bookPages.tagCount(); i++) pages.add(bookPages.getStringTagAt(i));
        String title = bookTitle.trim();
        if (book != null) {
            book.setTagInfo("pages", bookPages);
            if (publish) {
                book.setTagInfo("author", new NBTTagString(editingPlayer.getName()));
                book.setTagInfo("title", new NBTTagString(title));
            }
        }
        var game = net.minecraft.client.Minecraft.getInstance();
        if (game.player == null || game.getConnection() == null) return;
        boolean offHand = !game.player.getMainHandItem().is(net.minecraft.world.item.Items.WRITABLE_BOOK)
                && game.player.getOffhandItem().is(net.minecraft.world.item.Items.WRITABLE_BOOK);
        int slot = offHand ? net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND : game.player.getInventory().selected;
        game.getConnection().send(new net.minecraft.network.protocol.game.ServerboundEditBookPacket(slot, pages,
                publish ? java.util.Optional.of(title) : java.util.Optional.empty()));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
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
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        super.keyTyped(typedChar, keyCode);
        if (!bookIsUnsigned) return;
        if (bookGettingSigned) keyTypedInTitle(typedChar, keyCode);
        else keyTypedInBook(typedChar, keyCode);
    }

    private void keyTypedInBook(char typedChar, int keyCode) {
        if (isKeyComboCtrlV(keyCode)) {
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

    private void keyTypedInTitle(char typedChar, int keyCode) throws IOException {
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
        bookPages.set(currPage, new NBTTagString(text));
        bookIsModified = true;
    }

    /** Adds the text when the page still fits the book with it (its lines, and under 256 characters). */
    private void pageInsertIntoCurrent(String text) {
        String page = pageGetCurrent() + text;
        if (page.length() < 256 && fontRenderer.getWordWrappedHeight(page + TextFormatting.BLACK + "_", 118) <= TEXT_HEIGHT) pageSetCurrent(page);
    }

    private String caret() {
        return (updateCount / 6 % 2 == 0 ? TextFormatting.BLACK : TextFormatting.GRAY) + "_";
    }

    private void drawCentred(String colour, String text, int y) {
        fontRenderer.drawString(colour + text, bookLeft() + TEXT_LEFT + (TEXT_WIDTH - fontRenderer.getStringWidth(text)) / 2, y, 0);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(BOOK_GUI_TEXTURES);
        int left = bookLeft();
        drawTexturedModalRect(left, 2, 0, 0, BOOK_SIZE, BOOK_SIZE);
        if (bookGettingSigned) {
            drawCentred("", I18n.format("book.editTitle"), 34);
            drawCentred("", bookIsUnsigned ? bookTitle + caret() : bookTitle, 50);
            drawCentred(TextFormatting.DARK_GRAY.toString(), I18n.format("book.byAuthor", editingPlayer.getName()), 60);
            fontRenderer.drawSplitString(I18n.format("book.finalizeWarning"), left + TEXT_LEFT, 82, TEXT_WIDTH, 0);
        } else {
            String page = pageGetCurrent();
            if (bookIsUnsigned) {
                page += fontRenderer.getBidiFlag() ? "_" : caret();
            } else if (cachedPage != currPage) {
                cachedComponents = pageComponents(page);
                cachedPage = currPage;
            }
            String indicator = I18n.format("book.pageIndicator", currPage + 1, bookTotalPages);
            fontRenderer.drawString(indicator, left + BOOK_SIZE - 44 - fontRenderer.getStringWidth(indicator), 18, 0);
            if (cachedComponents == null) {
                fontRenderer.drawSplitString(page, left + TEXT_LEFT, TEXT_TOP, TEXT_WIDTH, 0);
            } else {
                int lines = shownLines();
                for (int i = 0; i < lines; i++) {
                    fontRenderer.drawString(cachedComponents.get(i).getUnformattedText(), left + TEXT_LEFT, TEXT_TOP + i * fontRenderer.FONT_HEIGHT, 0);
                }
                ITextComponent hovered = getClickedComponentAt(mouseX, mouseY);
                if (hovered != null) handleComponentHover(hovered, mouseX, mouseY);
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /** The lines of a written page (its JSON text wrapped); null when it is no JSON, which is then drawn as it is. */
    private List<ITextComponent> pageComponents(String page) {
        if (book == null || !ItemWrittenBook.validBookTagContents(book.getTagCompound())) {
            List<ITextComponent> invalid = new ArrayList<>();
            invalid.add(new TextComponentString(TextFormatting.DARK_RED + "* Invalid book tag *"));
            return invalid;
        }
        try {
            ITextComponent text = ITextComponent.Serializer.jsonToComponent(page);
            return text == null ? null : GuiUtilRenderComponents.splitText(text, TEXT_WIDTH, fontRenderer, true, true);
        } catch (JsonParseException e) {
            return null;
        }
    }

    private int shownLines() {
        return Math.min(TEXT_HEIGHT / fontRenderer.FONT_HEIGHT, cachedComponents.size());
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        if (mouseButton == 0) {
            ITextComponent clicked = getClickedComponentAt(mouseX, mouseY);
            if (clicked != null && handleComponentClick(clicked)) return;
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public boolean handleComponentClick(ITextComponent component) {
        ClickEvent click = component.getStyle().getClickEvent();
        if (click == null) return false;
        if (click.getAction() == ClickEvent.Action.CHANGE_PAGE) {
            int page;
            try {
                page = Integer.parseInt(click.getValue()) - 1;
            } catch (NumberFormatException e) {
                return false;
            }
            if (page < 0 || page >= bookTotalPages || page == currPage) return false;
            currPage = page;
            updateButtons();
            return true;
        }
        boolean handled = super.handleComponentClick(component);
        if (handled && click.getAction() == ClickEvent.Action.RUN_COMMAND) mc.displayGuiScreen(null);
        return handled;
    }

    /** The text part of a written page under the mouse, or null. */
    public ITextComponent getClickedComponentAt(int mouseX, int mouseY) {
        if (cachedComponents == null) return null;
        int x = mouseX - bookLeft() - TEXT_LEFT;
        int y = mouseY - TEXT_TOP;
        int lines = shownLines();
        int lineHeight = fontRenderer.FONT_HEIGHT;
        if (x < 0 || y < 0 || x > TEXT_WIDTH || y >= lineHeight * lines + lines) return null;
        int line = y / lineHeight;
        if (line >= cachedComponents.size()) return null;
        int right = 0;
        for (ITextComponent part : cachedComponents.get(line)) {
            if (!(part instanceof TextComponentString text)) continue;
            right += fontRenderer.getStringWidth(text.getText());
            if (right > x) return part;
        }
        return null;
    }

    /** 1.12.2's book left this alone, so it stops a single player game as every screen does. */
    @Override
    public boolean doesGuiPauseGame() {
        return super.doesGuiPauseGame();
    }

    /** The arrows that turn the pages, from the book's own texture. */
    static class NextPageButton extends GuiButton {
        private final boolean isForward;

        public NextPageButton(int buttonId, int x, int y, boolean isForwardIn) {
            super(buttonId, x, y, 23, 13, "");
            this.isForward = isForwardIn;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            if (!visible) return;
            boolean under = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager().bindTexture(BOOK_GUI_TEXTURES);
            drawTexturedModalRect(x, y, under ? 23 : 0, isForward ? BOOK_SIZE : BOOK_SIZE + 13, 23, 13);
        }
    }
}
