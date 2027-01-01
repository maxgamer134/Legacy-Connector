package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block registered as "rock/slate" has its look in blockstates/rock/slate.json; its modern id is rock_slate. */
class BlockNamesInFolders1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Rock extends Block {
        Rock() {
            super(Material.ROCK);
        }
    }

    @SuppressWarnings("unchecked")
    private static String translated(String registered, String id, Map<String, String> files) throws Exception {
        var field = Assets1122.class.getDeclaredField("JSON_FILES");
        field.setAccessible(true);
        for (var file : files.entrySet()) {
            ((Map<String, Optional<JsonObject>>) field.get(null)).put("assets/folders/blockstates/" + file.getKey() + ".json", Optional.of(JsonParser.parseString(
                    ("{'forge_marker':1,'defaults':{'model':'" + file.getValue() + "'},'variants':{'normal':[{}]}}").replace('\'', '"')).getAsJsonObject()));
        }
        Block block = new Rock();
        block.setRegistryName("folders", registered);
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        for (var m : Assets1122.class.getDeclaredMethods()) {
            if (!m.getName().equals("translate") || m.getParameterCount() != 4) continue;
            m.setAccessible(true);
            var stats = m.getParameterTypes()[3].getDeclaredConstructor();
            stats.setAccessible(true);
            m.invoke(null, block, ResourceLocation.fromNamespaceAndPath("folders", id), out, stats.newInstance());
        }
        return new String(out.get("assets/folders/blockstates/" + id + ".json").get(), StandardCharsets.UTF_8);
    }

    @Test
    void theFileInTheFolderIsRead() throws Exception {
        String json = translated("rock/slate", "rock_slate", Map.of("rock/slate", "minecraft:sponge"));
        assertTrue(json.contains("sponge"), json);
        assertFalse(json.contains("_fallback_"), json);
    }

    @Test
    void theFolderComesBeforeAFileThatOnlyLooksLikeIt() throws Exception {
        String json = translated("ore/tin", "ore_tin", Map.of("ore/tin", "minecraft:sponge", "ore_tin", "minecraft:stone"));
        assertTrue(json.contains("sponge"), json);
    }

    @Test
    void aFileWithoutTheFolderStillServes() throws Exception {
        String json = translated("wood/oak", "wood_oak", Map.of("wood_oak", "minecraft:stone"));
        assertTrue(json.contains("stone"), json);
        assertFalse(json.contains("_fallback_"), json);
    }

    @Test
    void aPlainNameReadsItsPlainFile() throws Exception {
        String json = translated("plain", "plain", Map.of("plain", "minecraft:sponge"));
        assertTrue(json.contains("sponge"), json);
    }
}
