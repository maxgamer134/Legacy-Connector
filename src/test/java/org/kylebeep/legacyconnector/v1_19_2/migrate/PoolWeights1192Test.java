package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A pool made in code gave an element any weight; 1.21.1's file holds 1 to 150. The written pool picks each element as often as the mod's. */
class PoolWeights1192Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static StructureTemplatePool pool(int... weights) {
        List<Pair<StructurePoolElement, Integer>> elements = new ArrayList<>();
        for (int i = 0; i < weights.length; i++) {
            elements.add(Pair.of(StructurePoolElement.single("w1192test:room" + i).apply(StructureTemplatePool.Projection.RIGID), weights[i]));
        }
        return new StructureTemplatePool(Pools1192.fallbackHolder(ResourceLocation.withDefaultNamespace("empty")), elements);
    }

    @Test
    void aPoolWithLargeWeightsIsWrittenAndKeepsItsShares() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("w1192test", "rooms");
        WorldgenData1192.other(Registries.TEMPLATE_POOL, id, pool(3552, 0, 7, 150));
        Map<String, Supplier<byte[]>> out = new TreeMap<>();
        WorldgenData1192.files(out);
        Supplier<byte[]> file = out.get("data/w1192test/worldgen/template_pool/rooms.json");
        assertNotNull(file, "the pool has a file");
        JsonArray elements = JsonParser.parseString(new String(file.get(), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("elements");
        Map<String, Integer> shares = new TreeMap<>();
        elements.forEach(e -> shares.merge(e.getAsJsonObject().getAsJsonObject("element").get("location").getAsString(), e.getAsJsonObject().get("weight").getAsInt(),
                Integer::sum));
        assertEquals(Map.of("w1192test:room0", 3552, "w1192test:room2", 7, "w1192test:room3", 150), shares);
    }

    @Test
    void aPoolThatFitsIsWrittenAsItIs() {
        StructureTemplatePool pool = pool(1, 150);
        assertSame(pool, Pools1192.writable(pool));
    }
}
