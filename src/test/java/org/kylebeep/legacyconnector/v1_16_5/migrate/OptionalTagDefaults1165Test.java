package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 36's optional tag defaults: the tag holds them only when no data pack defines it. */
class OptionalTagDefaults1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        OptionalTagDefaults1165.clear();
    }

    private static final Identifier TAG = Identifier.parse("mymod:fuels");

    @Test
    void anUndefinedOptionalTagTakesItsDefaults() {
        Supplier<Object> stick = () -> Items.STICK;
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of(stick));
        Map<Identifier, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
        List<TagLoader.EntryWithSource> entries = loaded.get(TAG);
        assertEquals(1, entries.size());
        assertEquals("minecraft:stick", entries.get(0).entry().toString());
        assertEquals(OptionalTagDefaults1165.SOURCE, entries.get(0).source());
    }

    @Test
    void aTagTheDataDefinesKeepsTheData() {
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of((Supplier<Object>) () -> Items.STICK));
        Map<Identifier, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        loaded.put(TAG, new ArrayList<>());
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.ITEM), loaded, ArrayList::new);
        assertTrue(loaded.get(TAG).isEmpty(), "an empty data tag stays empty");
    }

    @Test
    void otherRegistriesAreUntouched() {
        OptionalTagDefaults1165.add(Registries.ITEM, TAG, Set.of((Supplier<Object>) () -> Items.STICK));
        Map<Identifier, List<TagLoader.EntryWithSource>> loaded = new HashMap<>();
        OptionalTagDefaults1165.addMissing(Registries.tagsDirPath(Registries.BLOCK), loaded, ArrayList::new);
        assertTrue(loaded.isEmpty());
    }
}
