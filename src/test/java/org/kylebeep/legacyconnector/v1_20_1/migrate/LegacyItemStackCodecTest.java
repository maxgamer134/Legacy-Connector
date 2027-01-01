package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A stack in a mod's data file or an old save, read through 1.20.1's {@code ItemStack.CODEC}. */
class LegacyItemStackCodecTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ItemStack json(String text) {
        return LegacyItemStackCodec.legacyCodec().parse(JsonOps.INSTANCE, JsonParser.parseString(text)).getOrThrow();
    }

    @Test
    void theOldFormKeepsCountAndTag() {
        ItemStack s = json("{\"id\":\"minecraft:stick\",\"Count\":5,\"tag\":{\"mine\":3,\"list\":[\"a\",\"b\"]}}");
        assertTrue(s.is(Items.STICK));
        assertEquals(5, s.getCount());
        assertEquals(3, ItemStackNbt.getTag(s).getInt("mine"));
        assertEquals(2, ItemStackNbt.getTag(s).getList("list", 8).size());
    }

    @Test
    void aWrittenBookHasItsPages() {
        ItemStack s = json("{\"id\":\"minecraft:written_book\",\"Count\":1,\"tag\":{\"author\":\"me\",\"title\":\"notes\",\"generation\":3,"
                + "\"pages\":[\"{\\\"text\\\":\\\"one\\\"}\",\"{\\\"text\\\":\\\"two\\\"}\"]}}");
        var tag = ItemStackNbt.getTag(s);
        assertEquals(2, tag.getList("pages", 8).size());
        assertEquals(3, tag.getInt("generation"));
        assertNotNull(s.get(DataComponents.WRITTEN_BOOK_CONTENT));
    }

    @Test
    void theNewFormAndWhatTheLayerWritesAreRead() {
        assertEquals(3, json("{\"id\":\"minecraft:stick\",\"count\":3}").getCount());
        assertEquals(1, json("{\"id\":\"minecraft:stick\"}").getCount());
        ItemStack s = json("{\"id\":\"minecraft:stick\",\"Count\":2,\"tag\":{\"mine\":3}}");
        var codec = LegacyItemStackCodec.legacyCodec();
        var written = codec.encodeStart(NbtOps.INSTANCE, s).getOrThrow();
        assertTrue(ItemStack.matches(s, codec.parse(NbtOps.INSTANCE, written).getOrThrow()));
    }

    @Test
    void aStackIsWrittenAsTheOldVersionWroteIt() {
        var codec = LegacyItemStackCodec.legacyCodec();
        ItemStack s = new ItemStack(Items.STICK, 1);
        assertEquals("{Count:1,id:\"minecraft:stick\"}", codec.encodeStart(NbtOps.INSTANCE, s).getOrThrow().toString());
        ItemStackNbt.getOrCreateTag(s).putInt("mine", 3);
        assertEquals("{Count:1,id:\"minecraft:stick\",tag:{mine:3}}", codec.encodeStart(NbtOps.INSTANCE, s).getOrThrow().toString());
        assertEquals("{Count:0,id:\"minecraft:air\"}", codec.encodeStart(NbtOps.INSTANCE, ItemStack.EMPTY).getOrThrow().toString());
        assertTrue(codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, ItemStack.EMPTY).getOrThrow()).getOrThrow().isEmpty());
    }

    /** A component without an old key stays, and what the mod changed in the old keys counts. */
    @Test
    void whatTheOldFormCannotSayIsWrittenBesideIt() {
        var codec = LegacyItemStackCodec.legacyCodec();
        ItemStack s = new ItemStack(Items.STICK, 2);
        s.set(DataComponents.MAX_STACK_SIZE, 16);
        ItemStackNbt.getOrCreateTag(s).putInt("mine", 3);
        var written = (net.minecraft.nbt.CompoundTag) codec.encodeStart(NbtOps.INSTANCE, s).getOrThrow();
        assertEquals(2, written.getInt("Count"));
        assertEquals(16, written.getCompound("components").getInt("minecraft:max_stack_size"), "where a release before the layer's key reads it");
        assertTrue(ItemStack.matches(s, codec.parse(NbtOps.INSTANCE, written).getOrThrow()));
        written.putInt("Count", 5);
        written.getCompound("tag").putInt("mine", 4);
        ItemStack changed = codec.parse(NbtOps.INSTANCE, written).getOrThrow();
        assertEquals(5, changed.getCount());
        assertEquals(4, ItemStackNbt.getTag(changed).getInt("mine"));
        assertEquals(16, changed.getMaxStackSize());
        written.remove("tag");
        ItemStack bare = codec.parse(NbtOps.INSTANCE, written).getOrThrow();
        assertEquals(java.util.Set.of("mcc$components"), ItemStackNbt.getTag(bare).getAllKeys());
        assertEquals(16, bare.getMaxStackSize());
    }

    @Test
    void airIsEmptyAndAnUnknownItemIsAnError() {
        assertTrue(json("{\"id\":\"minecraft:air\",\"Count\":1}").isEmpty());
        assertTrue(LegacyItemStackCodec.legacyCodec().encodeStart(JsonOps.INSTANCE, ItemStack.EMPTY).isSuccess());
        assertTrue(LegacyItemStackCodec.legacyCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("{\"id\":\"nomod:gone\",\"Count\":1}")).isError());
    }

    /** Under the registry's default name it would be saved as air, over what the mod had there. */
    @Test
    void anItemNeverRegisteredIsAnErrorToWrite() throws Exception {
        var open = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        var never = new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties());
        open.restore();
        ItemStack s = new ItemStack(never, 2);
        assertTrue(LegacyItemStackCodec.legacyCodec().encodeStart(NbtOps.INSTANCE, s).result().isEmpty());
        s.set(DataComponents.MAX_STACK_SIZE, 16);
        assertTrue(LegacyItemStackCodec.legacyCodec().encodeStart(NbtOps.INSTANCE, s).result().isEmpty());
    }
}
