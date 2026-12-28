package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's forge: tags are NeoForge's c: tags: code-built keys and tags written under forge: at run time meet the data the loader moved. */
class ConventionTags1201Test {
    private static Identifier rl(String s) {
        return Identifier.parse(s);
    }

    @Test
    void forgeTagsMapThroughTheLoadersTable() {
        assertEquals(rl("c:ingots/steel"), ConventionTags1201.map(rl("forge:ingots/steel")));
        assertEquals(rl("c:bricks/normal"), ConventionTags1201.map(rl("forge:ingots/brick")), "the loader's own spelling table");
        assertEquals(rl("c:stones"), ConventionTags1201.map(rl("forge:stone")));
    }

    @Test
    void theRemovedVanillaDiscTagIsTheConventionTag() {
        var items = net.minecraft.core.registries.Registries.ITEM;
        assertEquals(rl("c:music_discs"), ConventionTags1201.removedVanilla(items, rl("minecraft:music_discs")), "1.21 has no minecraft:music_discs");
        assertEquals(rl("c:music_discs"), ConventionTags1201.mapKey(net.minecraft.tags.TagKey.create(items, rl("minecraft:music_discs"))).location());
        assertEquals(rl("minecraft:creeper_drop_music_discs"), ConventionTags1201.removedVanilla(items, rl("minecraft:creeper_drop_music_discs")), "a tag 1.21 kept");
        var blocks = net.minecraft.core.registries.Registries.BLOCK;
        assertEquals(rl("minecraft:music_discs"), ConventionTags1201.removedVanilla(blocks, rl("minecraft:music_discs")), "only the item tag");
    }

    @Test
    void otherNamespacesStay() {
        Identifier own = rl("mymod:ingots/steel");
        assertSame(own, ConventionTags1201.map(own));
        Identifier c = rl("c:ingots/steel");
        assertSame(c, ConventionTags1201.map(c));
    }

    @Test
    void builtConventionTagsAlsoAnswerUnderTheirForgeName() {
        Map<Identifier, java.util.Collection<String>> built = new HashMap<>();
        built.put(rl("c:ingots/steel"), List.of("a", "b"));
        built.put(rl("c:tools/shield"), List.of("shield"));      // Forge's name was tools/shields, which maps to c:tools/shield, not back
        built.put(rl("forge:plates/steel"), List.of("p"));      // a run-time forge: tag
        built.put(rl("c:plates/steel"), List.of("q"));
        built.put(rl("mymod:things"), List.of("x"));

        assertEquals(3, ConventionTags1201.aliasForgeTags(built));

        assertEquals(List.of("a", "b"), List.copyOf(built.get(rl("forge:ingots/steel"))));
        assertTrue(built.containsKey(rl("forge:tools/shield")), "the same path still names it: harmless extra name");
        assertEquals(List.of("p", "q"), List.copyOf(built.get(rl("forge:plates/steel"))), "both kept");
        assertFalse(built.containsKey(rl("forge:things")));
    }

    @Test
    void runtimeForgeTagEntriesAreFoldedIntoTheTwin() {
        Map<Identifier, List<TagLoader.EntryWithSource>> tags = new HashMap<>();
        List<TagLoader.EntryWithSource> forge = new ArrayList<>();
        forge.add(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:steel_ingot")), "generated"));
        forge.add(new TagLoader.EntryWithSource(TagEntry.tag(rl("c:ingots/steel")), "generated"));   // a reference to the twin itself: left out
        forge.add(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:old")), "generated", true)); // a removal: left out
        tags.put(rl("forge:ingots/steel"), forge);
        List<TagLoader.EntryWithSource> c = new ArrayList<>();
        c.add(new TagLoader.EntryWithSource(TagEntry.element(rl("othermod:steel_ingot")), "jar"));
        tags.put(rl("c:ingots/steel"), c);
        tags.put(rl("forge:plates/steel"), new ArrayList<>(List.of(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:steel_plate")), "generated"))));

        assertEquals(2, ConventionTags1201.foldForgeTags(tags));

        List<TagLoader.EntryWithSource> folded = tags.get(rl("c:ingots/steel"));
        assertEquals(2, folded.size());
        assertEquals(rl("mymod:steel_ingot"), folded.get(1).entry().getId());
        assertFalse(folded.get(1).entry().isRequired(), "optional: a missing item must not fail the twin");
        assertTrue(tags.containsKey(rl("c:plates/steel")), "a twin that did not exist is made");
        assertEquals(3, tags.get(rl("forge:ingots/steel")).size(), "the forge: tag stays as it is");
    }
    @Test
    void aLegacyTagHookSeesForgeNamesAndTheirTwinsAsOneTag() {
        Map<Identifier, List<TagLoader.EntryWithSource>> tags = new HashMap<>();
        List<TagLoader.EntryWithSource> chests = new ArrayList<>(List.of(new TagLoader.EntryWithSource(TagEntry.element(rl("mymod:chest")), "jar"),
                new TagLoader.EntryWithSource(TagEntry.optionalTag(rl("forge:chests")), "neoforge"))); // NeoForge's c: tags list their forge: name
        tags.put(rl("c:chests"), chests);
        List<TagLoader.EntryWithSource> ingots = new ArrayList<>();
        tags.put(rl("c:ingots/steel"), ingots);
        tags.put(rl("forge:ingots/steel"), new ArrayList<>()); // already folded into the twin
        tags.put(rl("forge:only_forge"), new ArrayList<>());

        assertEquals(2, ConventionTags1201.shareForgeTwins(tags));

        assertSame(chests, tags.get(rl("forge:chests")), "a forge: name the map did not have is its twin's list");
        assertEquals(1, chests.size(), "the reference to its own forge: name is gone (one tag, no cycle)");
        assertSame(ingots, tags.get(rl("forge:ingots/steel")), "a separate forge: list gives way to the twin's");
        tags.get(rl("forge:chests")).clear(); // a hook removing through the forge: name
        assertTrue(tags.get(rl("c:chests")).isEmpty());
        assertTrue(tags.containsKey(rl("forge:only_forge")));
        assertEquals(0, ConventionTags1201.shareForgeTwins(tags), "shared once");
    }
    @Test
    void aForgeTagMadeAfterTheFoldGetsItsTwin() {
        Map<Identifier, java.util.Collection<String>> built = new HashMap<>();
        built.put(rl("forge:mushroom_caps/red_mushroom"), List.of("red_mushroom_block"));
        built.put(rl("c:chests"), List.of("chest"));
        built.put(rl("forge:chests"), List.of("other"));
        ConventionTags1201.aliasForgeTags(built);
        assertEquals(List.of("red_mushroom_block"), built.get(rl("c:mushroom_caps/red_mushroom")));
        assertEquals(List.of("chest"), built.get(rl("c:chests")), "an existing twin is left as it is");
    }
}
