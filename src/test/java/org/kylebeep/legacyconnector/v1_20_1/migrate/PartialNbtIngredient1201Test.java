package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.20.1's partial NBT ingredient: the stack's tag contains the given one, at every depth; more in it does not matter. */
class PartialNbtIngredient1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    private static ItemStack stack(Item item, String nbt) throws Exception {
        ItemStack s = new ItemStack(item);
        ItemStackNbt.setTag(s, TagParser.parseTag(nbt));
        return s;
    }

    private static Ingredient json(String json) {
        return MiscCompat.legacyNbtIngredient((JsonElement) JsonParser.parseString(json));
    }

    @Test
    void aStackWithMoreOfItsOwnMatches() throws Exception {
        Ingredient i = json("{\"type\":\"forge:partial_nbt\",\"item\":\"minecraft:stick\",\"nbt\":\"{energy:{type:1}}\"}");
        assertTrue(i.test(stack(Items.STICK, "{energy:{type:1}}")));
        assertTrue(i.test(stack(Items.STICK, "{energy:{type:1,stored:9},owner:\"x\"}")));
        assertTrue(i.test(stack(Items.STICK, "{energy:{type:1},display:{Name:'{\"text\":\"n\"}'}}")));
        assertFalse(i.test(stack(Items.STICK, "{energy:{type:2}}")));
        assertFalse(i.test(new ItemStack(Items.STICK)));
        assertFalse(i.test(stack(Items.DIRT, "{energy:{type:1}}")));
    }

    @Test
    void aFreshToolHasNoDamage() throws Exception {
        Ingredient i = json("{\"type\":\"forge:partial_nbt\",\"items\":[\"minecraft:iron_sword\",\"minecraft:diamond_sword\"],\"nbt\":{\"Damage\":0}}");
        assertTrue(i.test(new ItemStack(Items.IRON_SWORD)));
        assertTrue(i.test(new ItemStack(Items.DIAMOND_SWORD)));
        assertFalse(i.test(new ItemStack(Items.GOLDEN_SWORD)));
        assertFalse(i.test(stack(Items.IRON_SWORD, "{Damage:3}")));
    }

    @Test
    void itIsWrittenAndReadInJsonAndNbt() throws Exception {
        CompoundTag nbt = TagParser.parseTag("{a:1b,b:[I;1,2],c:{d:2.5f}}");
        for (PartialNbtIngredient1201 i : new PartialNbtIngredient1201[] {new PartialNbtIngredient1201(Set.of(Items.STICK), nbt),
                new PartialNbtIngredient1201(new java.util.LinkedHashSet<>(java.util.List.of(Items.STICK, Items.DIRT)), nbt)}) {
            var codec = PartialNbtIngredient1201.TYPE.codec().codec();
            assertEquals(i, codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, i).getOrThrow()).getOrThrow());
            assertEquals(i, codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, i).getOrThrow()).getOrThrow());
        }
        // a tag as an object of NBT keeps its number types
        var read = PartialNbtIngredient1201.TYPE.codec().codec().parse(NbtOps.INSTANCE, TagParser.parseTag("{item:\"minecraft:stick\",nbt:{a:1b}}")).getOrThrow();
        assertEquals(TagParser.parseTag("{a:1b}"), read.nbt());
    }

    @Test
    void itShowsTheItemWithTheTagAndIsNotSimple() throws Exception {
        PartialNbtIngredient1201 i = new PartialNbtIngredient1201(Set.of(Items.STICK), TagParser.parseTag("{a:1}"));
        ItemStack shown = i.getItems().findFirst().orElseThrow();
        assertEquals(1, ItemStackNbt.getTag(shown).getInt("a"));
        assertFalse(i.isSimple());
        assertTrue(i.test(shown));
        assertTrue(new PartialNbtIngredient1201(Set.of(Items.STICK), null).test(shown));
    }

    @Test
    void codeThatMakesOneGetsTheSame() throws Exception {
        Ingredient i = RoundCompat.partialIngredient(TagParser.parseTag("{a:1}"), Items.STICK);
        assertTrue(i.test(stack(Items.STICK, "{a:1,b:2}")));
        assertEquals(1, Round6Compat.partialIngredientNbt(i).getInt("a"));
        assertTrue(Round6Compat.isPartialIngredient(i));
        assertEquals(Set.of(Items.STICK), Round6Compat.partialIngredientItems(i));
    }
}
