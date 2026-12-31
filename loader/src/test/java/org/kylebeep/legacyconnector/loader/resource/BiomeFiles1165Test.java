package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The fields of 1.16 to 1.18.2 biome files that 1.21.1's biome lost, kept for the runtime. */
class BiomeFiles1165Test {
    private static Map<String, byte[]> jar(String... files) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        for (int i = 0; i < files.length; i += 2) m.put(files[i], files[i + 1].getBytes(StandardCharsets.UTF_8));
        return m;
    }

    @Test
    void eachBiomeFileIsALine() {
        byte[] out = BiomeFiles1165.scan(jar(
                "data/m/worldgen/biome/named.json", "{\"category\":\"forest\",\"depth\":0.45,\"scale\":0.3,\"surface_builder\":\"m:from_code\"}",
                "data/m/worldgen/biome/deep/filed.json", "{\"category\":\"nether\",\"depth\":-1,\"scale\":0,\"surface_builder\":\"m:filed\"}",
                "data/m/worldgen/configured_surface_builder/filed.json", "{\"type\":\"m:plateau\",\"config\":{\"top_material\":{\"Name\":\"minecraft:sand\"}}}",
                "data/m/worldgen/biome/grassy.json", "{\"category\":\"plains\",\"depth\":0.1,\"scale\":0.2,\"surface_builder\":\"grass\"}",
                "data/m/worldgen/biome/of1182.json", "{\"category\":\"swamp\",\"temperature\":0.5}",
                "data/m/worldgen/biome/of1192.json", "{\"temperature\":0.5}",
                "data/m/worldgen/biome/broken.json", "{\"category\":",
                "data/minecraft/worldgen/biome/plains.json", "{\"category\":\"plains\",\"depth\":3}"));
        assertEquals(List.of("m:deep/filed\tnether\t-1.0\t0.0\t{\"type\":\"m:plateau\",\"config\":{\"top_material\":{\"Name\":\"minecraft:sand\"}}}",
                "m:grassy\tplains\t0.1\t0.2\t\"minecraft:grass\"",
                "m:named\tforest\t0.45\t0.3\t\"m:from_code\"",
                "m:of1182\tswamp\t\t\t"), new String(out, StandardCharsets.UTF_8).lines().toList());
    }

    @Test
    void aJarWithoutThemHasNoTable() {
        assertNull(BiomeFiles1165.scan(jar("data/m/worldgen/biome/of1192.json", "{\"temperature\":0.5}", "data/m/recipes/a.json", "{\"category\":\"x\"}")));
    }
}
