package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A text a mod read from JSON, or a stack's name, was the mod's own: it appended to it and styled it. */
class OwnText1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aTextReadFromJsonCanBeAddedTo() {
        for (String json : new String[] {"\"a\"", "{\"text\":\"a\"}", "{\"text\":\"\",\"extra\":[{\"text\":\"a\",\"color\":\"red\"}]}"}) {
            assertEquals("a!", MiscCompat.fromJson(json).append("!").getString(), json);
            assertEquals("a!", RoundCompat.fromJsonLenient(json).append("!").getString(), json);
        }
        MutableComponent nested = MiscCompat.fromJson("{\"text\":\"\",\"extra\":[{\"text\":\"a\",\"color\":\"red\"}]}");
        assertEquals("a!", ((MutableComponent) nested.getSiblings().get(0)).append("!").getString());
        assertEquals("red", nested.getSiblings().get(0).getStyle().getColor().serialize());
    }

    @Test
    void anyTagIsAlsoNone() {
        assertTrue(PredicateCompat.nbtMatches(PredicateCompat.nbtAny(), null));
        assertTrue(PredicateCompat.nbtMatches(PredicateCompat.nbtAny(), net.minecraft.nbt.FloatTag.ZERO));
        assertFalse(PredicateCompat.nbtMatches(new net.minecraft.advancements.critereon.NbtPredicate(new net.minecraft.nbt.CompoundTag()), null));
        assertTrue(RemovedCalls1201.serializeToJson(PredicateCompat.nbtAny()).isJsonNull());
    }

    @Test
    void anyEnchantmentIsNoCondition() {
        var any = new net.minecraft.advancements.critereon.EnchantmentPredicate[] {PredicateCompat.enchantmentAny(), null};
        assertTrue(PredicateCompat.newItemPredicate(null, null, null, null, any, any, null, null).test(new ItemStack(Items.STICK)));
    }

    @Test
    void addingToAStacksNameLeavesTheStackAlone() {
        ItemStack stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Wand"));
        MutableComponent name = (MutableComponent) MiscCompat.getHoverName(stack);
        assertEquals("Wand of fire", name.append(" of fire").withStyle(ChatFormatting.RED).getString());
        assertEquals(Component.literal("Wand"), stack.getHoverName());
        assertEquals(new ItemStack(Items.STICK).getHoverName(), MiscCompat.getHoverName(new ItemStack(Items.STICK)));
    }
}
