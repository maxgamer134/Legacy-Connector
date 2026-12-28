package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/**
 * Stands in for {@code IBackwardsCompatDefaultNbtItem} of 1.20.1, which the native build dropped: an item that writes its tag into every new stack (its
 * {@code ItemStackMixin} called {@link #setupItem} at the end of the stack's constructor). The native build made what its own items wrote there default
 * components, so an add-on's item is asked once and gets what it wrote as its default components: every new stack has it, from commands and loot too.
 *
 * <p>The add-ons' items of this kind are lore books. The native {@code ReadableLoreItem} reads the book component, 1.20.1's the tag's {@code pages}, {@code title}
 * and {@code author}: a list of pages becomes that component and leaves the tag.
 */
public interface DefaultNbtItem {
    void setupItem(ItemStack stack);

    static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        for (Item item : event.getAllItems().filter(DefaultNbtItem.class::isInstance).toList()) {
            DataComponentPatch written = written(item);
            if (!written.isEmpty()) event.modify(item, builder -> written.entrySet().forEach(e -> put(builder, e)));
        }
    }

    /** What the item writes into a new stack, as components. */
    static DataComponentPatch written(Item item) {
        ItemStack stack = new ItemStack(item);
        ((DefaultNbtItem) item).setupItem(stack);
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        if (tag.get("pages") instanceof ListTag pages && !stack.has(DataComponents.WRITTEN_BOOK_CONTENT)) {
            stack.set(DataComponents.WRITTEN_BOOK_CONTENT, book(tag, pages));
            for (String key : List.of("pages", "title", "author")) tag.remove(key);
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        }
        return stack.getComponentsPatch();
    }

    private static WrittenBookContent book(CompoundTag tag, ListTag pages) {
        List<Filterable<Component>> out = new ArrayList<>(pages.size());
        for (Tag page : pages) out.add(Filterable.passThrough(page(org.kylebeep.legacyconnector.core.OldNbt.string(page), RegistryAccess.EMPTY)));
        return new WrittenBookContent(Filterable.passThrough(tag.getStringOr("title", "")), tag.getStringOr("author", ""), 0, out, false);
    }

    /** 1.20.1's book screen showed a page that is no JSON as its text. */
    private static Component page(String json, HolderLookup.Provider provider) {
        try {
            Component page = Component.Serializer.fromJson(json, provider);
            if (page != null) return page;
        } catch (RuntimeException malformed) {
            // the text itself
        }
        return Component.literal(json);
    }

    @SuppressWarnings("unchecked")
    private static <T> void put(DataComponentPatch.Builder builder, Map.Entry<DataComponentType<?>, Optional<?>> e) {
        if (e.getValue().isPresent()) builder.set((DataComponentType<T>) e.getKey(), (T) e.getValue().get());
        else builder.remove(e.getKey());
    }
}
