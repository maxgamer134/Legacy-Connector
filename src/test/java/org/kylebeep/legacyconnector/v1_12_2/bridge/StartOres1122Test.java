package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.BoundItemTags;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.tags.StartTags;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;

/** While old mods load, an ore name has the items modern mods' tag files give it; once the game has bound its tags it has theirs. */
class StartOres1122Test {
    @TempDir
    Path folder;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void end() {
        StartTags.end();
    }

    private PackResources pack(String name, String... files) {
        try {
            for (int i = 0; i < files.length; i += 2) {
                Path file = folder.resolve(name).resolve("data").resolve(files[i]);
                Files.createDirectories(file.getParent());
                Files.writeString(file, files[i + 1]);
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return new PathPackResources(new PackLocationInfo(name, Component.literal(name), PackSource.BUILT_IN, java.util.Optional.empty()), folder.resolve(name));
    }

    private static List<Item> items(List<ItemStack> stacks) {
        List<Item> out = new ArrayList<>();
        for (ItemStack s : stacks) out.add(Stacks1122.toModern(s).getItem());
        return out;
    }

    private static ItemStack stack(Item item) {
        return Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item));
    }

    @Test
    void aModAskingAsItLoadsFindsWhatModernModsBring() {
        String name = "ingotStartTestOne";
        List<ItemStack> kept = OreDictionary.getOres(name);
        assertTrue(kept.isEmpty());
        assertTrue(OreDictionary.getOres("ingotStartTestTwo", false).isEmpty());
        assertFalse(OreDictionary.doesOreNameExist("ingotStartTestTwo"));
        var packs = List.of(
                pack("first", "c/tags/item/ingots/start_test_one.json", "{\"values\": [\"minecraft:netherite_scrap\", \"#first:more\"]}",
                        "first/tags/item/more.json", "{\"values\": [\"minecraft:echo_shard\", {\"id\": \"first:not_there\", \"required\": false}]}",
                        "c/tags/item/ingots/start_test_two.json", "{\"values\": [\"minecraft:netherite_scrap\"]}"),
                pack("second", "c/tags/item/ingots/start_test_one.json", "{\"values\": [\"minecraft:echo_shard\"]}",
                        "c/tags/item/ingots/start_test_two.json", "{\"replace\": true, \"values\": [\"minecraft:amethyst_shard\"]}"));
        AtomicInteger read = new AtomicInteger();
        StartTags.begin(() -> {
            read.incrementAndGet();
            return packs;
        });
        assertEquals(List.of(Items.NETHERITE_SCRAP, Items.ECHO_SHARD), items(kept), "a list asked for before has them too");
        assertEquals(List.of(Items.AMETHYST_SHARD), items(OreDictionary.getOres("ingotStartTestTwo", false)));
        assertTrue(OreDictionary.doesOreNameExist("ingotStartTestTwo"));
        assertFalse(OreDictionary.doesOreNameExist("ingotStartTestThree"));
        assertTrue(OreDictionary.getOres("ingotStartTestThree", false).isEmpty());
        assertTrue(names(stack(Items.ECHO_SHARD)).contains(name));
        assertFalse(names(stack(Items.NETHERITE_SCRAP)).contains("ingotStartTestTwo"), "a later pack replaced the tag");

        OreDictionary.registerOre(name, stack(Items.ECHO_SHARD));
        assertEquals(List.of(Items.ECHO_SHARD, Items.NETHERITE_SCRAP), items(OreDictionary.getOres(name)), "what a mod registered comes first, and once");
        assertEquals(1, read.get());
    }

    @Test
    void aDataPackHasTheLastWord() {
        String added = "ingotStartTestAdded", removed = "ingotStartTestRemoved";
        var packs = List.of(pack("mod", "c/tags/item/ingots/start_test_removed.json", "{\"values\": [\"minecraft:netherite_scrap\", \"minecraft:echo_shard\"]}"));
        StartTags.begin(() -> packs);
        List<ItemStack> kept = OreDictionary.getOres(removed), none = OreDictionary.getOres(added);
        assertEquals(List.of(Items.NETHERITE_SCRAP, Items.ECHO_SHARD), items(kept));
        assertTrue(none.isEmpty());
        try (var tags = new BoundItemTags(Map.of(OreDictBridge.tagFor(removed), List.of(Items.ECHO_SHARD), OreDictBridge.tagFor(added), List.of(Items.AMETHYST_SHARD)))) {
            StartTags.end();
            assertEquals(List.of(Items.ECHO_SHARD), items(kept));
            assertEquals(List.of(Items.AMETHYST_SHARD), items(none));
            assertEquals(List.of(Items.ECHO_SHARD), items(OreDictionary.getOres(removed)));
            assertFalse(names(stack(Items.NETHERITE_SCRAP)).contains(removed));
            assertTrue(names(stack(Items.AMETHYST_SHARD)).contains(added));
        } finally {
            OreDictBridge.tagsChanged();
        }
    }

    /** An old mod that only registers its own things, or writes recipes with a name, asks nothing. */
    @Test
    void nobodyAsksAndNothingIsRead() {
        AtomicInteger read = new AtomicInteger();
        StartTags.begin(() -> {
            read.incrementAndGet();
            return List.of();
        });
        OreDictionary.registerOre("ingotStartTestOwn", stack(Items.ECHO_SHARD));
        OreDictionary.getOres("ingotStartTestOwn");
        new OreIngredient("ingotStartTestQuiet");
        assertEquals(0, read.get());
        OreDictionary.getOres("ingotStartTestAsked");
        OreDictionary.getOres("ingotStartTestAskedToo", false);
        assertEquals(1, read.get());
    }

