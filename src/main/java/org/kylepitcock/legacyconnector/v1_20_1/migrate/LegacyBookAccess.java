package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/**
 * Stand-in interface for Minecraft 1.20.1's {@code BookViewScreen.BookAccess}, which became a {@code final record} in 1.21.1.
 * Mod classes implementing {@code BookAccess} (such as Iron's Spells 'n Spellbooks' {@code IronBookAccess}) implement this interface
 * and are converted to 1.21.1's {@link BookViewScreen.BookAccess} when passed to {@link BookViewScreen}.
 */
public interface LegacyBookAccess {
    LegacyBookAccess EMPTY = wrap(BookViewScreen.EMPTY_ACCESS);

    int getPageCount();

    FormattedText getPageRaw(int index);

    default FormattedText getPage(int index) {
        return index >= 0 && index < this.getPageCount() ? this.getPageRaw(index) : FormattedText.EMPTY;
    }

    /** {@code BookViewScreen.EMPTY_ACCESS} (read through {@code mc-fields.tsv}). */
    static LegacyBookAccess empty() {
        return EMPTY;
    }

    /** {@code BookViewScreen.BookAccess.fromItem(stack)} and {@code new WrittenBookAccess(stack)} / {@code new WritableBookAccess(stack)}. */
    static LegacyBookAccess fromItem(ItemStack stack) {
        BookViewScreen.BookAccess modern = BookViewScreen.BookAccess.fromItem(stack);
        return modern == null ? EMPTY : wrap(modern);
    }

    /** Wraps a modern 1.21.1 {@link BookViewScreen.BookAccess} as a {@link LegacyBookAccess}. */
    static LegacyBookAccess wrap(BookViewScreen.BookAccess modern) {
        if (modern == null) return EMPTY;
        return new Wrapped(modern);
    }

    /** Converts a {@link LegacyBookAccess} (or already-modern {@link BookViewScreen.BookAccess}) to 1.21.1's record. */
    static BookViewScreen.BookAccess toModern(LegacyBookAccess access) {
        if (access == null) return BookViewScreen.EMPTY_ACCESS;
        if (access instanceof Wrapped w) return w.modern;
        int count = Math.max(0, access.getPageCount());
        List<Component> pages = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            pages.add(toComponent(access.getPageRaw(i)));
        }
        return new BookViewScreen.BookAccess(pages);
    }

    private static Component toComponent(FormattedText text) {
        if (text == null) return Component.empty();
        if (text instanceof Component c) return c;
        MutableComponent out = Component.empty();
        text.visit((style, part) -> {
            if (!part.isEmpty()) out.append(Component.literal(part).withStyle(style));
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    final class Wrapped implements LegacyBookAccess {
        final BookViewScreen.BookAccess modern;

        Wrapped(BookViewScreen.BookAccess modern) {
            this.modern = modern;
        }

        @Override
        public int getPageCount() {
            return modern.getPageCount();
        }

        @Override
        public FormattedText getPageRaw(int index) {
            return index >= 0 && index < modern.pages().size() ? modern.pages().get(index) : FormattedText.EMPTY;
        }

        @Override
        public FormattedText getPage(int index) {
            return modern.getPage(index);
        }
    }
}
