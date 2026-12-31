package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The game's codec for a hover event's item reads the tag of the forms up to 1.20.4. */
class HoverItemOldTag1201Test {
    private static HolderLookup.Provider provider;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        provider = HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup()));
        MigrateContext.remember(provider);
    }

    private static ItemStack read(com.mojang.serialization.Codec<HoverEvent.ItemStackInfo> codec, String json) {
        return codec.parse(provider.createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(json)).getOrThrow().getItemStack();
    }

    @Test
    void contentsWithATagKeepIt() {
        String json = "{\"id\":\"minecraft:stick\",\"count\":2,\"tag\":\"{mine:5}\"}";
        assertFalse(ItemStackNbt.getTag(read(HoverEvent.ItemStackInfo.CODEC, json)) != null
                && ItemStackNbt.getTag(read(HoverEvent.ItemStackInfo.CODEC, json)).contains("mine"), "the game alone drops the tag");
        ItemStack stack = read(HoverItem1201.codec(HoverEvent.ItemStackInfo.CODEC), json);
        assertEquals(2, stack.getCount());
        assertEquals(5, ItemStackNbt.getTag(stack).getInt("mine"));
    }

    @Test
    void theGamesOwnFormsStayTheGames() {
        ItemStack stack = read(HoverItem1201.codec(HoverEvent.ItemStackInfo.CODEC), "{\"id\":\"minecraft:stick\",\"count\":3}");
        assertTrue(ItemStack.matches(new ItemStack(net.minecraft.world.item.Items.STICK, 3), stack));
        assertNull(HoverItem1201.ofText("{id:\"minecraft:stick\",count:3}"));
        assertNull(HoverItem1201.ofText("not nbt {"));
    }

    @Test
    void theValueTextKeepsCountAndTag() {
        ItemStack stack = HoverItem1201.ofText("{id:\"minecraft:stick\",Count:3b,tag:{mine:5}}").getItemStack();
        assertEquals(3, stack.getCount());
        assertEquals(5, ItemStackNbt.getTag(stack).getInt("mine"));
    }

    /** No mixin runs in a unit test: what the mixin needs of its target, and that it is listed. */
    @Test
    void theMixinFitsTheGamesClass() throws Exception {
        ClassNode info = node("/net/minecraft/network/chat/HoverEvent$ItemStackInfo.class");
        assertTrue(info.fields.stream().anyMatch(f -> f.name.equals("CODEC") && f.desc.equals("Lcom/mojang/serialization/Codec;")));
        assertTrue(info.methods.stream().anyMatch(m -> m.name.equals("legacyCreate") && (m.access & Opcodes.ACC_STATIC) != 0
                && m.desc.equals("(Lnet/minecraft/network/chat/Component;Lnet/minecraft/resources/RegistryOps;)Lcom/mojang/serialization/DataResult;")));
        MethodNode start = node("/net/minecraft/network/chat/HoverEvent$Action.class").methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow();
        assertTrue(Stream.of(start.instructions.toArray()).anyMatch(i -> i instanceof FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC
                && f.owner.endsWith("HoverEvent$ItemStackInfo") && f.name.equals("CODEC")), "the action takes the codec from the class");
        assertTrue(Files.readString(Path.of("src/main/resources/legacyconnector.mixins.json"), StandardCharsets.UTF_8).contains("\"HoverItemOldTagMixin\""));
    }

    private static ClassNode node(String resource) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = HoverEvent.class.getResourceAsStream(resource)) {
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }
}
