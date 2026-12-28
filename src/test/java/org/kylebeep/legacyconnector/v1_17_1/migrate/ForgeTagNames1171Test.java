package org.kylebeep.legacyconnector.v1_17_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.Test;

/** A tag a 1.16/1.17 mod names by string under {@code forge:} is the {@code c:} tag the loader moved the data to. */
class ForgeTagNames1171Test {
    private static Identifier rl(String s) {
        return Identifier.parse(s);
    }

    @Test
    void boundForgeTagIsTheConvertedConventionTag() {
        assertEquals(rl("c:ingots/steel"), NamedTag1171.of(Registries.ITEM, rl("forge:ingots/steel")).getName());
        assertEquals(rl("c:stones"), NamedTag1171.of(Registries.ITEM, rl("forge:stone")).getName(), "renamed paths follow the loader's table");
        assertEquals(rl("mymod:gears"), NamedTag1171.of(Registries.ITEM, rl("mymod:gears")).getName());
    }

    @Test
    void lookupByForgeNameFindsTheConventionTag() {
        Tag1171<Item> stones = Tag1171.fromSet(Set.of());
        TagCollection1171<Item> tags = TagCollection1171.of(Map.of(rl("c:stones"), stones));
        assertSame(stones, tags.getTag(rl("forge:stone")));
        assertTrue(tags.hasTag(rl("forge:stone")));
        assertNull(tags.getTag(rl("forge:missing")));
        assertNull(tags.getTag(rl("mymod:stone")), "other namespaces are not redirected");
    }

    @Test
    void ownForgeNameStillWins() {
        Tag1171<Item> own = Tag1171.fromSet(Set.of());
        Tag1171<Item> c = Tag1171.fromSet(Set.of());
        TagCollection1171<Item> tags = TagCollection1171.of(Map.of(rl("forge:stone"), own, rl("c:stones"), c));
        assertSame(own, tags.getTag(rl("forge:stone")));
    }
}
