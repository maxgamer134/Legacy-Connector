package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.client.ClientHooks;
import org.junit.jupiter.api.Test;

class ClientCompatSpriteSourceTest {
    private record TestSource(int size) implements SpriteSource {
        @Override
        public void run(ResourceManager resources, Output output) {}

        @Override
        public SpriteSourceType type() {
            return ClientHooks.makeSpriteSourceTypesMap().get(Identifier.parse("legacy_test:validated_sprite"));
        }
    }

    @Test
    void legacyNamespacedIdResolvesThroughTheAtlasCodec() {
        var id = Identifier.parse("legacy_test:custom_sprite");
        var types = ClientHooks.makeSpriteSourceTypesMap();
        MapCodec<SpriteSource> codec = MapCodec.unit((SpriteSource) null);
        try {
            var type = ClientCompat.registerSpriteSource(id.toString(), codec.codec());
            assertSame(type, SpriteSources.TYPE_CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(id.toString())).getOrThrow());
        } finally {
            types.remove(id);
        }
    }

    @Test
    void legacyValidatedCodecReadsAndWritesNestedAtlasEntries() {
        var id = Identifier.parse("legacy_test:validated_sprite");
        var types = ClientHooks.makeSpriteSourceTypesMap();
        Codec<TestSource> codec = Codec.intRange(1, 64).fieldOf("output_size").xmap(TestSource::new, TestSource::size).codec();
        codec = MiddleCompat.validate(codec, com.mojang.serialization.DataResult::success);
        var entry = JsonParser.parseString("""
                {"type":"legacy_test:validated_sprite","value":{"output_size":32}}
                """);
        try {
            ClientCompat.registerSpriteSource(id.toString(), codec);
            SpriteSource decoded = SpriteSources.CODEC.parse(JsonOps.INSTANCE, entry).getOrThrow();
            assertEquals(new TestSource(32), decoded);
            assertEquals(entry, SpriteSources.CODEC.encodeStart(JsonOps.INSTANCE, decoded).getOrThrow());
        } finally {
            types.remove(id);
        }
    }

    @Test
    void legacyResourceIdSplitDoesNotValidate() {
        assertArrayEquals(new String[] {"minecraft", "path"}, Round15CommonCompat.decompose("path", ':'));
        assertArrayEquals(new String[] {"minecraft", "path"}, Round15CommonCompat.decompose(":path", ':'));
        assertArrayEquals(new String[] {"example", ""}, Round15CommonCompat.decompose("example:", ':'));
        assertArrayEquals(new String[] {"Example", "a#b"}, Round15CommonCompat.decompose("Example#a#b", '#'));
    }
}