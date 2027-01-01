package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The features a biome file names by an id of code go where the file has them; one nobody registered is left out and moves nothing. */
class NamedFeatures1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Holder<PlacedFeature> feature() {
        return Holder.direct(new PlacedFeature(null, List.of()));
    }

    @Test
    void eachGoesToItsPlace() {
        NamedFeatures1165 modifier = NamedFeatures1165.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"biome": "m:meadow", "named": [{"step": 6, "at": 0, "feature": "m:nobody"}, {"step": 6, "at": 1, "feature": "m:vein"},
                  {"step": 6, "at": 3, "feature": "m:late"}, {"step": 9, "at": 0, "feature": "m:vein"}]}""")).getOrThrow();
        assertEquals(ResourceLocation.parse("m:meadow"), modifier.biome());
        Holder<PlacedFeature> vein = feature(), late = feature(), first = feature(), second = feature();
        Map<GenerationStep.Decoration, List<Holder<PlacedFeature>>> steps = new EnumMap<>(GenerationStep.Decoration.class);
        steps.put(GenerationStep.Decoration.UNDERGROUND_ORES, new ArrayList<>(List.of(first, second)));
        modifier.insert(step -> steps.computeIfAbsent(step, s -> new ArrayList<>()), id -> switch (id.getPath()) {
            case "vein" -> vein;
            case "late" -> late;
            default -> null;
        });
        same(List.of(vein, first, late, second), steps.get(GenerationStep.Decoration.UNDERGROUND_ORES));
        same(List.of(vein), steps.get(GenerationStep.Decoration.VEGETAL_DECORATION));
    }

    private static void same(List<?> wanted, List<?> is) {
        assertEquals(wanted.stream().map(System::identityHashCode).toList(), is.stream().map(System::identityHashCode).toList());
    }
}
