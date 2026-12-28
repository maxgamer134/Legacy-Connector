package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/** The paintings of mods written before {@code #minecraft:placeable} (1.19) are in it. */
class Paintings1182Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onlyModsFromBefore119AreAdded() {
        for (String v : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2")) assertTrue(Paintings1182.beforeTheTag(v), v);
        for (String v : List.of("1.19.2", "1.20.1", "1.12.2", "1.1", "")) assertFalse(Paintings1182.beforeTheTag(v), v);
    }

    /** What a mod of 1.14.4 to 1.18.2 assigns to {@code painting.motive} is its own object; two of one size differ only by their place in the registry. */
    @Test
    void aModsOwnPaintingIsFoundInTheWorldByItsId() {
        var key = Registries.PAINTING_VARIANT;
        var world = new MappedRegistry<PaintingVariant>(key, Lifecycle.stable());
        Identifier a = Identifier.parse("motivetest:a"), b = Identifier.parse("motivetest:b");
        PaintingVariant ownA = RoundCompat.newPaintingVariant(16, 16), ownB = RoundCompat.newPaintingVariant(16, 16);
        BuiltinRegistries1192.registerData(key, a, ownA);
        BuiltinRegistries1192.registerData(key, b, ownB);
        for (Identifier id : List.of(a, b)) world.register(ResourceKey.create(key, id), new PaintingVariant(1, 1, id), RegistrationInfo.BUILT_IN);
        assertEquals(a, Members1182.paintingHolder(world, ownA).unwrapKey().orElseThrow().identifier());
        assertEquals(b, Members1182.paintingHolder(world, ownB).unwrapKey().orElseThrow().identifier());
        assertEquals(b, Members1182.paintingHolder(world, new PaintingVariant(1, 1, b)).unwrapKey().orElseThrow().identifier(), "the world's own, by value");
        assertNull(Members1182.paintingHolder(world, new PaintingVariant(3, 3, a)), "one the world does not have");
    }

    @Test
    void aMissingPaintingDoesNotTakeTheTagWithIt() {
        assertEquals("{\"values\":[{\"id\":\"m:a\",\"required\":false}]}", Paintings1182.tag(List.of(Identifier.parse("m:a"))).toString());
    }
}
