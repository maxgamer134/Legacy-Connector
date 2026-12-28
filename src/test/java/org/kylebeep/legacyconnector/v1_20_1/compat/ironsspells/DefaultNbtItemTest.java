package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;

/** A 1.20.1 add-on's lore book: what it wrote into every new stack is in the item's components. */
class DefaultNbtItemTest {
    static final class Diary extends Item implements DefaultNbtItem {
        Diary() {
            super(new Item.Properties());
        }

        @Override
        public void setupItem(ItemStack stack) {
            ListTag pages = new ListTag();
            pages.add(StringTag.valueOf("{\"text\":\"first\"}"));
            pages.add(StringTag.valueOf("no json"));
            ItemStackNbt.addTagElement(stack, "pages", pages);
            ItemStackNbt.addTagElement(stack, "author", StringTag.valueOf("Somebody"));
            ItemStackNbt.addTagElement(stack, "title", StringTag.valueOf("Diary I"));
            ItemStackNbt.addTagElement(stack, "own", StringTag.valueOf("kept"));
        }
    }

    private static Diary item;

    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
        // an item asks the registry for its holder; the registry is closed after the start and closed again here
        var frozen = MappedRegistry.class.getDeclaredField("frozen");
        var holders = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        frozen.setAccessible(true);
        holders.setAccessible(true);
        boolean before = frozen.getBoolean(BuiltInRegistries.ITEM);
        Object kept = holders.get(BuiltInRegistries.ITEM);
        frozen.setBoolean(BuiltInRegistries.ITEM, false);
        holders.set(BuiltInRegistries.ITEM, new java.util.IdentityHashMap<>());
        try {
            item = new Diary();
        } finally {
            holders.set(BuiltInRegistries.ITEM, kept);
            frozen.setBoolean(BuiltInRegistries.ITEM, before);
        }
    }

    @Test
    void theBookIsAComponentAndTheRestStaysInTheTag() {
        var written = DefaultNbtItem.written(item);
        var book = written.getPatch(DataComponents.WRITTEN_BOOK_CONTENT).orElseThrow();
        assertEquals(List.of(Component.literal("first"), Component.literal("no json")), book.getPages(false));
        assertEquals("Diary I", book.title().raw());
        assertEquals("Somebody", book.author());
        CompoundTag rest = written.getPatch(DataComponents.CUSTOM_DATA).orElseThrow().copyTag();
        assertEquals(java.util.Set.of("own"), rest.keySet());
    }
}
