package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Text is written as 1.20.1's {@code Component.Serializer} wrote it, character for character, and both forms are read. */
class OldTextJson1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    @Test
    void aPlainTextIsAnObject() {
        assertEquals("{\"text\":\"Blade\"}", MiscCompat.toJson(Component.literal("Blade")));
        assertEquals("{\"text\":\"\"}", MiscCompat.toJson(Component.empty()));
        assertEquals("{\"text\":\"a<b='c'\"}", MiscCompat.toJson(Component.literal("a<b='c'")));
        assertEquals("null", MiscCompat.toJson(null));
    }

    @Test
    void theStyleComesFirstThenTheSiblingsThenTheContents() {
        Component c = Component.literal("a").withStyle(ChatFormatting.RED, ChatFormatting.BOLD).append(Component.literal("b").withStyle(s -> s.withItalic(false)));
        assertEquals("{\"bold\":true,\"color\":\"red\",\"extra\":[{\"italic\":false,\"text\":\"b\"}],\"text\":\"a\"}", MiscCompat.toJson(c));
        assertEquals("{\"bold\":true,\"color\":\"red\",\"extra\":[{\"italic\":false,\"text\":\"b\"}],\"text\":\"a\"}", RoundCompat.toStableJson(c));
    }

    @Test
    void translationArgumentsAreObjectsAndStrings() {
        assertEquals("{\"translate\":\"k\",\"with\":[{\"text\":\"x\"},\"3\",\"true\",\"s\"]}", MiscCompat.toJson(Component.translatable("k", Component.literal("x"), 3, true, "s")));
        assertEquals("{\"translate\":\"k\",\"fallback\":\"f\"}", MiscCompat.toJson(Component.translatableWithFallback("k", "f")));
        assertEquals("{\"keybind\":\"key.jump\"}", MiscCompat.toJson(Component.keybind("key.jump")));
        assertEquals("{\"score\":{\"name\":\"n\",\"objective\":\"o\"}}", MiscCompat.toJson(Component.score("n", "o")));
    }

    @Test
    void eventsHaveTheOldContents() {
        assertEquals("{\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/x\"},\"hoverEvent\":{\"action\":\"show_text\",\"contents\":{\"text\":\"h\"}},\"text\":\"a\"}",
                MiscCompat.toJson(Component.literal("a").withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/x"))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("h"))))));
        UUID id = new UUID(1, 2);
        assertEquals("{\"hoverEvent\":{\"action\":\"show_entity\",\"contents\":{\"type\":\"minecraft:pig\",\"id\":\"" + id + "\",\"name\":{\"text\":\"P\"}}},\"text\":\"a\"}",
                MiscCompat.toJson(Component.literal("a").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ENTITY,
                        new HoverEvent.EntityTooltipInfo(EntityType.PIG, id, Component.literal("P")))))));
    }

    @Test
    void anItemIsShownWithItsTagAndReadBack() {
        ItemStack stack = new ItemStack(Items.STICK, 2);
        CompoundTag tag = new CompoundTag();
        tag.putInt("mine", 5);
        ItemStackNbt.setTag(stack, tag);
        Component c = Component.literal("a").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
        String json = MiscCompat.toJson(c);
        assertEquals("{\"hoverEvent\":{\"action\":\"show_item\",\"contents\":{\"id\":\"minecraft:stick\",\"count\":2,\"tag\":\"{mine:5}\"}},\"text\":\"a\"}", json);
        ItemStack back = MiscCompat.fromJson(json).getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
        assertTrue(ItemStack.matches(stack, back), back + " " + back.getComponentsPatch());
    }

    @Test
    void whatNoOldTagSaysIsKeptAndNumbersKeepTheirKind() {
        ItemStack inner = new ItemStack(Items.STICK), box = new ItemStack(Items.SHULKER_BOX);
        CompoundTag tag = new CompoundTag();
        tag.putInt("mine", 5);
        ItemStackNbt.setTag(inner, tag);
        box.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(inner)));
        box.set(DataComponents.MAX_STACK_SIZE, 7);
        String json = MiscCompat.toJson(Component.literal("a").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(box)))));
        ItemStack back = MiscCompat.fromJson(json).getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
        assertTrue(ItemStack.matches(box, back), json + " " + back.getComponentsPatch());
    }

    @Test
    void theOldestItemFormIsRead() {
        String old = "{\"text\":\"a\",\"hoverEvent\":{\"action\":\"show_item\",\"value\":\"{id:\\\"minecraft:stick\\\",Count:3b,tag:{mine:5}}\"}}";
        ItemStack back = MiscCompat.fromJson(old).getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
        assertEquals(3, back.getCount());
        assertEquals(5, ItemStackNbt.getTag(back).getInt("mine"));
    }

    @Test
    void everythingWrittenIsReadBackTheSame() {
        for (Component c : new Component[] {Component.literal("Blade"), Component.empty(), Component.translatable("k", Component.literal("x").withStyle(ChatFormatting.RED)).withStyle(ChatFormatting.AQUA),
                Component.literal("a").append("b").append(Component.keybind("key.jump")), Component.selector("@p", java.util.Optional.of(Component.literal(", ")))})
            assertEquals(c, MiscCompat.fromJson(MiscCompat.toJson(c)));
    }

    @Test
    void theDisplayTagHasTheOldTextAndBothFormsAreRead() {
        ItemStack stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Blade"));
        stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(java.util.List.of(Component.literal("one"))));
        CompoundTag display = ItemStackNbt.getTag(stack).getCompound("display");
        assertEquals("{\"text\":\"Blade\"}", display.getString("Name"));
        assertEquals("{\"text\":\"one\"}", display.getList("Lore", Tag.TAG_STRING).getString(0));
        for (String form : new String[] {"\"Blade\"", "{\"text\":\"Blade\"}"}) {
            ItemStack read = new ItemStack(Items.STICK);
            CompoundTag tag = new CompoundTag(), d = new CompoundTag();
            d.putString("Name", form);
            ListTag lore = new ListTag();
            lore.add(StringTag.valueOf(form.replace("Blade", "one")));
            d.put("Lore", lore);
            tag.put("display", d);
            ItemStackNbt.setTag(read, tag);
            assertTrue(ItemStack.matches(stack, read), form + " " + read.getComponentsPatch());
        }
    }
}
