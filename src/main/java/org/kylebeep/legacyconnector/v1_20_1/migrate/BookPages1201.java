package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;

/**
 * {@code ServerGamePacketListenerImpl.updateBookPages}: until 1.20.4 the server wrote a book's pages into the stack's tag with it, and a mod whose own
 * paper is written like a book calls it for that item. 1.21.1 fills the vanilla books' components in its place; the mod's item reads its tag.
 */
public final class BookPages1201 {
    private BookPages1201() {}

    public static void updateBookPages(ServerGamePacketListenerImpl connection, List<FilteredText> pages, UnaryOperator<String> text, ItemStack stack) {
        CompoundTag written = tags(pages, text, connection.player.isTextFilteringEnabled());
        for (String key : List.copyOf(written.keySet())) ItemStackNbt.addTagElement(stack, key, written.get(key));
    }

    /** {@code pages}, and {@code filtered_pages} by page number where a page has a filtered text of its own. */
    static CompoundTag tags(List<FilteredText> pages, UnaryOperator<String> text, boolean filteredOnly) {
        ListTag list = new ListTag();
        CompoundTag filtered = new CompoundTag(), out = new CompoundTag();
        for (int i = 0; i < pages.size(); i++) {
            FilteredText page = pages.get(i);
            list.add(StringTag.valueOf(text.apply(filteredOnly ? page.filteredOrEmpty() : page.raw())));
            if (!filteredOnly && page.isFiltered()) filtered.putString(String.valueOf(i), text.apply(page.filteredOrEmpty()));
        }
        if (!filtered.isEmpty()) out.put("filtered_pages", filtered);
        out.put("pages", list);
        return out;
    }
}
