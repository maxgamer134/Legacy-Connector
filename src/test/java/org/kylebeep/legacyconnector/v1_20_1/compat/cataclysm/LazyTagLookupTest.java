package org.kylebeep.legacyconnector.v1_20_1.compat.cataclysm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The lazily looked up tag of a 1.20.1 add-on: a tag nothing is in is empty, as Forge's tag manager answered it. */
class LazyTagLookupTest {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
    }

    @Test
    void aTagWithoutEntriesIsEmptyAndLookedUpOnce() {
        TagKey<Item> key = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("testmod", "nothing_is_in_here"));
        LazyTagLookup<Item> lookup = LazyTagLookup.create(ForgeRegistries.ITEMS, key);
        assertEquals(key, lookup.key());
        assertTrue(lookup.isEmpty());
        assertFalse(lookup.contains(Items.STICK));
        assertSame(lookup.tag(), lookup.tag());
    }
}
