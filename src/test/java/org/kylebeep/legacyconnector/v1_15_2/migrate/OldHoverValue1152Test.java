package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/** A hover event of a 1.13.2 to 1.15.2 mod is written with {@code value}, as {@code Style.Serializer} did then, and is read back. */
class OldHoverValue1152Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    private static Component hovered(HoverEvent event) {
        return Component.literal("a").withStyle(s -> s.withHoverEvent(event));
    }

    private static JsonObject hover(String json) {
        return JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("hoverEvent");
    }

    private static CompoundTag shown(String json) throws CommandSyntaxException {
        return TagParser.parseTag(hover(json).getAsJsonObject("value").get("text").getAsString());
    }

    private static ItemStack tagged() {
        ItemStack stack = new ItemStack(Items.STICK, 2);
        CompoundTag tag = new CompoundTag();
        tag.putInt("mine", 5);
        ItemStackNbt.setTag(stack, tag);
        return stack;
    }

    @Test
    void aTextIsTheValue() {
        Component c = hovered(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("h")));
        assertEquals("{\"hoverEvent\":{\"action\":\"show_text\",\"value\":{\"text\":\"h\"}},\"text\":\"a\"}", Text1152.toJson(c));
        assertEquals(c, MiscCompat.fromJson(Text1152.toJson(c)));
        Component deep = Component.literal("x").append(hovered(new HoverEvent(HoverEvent.Action.SHOW_TEXT, c)));
        assertEquals(false, Text1152.toJson(deep).contains("contents"));
        assertEquals("null", Text1152.toJson(null));
    }

    @Test
    void anItemIsItsNbtAsText() throws CommandSyntaxException {
        String json = Text1152.toJson(hovered(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(tagged()))));
        CompoundTag nbt = shown(json);
        assertEquals("minecraft:stick", nbt.getString("id"));
        assertEquals(2, nbt.getByte("Count"));
        assertEquals(5, nbt.getCompound("tag").getInt("mine"));
        ItemStack back = MiscCompat.fromJson(json).getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
        assertEquals(2, back.getCount());
        assertEquals(5, ItemStackNbt.getTag(back).getInt("mine"));
    }

    @Test
    void anEntityIsItsNbtAsText() throws CommandSyntaxException {
        UUID id = new UUID(1, 2);
        String json = Text1152.toJson(hovered(new HoverEvent(HoverEvent.Action.SHOW_ENTITY, new HoverEvent.EntityTooltipInfo(EntityType.PIG, id, Component.literal("P")))));
        CompoundTag nbt = shown(json);
        assertEquals("minecraft:pig", nbt.getString("type"));
        assertEquals(id.toString(), nbt.getString("id"));
        assertEquals("{\"text\":\"P\"}", nbt.getString("name"));
    }

    @Test
    void theOwnConstructorTakesTheOldTextApart() {
        HoverEvent item = Text1152.hoverEvent(HoverEvent.Action.SHOW_ITEM, Component.literal("{id:\"minecraft:stick\",Count:2b,tag:{mine:5}}"));
        ItemStack stack = item.getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
        assertEquals(2, stack.getCount());
        assertEquals(5, ItemStackNbt.getTag(stack).getInt("mine"));
        HoverEvent entity = Text1152.hoverEvent(HoverEvent.Action.SHOW_ENTITY,
                Component.literal("{id:\"" + new UUID(1, 2) + "\",type:\"minecraft:pig\",name:'{\"text\":\"P\"}'}"));
        assertEquals("P", entity.getValue(HoverEvent.Action.SHOW_ENTITY).name.orElseThrow().getString());
    }

    @Test
    void theValueOfAnItemHasItsTag() throws CommandSyntaxException {
        Component value = WorldMembers1152.hoverValue(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(tagged())));
        assertEquals(5, TagParser.parseTag(value.getString()).getCompound("tag").getInt("mine"));
    }
}
