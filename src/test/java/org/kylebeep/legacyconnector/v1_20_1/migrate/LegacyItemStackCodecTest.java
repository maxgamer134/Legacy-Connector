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
        assertEquals(3, ItemStackNbt.getTag(s).getIntOr("mine", 0));
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(ItemStackNbt.getTag(s), "list", 8).size());
    }

    @Test
    void aWrittenBookHasItsPages() {
        ItemStack s = json("{\"id\":\"minecraft:written_book\",\"Count\":1,\"tag\":{\"author\":\"me\",\"title\":\"notes\",\"generation\":3,"
                + "\"pages\":[\"{\\\"text\\\":\\\"one\\\"}\",\"{\\\"text\\\":\\\"two\\\"}\"]}}");
        var tag = ItemStackNbt.getTag(s);
        assertEquals(2, org.kylebeep.legacyconnector.core.OldNbt.list(tag, "pages", 8).size());
        assertEquals(3, tag.getIntOr("generation", 0));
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
    void airIsEmptyAndAnUnknownItemIsAnError() {
        assertTrue(json("{\"id\":\"minecraft:air\",\"Count\":1}").isEmpty());
        assertTrue(LegacyItemStackCodec.legacyCodec().encodeStart(JsonOps.INSTANCE, ItemStack.EMPTY).isSuccess());
        assertTrue(LegacyItemStackCodec.legacyCodec().parse(JsonOps.INSTANCE, JsonParser.parseString("{\"id\":\"nomod:gone\",\"Count\":1}")).isError());
    }
}
