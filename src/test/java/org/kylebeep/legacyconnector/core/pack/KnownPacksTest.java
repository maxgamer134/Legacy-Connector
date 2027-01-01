package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.RepositorySource;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The packs a joining client looks through for files the server need not send (#315): the generated data was built in full there on every join, on the
 * main thread. A client that joins a dedicated server still builds the recipes once, for the tables they fill.
 */
class KnownPacksTest {
    private static final String DATA = "legacyconnector_legacy_data", RECIPES = "legacyconnector_legacy_recipes";

    @BeforeAll
    static void bootstrap() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var built = GeneratedPack.class.getDeclaredField("recipesBuilt");
        built.setAccessible(true);
        built.setBoolean(null, false); // another test of this run may have built it
    }

    private static List<Pack> packs(boolean trusted) {
        List<RepositorySource> sources = new ArrayList<>();
        GeneratedPack.onAddPackFinders(new AddPackFindersEvent(PackType.SERVER_DATA, sources::add, trusted));
        List<Pack> packs = new ArrayList<>();
        for (RepositorySource source : sources) source.loadPacks(packs::add);
        return packs;
    }

    private static List<String> ids(boolean trusted) {
        return packs(trusted).stream().map(Pack::getId).filter(id -> !id.equals(GeneratedPack.LATE_DIMENSIONS)).toList();
    }

    @Test
    void aJoiningClientBuildsTheRecipesOnceAndTheOtherDataNever() {
        AtomicInteger data = new AtomicInteger(), recipes = new AtomicInteger();
        GeneratedPack.addContributor((type, out) -> data.incrementAndGet());
        GeneratedPack.addRecipeContributor((type, out) -> recipes.incrementAndGet());
        AtomicBoolean changed = new AtomicBoolean();
        LegacyRecipeSync.watch(changed::get);

        List<Pack> first = packs(true);
        assertEquals(List.of(RECIPES), first.stream().map(Pack::getId).toList());
        assertEquals(0, recipes.get(), "looking for known packs reads the metadata only");
        first.getFirst().open().close();
        assertEquals(List.of(), ids(true), "the next join");
        changed.set(true);
        assertEquals(List.of(RECIPES), ids(true), "a script changed the recipes");
        changed.set(false);
        assertEquals(List.of(), ids(true));
        assertEquals(1, recipes.get());
        assertEquals(0, data.get());

        assertEquals(List.of(DATA, RECIPES, GeneratedPack.DIMENSIONS), ids(false), "a world's own packs are as before (and one for late sources, which another test class may have added)");
    }
}
