package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** A blockstate or model text with names a mod fills in at run time (GregTech's frames and ores): the mod reads it as it was written. */
class TemplateFilesTest {
    private static final String TEMPLATE = "{\"forge_marker\": 1, \"defaults\": {\"model\": \"m:cube\", \"textures\": {\"side\": \"$TEXTURE$\", \"end\": \"$TEXTURE_TOP$\"}}}";

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void theModsOwnReadGetsTheTextAsItWasWritten() throws Exception {
        var converter = new LegacyResourceConverter();
        converter.accept("assets/m/blockstates/auto/frame.json", bytes(TEMPLATE));
        var out = converter.finish();
        assertArrayEquals(bytes(TEMPLATE), out.get(LegacyResourceConverter.RAW_ROOT + "assets/m/blockstates/auto/frame.json"));
        assertTrue(out.containsKey("assets/m/blockstates/auto/frame.json"));
    }

    /** GTNHLib reads JSON block models in 1.7.10 and asks the atlas for {@code minecraft:blocks/cobblestone}; the game's copy has today's name. */
    @Test
    void aModelOf1710IsKeptAsItsOwnReaderKnowsIt() throws Exception {
        String model = "{\"parent\": \"m:block/generator\", \"textures\": {\"material\": \"minecraft:blocks/cobblestone\"}}";
        String same = "{\"parent\":\"block/cube_all\",\"textures\":{\"all\":\"m:blocks/bone\"}}";
        var converter = new LegacyResourceConverter().keepLaterVanilla(true);
        converter.accept("assets/m/models/block/cobblegen.json", bytes(model));
        converter.accept("assets/m/models/block/bone.json", bytes(same));
        var out = converter.finish();
        assertArrayEquals(bytes(model), out.get(LegacyResourceConverter.RAW_ROOT + "assets/m/models/block/cobblegen.json"));
        assertTrue(new String(out.get("assets/m/models/block/cobblegen.json"), StandardCharsets.UTF_8).contains("minecraft:block/cobblestone"));
        assertFalse(out.containsKey(LegacyResourceConverter.RAW_ROOT + "assets/m/models/block/bone.json"));
        // 1.12.2's own game read these files, and what stands in for it reads the game's copy
        converter = new LegacyResourceConverter().keepLaterVanilla(false);
        converter.accept("assets/m/models/block/cobblegen.json", bytes(model));
        assertFalse(converter.finish().containsKey(LegacyResourceConverter.RAW_ROOT + "assets/m/models/block/cobblegen.json"));
    }

    /** 1.12.2 gave a mod its own file: what was rewritten for the game is kept beside it, a file nothing was changed in is not touched at all. */
    @Test
    void aRewrittenFileIsKeptForTheMod() throws Exception {
        String state = "{\"variants\": {\"normal\": {\"model\": \"m:Cube\"}}}";
        String plain = "{\n  \"parent\": \"block/cube_all\",\n  \"textures\": {\"all\": \"m:block/bone\"}\n}";
        var converter = new LegacyResourceConverter();
        converter.accept("assets/minecraft/blockstates/log.json", bytes(state));
        converter.accept("assets/m/models/block/bone.json", bytes(plain));
        converter.accept("assets/m/blockstates/auto/frame.json", bytes(TEMPLATE));
        var out = converter.finish();
        assertArrayEquals(bytes(state), out.get(LegacyResourceConverter.WRITTEN_ROOT + "assets/minecraft/blockstates/log.json"));
        assertTrue(new String(out.get("assets/minecraft/blockstates/log.json"), StandardCharsets.UTF_8).contains("m:cube"));
        assertArrayEquals(bytes(plain), out.get("assets/m/models/block/bone.json"), "only its line breaks would have changed");
        assertFalse(out.containsKey(LegacyResourceConverter.WRITTEN_ROOT + "assets/m/models/block/bone.json"));
        assertFalse(out.containsKey(LegacyResourceConverter.WRITTEN_ROOT + "assets/m/blockstates/auto/frame.json"), "it is among the originals already");
    }

    @Test
    void otherFilesAreNotKeptTwice() throws Exception {
        assertFalse(LegacyResourceConverter.isTemplate(bytes("{\"parent\": \"m:item/internal/x$from_item(m:x)\"}")));
        var converter = new LegacyResourceConverter();
        converter.accept("assets/m/blockstates/plain.json", bytes("{\"variants\": {\"normal\": {\"model\": \"m:Cube\"}}}"));
        assertFalse(converter.finish().containsKey(LegacyResourceConverter.RAW_ROOT + "assets/m/blockstates/plain.json"));
    }
}
