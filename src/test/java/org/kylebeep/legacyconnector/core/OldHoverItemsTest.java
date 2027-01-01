package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** The item of a hover event as each old version writes it for its mods, read by the game's own reader; by reflection, for a build without the class. */
class OldHoverItemsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    private static Object call(String name, Class<?> type, Object value) throws ReflectiveOperationException {
        var m = Class.forName("org.kylebeep.legacyconnector.core.OldHoverItems").getDeclaredMethod(name, type);
        m.setAccessible(true);
        return m.invoke(null, value);
    }

    private static ItemStack ofText(String nbt) throws ReflectiveOperationException {
        return (ItemStack) call("ofText", String.class, nbt);
    }

    private static ItemStack tagged() throws Exception {
        var stack = new ItemStack(Items.STICK, 3);
        ItemStackNbt.setTag(stack, TagParser.parseTag("{mine:5}"));
        return stack;
    }

    private static Component shown(ItemStack stack) {
        return Component.literal("a").withStyle(s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
    }

    private static JsonObject hover(String json) {
        return JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("hoverEvent");
    }

    @Test
    void theTextOf1710IsRead() throws Exception {
        ItemStack stack = tagged();
        String json = legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.Serializer.componentToJson(
                legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(shown(stack)));
        ItemStack back = ofText(hover(json).get("value").getAsString());
        assertNotNull(back, json);
        assertTrue(ItemStack.matches(stack, back), back + " " + back.getComponentsPatch());
    }

    @Test
    void theContentsOf1201AreReadAndTodaysToo() throws Exception {
        ItemStack stack = tagged();
        JsonElement contents = hover(MiscCompat.toJson(shown(stack))).get("contents");
        @SuppressWarnings("unchecked")
        var codec = (Codec<HoverEvent.ItemStackInfo>) call("alsoOld", Codec.class, HoverEvent.ItemStackInfo.CODEC);
        var ops = MigrateContext.registries().createSerializationContext(JsonOps.INSTANCE);
        ItemStack back = codec.parse(ops, contents).getOrThrow().getItemStack();
        assertTrue(ItemStack.matches(stack, back), contents + " " + back.getComponentsPatch());
        var info = new HoverEvent.ItemStackInfo(stack);
        JsonElement today = codec.encodeStart(ops, info).getOrThrow();
        assertEquals(HoverEvent.ItemStackInfo.CODEC.encodeStart(ops, info).getOrThrow(), today, "written as before");
        // JSON does not keep a number's kind: the same as the game's own reader makes of it
        ItemStack game = HoverEvent.ItemStackInfo.CODEC.parse(ops, today).getOrThrow().getItemStack(), ours = codec.parse(ops, today).getOrThrow().getItemStack();
        assertTrue(ItemStack.matches(game, ours), game.getComponentsPatch() + " " + ours.getComponentsPatch());
        var plain = codec.parse(ops, JsonParser.parseString("{\"id\":\"minecraft:stick\",\"count\":2,\"tag\":\"{broken\"}")).getOrThrow().getItemStack();
        assertEquals(2, plain.getCount(), "a tag nobody can read is passed over");
    }

    @Test
    void theOtherTexts() throws Exception {
        ItemStack named = ofText("{id:\"minecraft:stick\",Count:3b,tag:{mine:5}}");
        assertTrue(ItemStack.matches(tagged(), named), String.valueOf(named));
        CompoundTag dye = TagParser.parseTag("{id:\"minecraft:dye\",Count:2b,Damage:4s}");
        ItemStack lapis = (ItemStack) call("withDamage", CompoundTag.class, dye);
        assertEquals(Items.LAPIS_LAZULI, lapis.getItem());
        assertEquals(2, lapis.getCount());
        for (String other : new String[] {"{id:\"minecraft:stick\",count:2}", "{id:\"minecraft:stick\",components:{}}", "{Count:1b}", "no nbt", ""}) assertNull(ofText(other), other);
    }

    /** A stack of more than 99 is one the game cannot write. */
    @Test
    void whatCannotBeSentIsLeftToTheGame() {
        assertTrue(OldHoverItems.sendable(new ItemStack(Items.STICK, 99), JsonOps.INSTANCE));
        assertFalse(OldHoverItems.sendable(new ItemStack(Items.STICK, 100), JsonOps.INSTANCE));
    }

    /** The mixin's places in the game's class, and its line in the list. */
    @Test
    void theMixinFits() throws Exception {
        var mixins = new String(OldHoverItemsTest.class.getResourceAsStream("/legacyconnector.mixins.json").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(mixins.contains("\"HoverItemOldFormsMixin\""));
        ClassNode game = new ClassNode();
        try (var in = HoverEvent.class.getResourceAsStream("/net/minecraft/network/chat/HoverEvent$ItemStackInfo.class")) {
            new ClassReader(in).accept(game, ClassReader.SKIP_DEBUG);
        }
        assertTrue(game.fields.stream().anyMatch(f -> f.name.equals("CODEC") && f.desc.equals("Lcom/mojang/serialization/Codec;")));
        assertTrue(game.methods.stream().anyMatch(m -> m.name.equals("<clinit>")));
        assertEquals(1, game.methods.stream().filter(m -> m.name.equals("legacyCreate")).count());
        assertTrue(game.methods.stream().anyMatch(m -> m.name.equals("legacyCreate")
                && m.desc.equals("(Lnet/minecraft/network/chat/Component;Lnet/minecraft/resources/RegistryOps;)Lcom/mojang/serialization/DataResult;")));
    }
}
