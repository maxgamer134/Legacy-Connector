package legacyconnector.v1_7_10.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10 wrote the text of a hover event as {@code value}, not {@code contents}; it is read back the same. */
class HoverTextKey1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.remember(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.asLookup(), net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    @Test
    void theTextIsTheValue() {
        Component c = Component.literal("a").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("h"))));
        String json = IChatComponent.Serializer.componentToJson(IChatComponent.mcc$fromModern(c));
        var hover = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("hoverEvent");
        assertEquals("{\"action\":\"show_text\",\"value\":\"h\"}", hover.toString());
        assertEquals(c, IChatComponent.Serializer.jsonToComponent(json).mcc$toModern());
        assertEquals("\"b\"", IChatComponent.Serializer.componentToJson(IChatComponent.mcc$fromModern(Component.literal("b"))));
    }

    private static com.google.gson.JsonObject hover(String json) {
        return com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("hoverEvent");
    }

    /** ItemStack.func_151000_E: the item's tooltip is the text of the stack's NBT, with the item's number. */
    @Test
    void anItemIsTheTextOfItsNbt() throws Exception {
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 3);
        org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.setTag(stack, net.minecraft.nbt.TagParser.parseTag("{a:1}"));
        var info = new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack));
        // the two halves alone first: what fails in them says why
        legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack).writeToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound());
        var ops = org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        HoverEvent.CODEC.parse(ops, HoverEvent.CODEC.encodeStart(ops, info).getOrThrow()).getOrThrow();
        Component c = Component.literal("a").withStyle(s -> s.withHoverEvent(info));
        String json = IChatComponent.Serializer.componentToJson(IChatComponent.mcc$fromModern(c));
        assertEquals(java.util.Set.of("action", "value"), hover(json).keySet(), json);
        assertEquals("show_item", hover(json).get("action").getAsString());
        var nbt = (legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound) legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT.func_150315_a(hover(json).get("value").getAsString());
        assertEquals(280, nbt.getShort("id"));
        assertEquals(3, nbt.getByte("Count"));
        assertEquals(3, nbt.getCompoundTag("tag").getTagId("a"), "an int stays one");
        assertEquals(1, nbt.getCompoundTag("tag").getInteger("a"));
        var back = IChatComponent.Serializer.jsonToComponent(json).mcc$toModern().getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
        assertEquals(stack.getComponentsPatch(), back.getComponentsPatch(), json);
        org.junit.jupiter.api.Assertions.assertTrue(net.minecraft.world.item.ItemStack.matches(stack, back), String.valueOf(back));
    }

    /** 1.7.10 drew the item whatever the count was; the present game has no stack of none. */
    @Test
    void anItemWithoutACountIsRead() {
        for (String count : new String[] {"", ",Count:0b", ",Count:127b"}) {
            var read = IChatComponent.Serializer.jsonToComponent("{\"text\":\"x\",\"hoverEvent\":{\"action\":\"show_item\",\"value\":\"{id:280" + count + "}\"}}").mcc$toModern();
            var shown = read.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM);
            org.junit.jupiter.api.Assertions.assertNotNull(shown, count);
            assertEquals(net.minecraft.world.item.Items.STICK, shown.getItemStack().getItem());
            assertEquals(count.contains("127") ? 99 : 1, shown.getItemStack().getCount());
        }
    }

    @Test
    void anItemByItsNumberIsRead() {
        for (String value : new String[] {"\"{id:280s,Count:2b,Damage:0s}\"", "{\"text\":\"{id:280,Count:2,Damage:0}\"}"}) {
            var read = IChatComponent.Serializer.jsonToComponent("{\"text\":\"x\",\"hoverEvent\":{\"action\":\"show_item\",\"value\":" + value + "}}").mcc$toModern();
            assertEquals("x", read.getString());
            var stack = read.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM).getItemStack();
            assertEquals(net.minecraft.world.item.Items.STICK, stack.getItem());
            assertEquals(2, stack.getCount());
        }
    }
}