    /** An item of a tag that is not registered (yet), and air, are not there: no empty stack, and the others stay. */
    @Test
    void whatIsNotRegisteredIsNotThere() {
        var packs = List.of(pack("mod", "c/tags/item/ingots/start_test_gaps.json",
                "{\"values\": [\"starttest1122:later\", \"minecraft:air\", \"minecraft:netherite_scrap\", \"minecraft:stone_of_nobody\"]}",
                "c/tags/item/ingots/start_test_none.json", "{\"values\": [\"starttest1122:later\"]}"));
        StartTags.begin(() -> packs);
        List<ItemStack> kept = OreDictionary.getOres("ingotStartTestGaps");
        assertEquals(List.of(Items.NETHERITE_SCRAP), items(kept));
        assertTrue(OreDictionary.getOres("ingotStartTestNone", false).isEmpty());
        assertFalse(OreDictionary.doesOreNameExist("ingotStartTestNone"));
        if (net.minecraft.core.registries.BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze(); // left open, as the other tests do
        Item later = net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.resources.ResourceLocation.parse("starttest1122:later"), new Item(new Item.Properties()));
        assertEquals(List.of(later, Items.NETHERITE_SCRAP), items(kept), "registered meanwhile: there at the next look");
        assertTrue(OreDictionary.doesOreNameExist("ingotStartTestNone"));
    }

    /** A mod registers what it found under the name again, and keeps the list: one entry before and after the tags are bound, its own first. */
    @Test
    void nothingIsThereTwiceOnceTheTagsAreBound() {
        String name = "ingotStartTestTwice";
        var packs = List.of(pack("mod", "c/tags/item/ingots/start_test_twice.json", "{\"values\": [\"minecraft:netherite_scrap\", \"minecraft:echo_shard\"]}"));
        StartTags.begin(() -> packs);
        List<ItemStack> kept = OreDictionary.getOres(name);
        OreDictionary.registerOre(name, kept.get(1));
        OreDictionary.registerOre(name, stack(Items.STICK));
        assertEquals(List.of(Items.ECHO_SHARD, Items.STICK, Items.NETHERITE_SCRAP), items(kept));
        try (var tags = new BoundItemTags(Map.of(OreDictBridge.tagFor(name), List.of(Items.NETHERITE_SCRAP, Items.ECHO_SHARD, Items.STICK)))) {
            StartTags.end();
            assertEquals(List.of(Items.ECHO_SHARD, Items.STICK, Items.NETHERITE_SCRAP), items(kept));
            assertEquals(items(kept), items(OreDictionary.getOres(name)));
        } finally {
            OreDictBridge.tagsChanged();
        }
    }

    /** A mod that registers its own item when a name has none is asked about the time before modern mods: see OreRegistrationQuestions in the loader. */
    @Test
    void aModThatBringsItsOwnWhenThereIsNoneStillDoes() {
        String name = "ingotStartTestOld", tagged = "ingotStartTestOldTagged";
        var packs = List.of(pack("mod", "c/tags/item/ingots/start_test_old.json", "{\"values\": [\"minecraft:netherite_scrap\"]}",
                "c/tags/item/ingots/start_test_old_tagged.json", "{\"values\": [\"minecraft:amethyst_shard\"]}"));
        StartTags.begin(() -> packs);
        List<ItemStack> full = OreDictionary.getOres(name), old = OreDictionary.mcc$old$getOres(name);
        assertEquals(List.of(Items.NETHERITE_SCRAP), items(full));
        assertTrue(old.isEmpty());
        assertEquals(0, old.size());
        assertFalse(old.iterator().hasNext());

        assertTrue(names(stack(Items.AMETHYST_SHARD)).contains(tagged), "the question gives the name a number");
        assertEquals(List.of("gemAmethyst"), Arrays.stream(OreDictionary.mcc$old$getOreIDs(stack(Items.AMETHYST_SHARD))).mapToObj(OreDictionary::getOreName).toList(), "the name the dictionary itself gives it stays");
        assertTrue(OreDictionary.doesOreNameExist(tagged));
        assertFalse(OreDictionary.mcc$old$doesOreNameExist(tagged));
        assertTrue(Arrays.asList(OreDictionary.getOreNames()).contains(tagged));
        assertFalse(Arrays.asList(OreDictionary.mcc$old$getOreNames()).contains(tagged));
        assertTrue(OreDictionary.mcc$old$getOres(tagged, false).isEmpty());

        OreDictionary.registerOre(name, stack(Items.STICK));
        assertEquals(List.of(Items.STICK), items(old), "what old mods register is there");
        assertTrue(OreDictionary.mcc$old$doesOreNameExist(name));
        assertEquals(List.of(Items.STICK, Items.NETHERITE_SCRAP), items(full));
        try (var tags = new BoundItemTags(Map.of(OreDictBridge.tagFor(name), List.of(Items.NETHERITE_SCRAP, Items.STICK)))) {
            StartTags.end();
            OreDictBridge.tagsChanged();
            assertEquals(List.of(Items.STICK, Items.NETHERITE_SCRAP), items(old), "a list kept from then is like any other in the game");
            assertEquals(items(full), items(OreDictionary.mcc$old$getOres(name)));
        } finally {
            OreDictBridge.tagsChanged();
        }
    }

    private static List<String> names(ItemStack stack) {
        return Arrays.stream(OreDictionary.getOreIDs(stack)).mapToObj(OreDictionary::getOreName).toList();
    }
}
