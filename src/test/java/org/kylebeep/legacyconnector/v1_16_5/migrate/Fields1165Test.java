package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.levelgen.feature.foliageplacers.BlobFoliagePlacer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16 instance fields 1.21.1 holds under another type: a mod's reads get the value, its writes land (they read the default before). */
class Fields1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aWeightIsReadAndWritten() {
        WeightedEntry.IntrusiveBase entry = new WeightedEntry.IntrusiveBase(10) {};
        assertEquals(10, Fields1165.weight(entry));
        Fields1165.setWeight(entry, 3);   // Quark's enchantment matrix lowers a weight
        assertEquals(3, Fields1165.weight(entry));
        assertEquals(3, entry.getWeight().asInt(), "the game sees the new weight");
    }

    @Test
    void aFoliageOffsetIsThePlacersOwnRange() {
        UniformInt offset = UniformInt.of(0, 2);
        assertSame(offset, Fields1165.foliageOffset(new BlobFoliagePlacer(ConstantInt.of(2), offset, 3)), "a uniform offset is the placer's own object");
        UniformInt constant = Fields1165.foliageOffset(new BlobFoliagePlacer(ConstantInt.of(2), ConstantInt.of(1), 3));
        assertEquals(1, constant.minInclusive());
        assertEquals(1, constant.maxInclusive());
    }
}
