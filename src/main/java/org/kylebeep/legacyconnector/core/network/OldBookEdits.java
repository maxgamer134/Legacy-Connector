package org.kylebeep.legacyconnector.core.network;

import java.util.List;
import java.util.Optional;
import net.minecraft.network.protocol.game.ServerboundEditBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * The old game's {@code MC|BEdit} and {@code MC|BSign}: a book screen (a mod's own too) sent the whole edited stack. The server took the pages, and the title
 * when it was signed, for the book and quill in the player's main hand and wrote the author itself. The modern server does the same for its own packet.
 */
public final class OldBookEdits {
    /** A signed page is saved as JSON text of limited length, where one character takes up to six. */
    static final int SIGNED_PAGE_LENGTH = (WrittenBookContent.PAGE_LENGTH - 2) / 6;

    private OldBookEdits() {}

    /** Find the exact book being edited, not merely another writable book with the same contents. */
    public static InteractionHand handOf(Inventory inventory, ItemStack book) {
        if (!book.is(Items.WRITABLE_BOOK)) return null;
        if (inventory.getItem(inventory.selected) == book) return InteractionHand.MAIN_HAND;
        return inventory.getItem(Inventory.SLOT_OFFHAND) == book ? InteractionHand.OFF_HAND : null;
    }

    /** No packet is sent if the edited book is no longer in either hand. */
    public static ServerboundEditBookPacket heldPacket(Inventory inventory, ItemStack book, List<String> pages, String title) {
        var hand = handOf(inventory, book);
        if (hand == null) return null;
        return packet(hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : inventory.selected, pages, title);
    }

    /** The modern form of an edit; {@code title} is null when the book is not signed. */
    public static ServerboundEditBookPacket packet(int slot, List<String> pages, String title) {
        // a longer page could not be saved, and the player's file with it (the old screens wrote up to 256 characters)
        int longest = title == null ? WritableBookContent.PAGE_EDIT_LENGTH : SIGNED_PAGE_LENGTH;
        List<String> kept = pages.stream().limit(WritableBookContent.MAX_PAGES).map(page -> page.length() > longest ? page.substring(0, longest) : page).toList();
        return new ServerboundEditBookPacket(slot, kept, Optional.ofNullable(title));
    }

    /** On the server; an edit that is null (not a valid one) is ignored. */
    public static void accept(ServerPlayer player, ServerboundEditBookPacket edit) {
        if (player != null && player.connection != null && edit != null) player.connection.handleEditBook(edit);
    }
}
