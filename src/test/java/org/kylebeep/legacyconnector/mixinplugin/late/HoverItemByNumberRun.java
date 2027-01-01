package org.kylebeep.legacyconnector.mixinplugin.late;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.stream.Stream;
import legacyconnector.v1_7_10.net.minecraft.nbt.JsonToNBT;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Reads texts with the game's own codec, as its commands do, and prints the item each shows. */
public final class HoverItemByNumberRun {
    private HoverItemByNumberRun() {}

    private static String shown(Component text) {
        var hover = text.getStyle().getHoverEvent();
        var item = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_ITEM);
        if (item == null) return "no item in " + text;
        var stack = item.getItemStack();
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return text.getString() + " " + BuiltInRegistries.ITEM.getKey(stack.getItem()) + " " + stack.getCount() + " " + (data == null ? null : data.copyTag());
    }

    /** As the game's commands read it, and then as it is sent to a player. */
    private static void read(String name, String json) {
        var read = ComponentSerialization.CODEC.parse(MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(json)).result();
        System.out.println(name + ": " + read.map(HoverItemByNumberRun::shown).orElse("refused"));
        if (read.isEmpty()) return;
        var nbt = MigrateContext.registries().createSerializationContext(NbtOps.INSTANCE);
        var sent = ComponentSerialization.CODEC.encodeStart(nbt, read.get()).flatMap(tag -> ComponentSerialization.CODEC.parse(nbt, tag)).result();
        System.out.println(name + ", sent: " + sent.map(HoverItemByNumberRun::shown).orElse("refused"));
    }

    private static String item(String value) {
        return "{\"text\":\"x\",\"hoverEvent\":{\"action\":\"show_item\",\"value\":" + value + "}}";
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));

        read("by name", item("\"{id:\\\"minecraft:stick\\\",count:2}\""));
        var stack = new ItemStack(Items.STICK, 3);
        ItemStackNbt.setTag(stack, TagParser.parseTag("{a:1,l:[\"a\",\"b\"]}"));
        Component modern = Component.literal("x").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
        String json = IChatComponent.Serializer.componentToJson(IChatComponent.mcc$fromModern(modern));
        System.out.println(json);
        var old = (NBTTagCompound) JsonToNBT.func_150315_a(JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("hoverEvent").get("value").getAsString());
        var tag = old.getCompoundTag("tag");
        System.out.println("old reader: " + old.getShort("id") + " " + old.getByte("Count") + " " + tag.getInteger("a") + " " + tag.getTagList("l", 8).getStringTagAt(1));
        read("written", json);
        read("number only", item("\"{id:280}\""));
        read("as a text", item("{\"text\":\"{id:280s,Count:2b,Damage:0s,}\"}"));
        read("many", item("\"{id:280s,Count:127b,Damage:0s}\""));
        // the game cannot write a stack of more than 99: one in a text would cost every player who gets it the connection
        read("many by name", item("\"{id:\\\"minecraft:stick\\\",Count:127b,tag:{a:1}}\""));
        read("contents", "{\"text\":\"x\",\"hoverEvent\":{\"action\":\"show_item\",\"contents\":{\"id\":\"minecraft:stick\",\"count\":2,\"tag\":\"{a:1}\"}}}");
        read("no such name", item("\"{id:\\\"minecraft:no_such_thing\\\",count:2}\""));
        read("no such number", item("\"{id:31999s,Count:1b,Damage:0s}\""));
        read("no item", item("\"{id:0s,Count:1b,Damage:0s}\""));
        read("no nbt", item("\"a stick\""));
        System.exit(0);
    }
}
