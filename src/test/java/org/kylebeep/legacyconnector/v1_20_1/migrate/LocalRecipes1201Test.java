package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** {@link LocalRecipes1201}: a singleplayer client whose legacy recipe reader fails gets its own server's recipe, as Forge's in-memory connection gave it. */
class LocalRecipes1201Test {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("somemod", "machine/carpets");

    @AfterEach
    void clear() {
        LocalRecipes1201.clear();
    }

    @Test
    void aLocalClientGetsTheRecipeItsServerWrote() {
        Object recipe = new Object();
        LocalRecipes1201.written(ID, recipe, true);
        assertSame(recipe, LocalRecipes1201.fallback(ID, "somemod.Serializer", true, new ArrayIndexOutOfBoundsException(0)));
    }

    @Test
    void aRemoteClientFailsAsOnForge() {
        LocalRecipes1201.written(ID, new Object(), true);
        assertNull(LocalRecipes1201.fallback(ID, "somemod.Serializer", false, new RuntimeException()));
    }

    @Test
    void aDedicatedServerKeepsNothing() {
        LocalRecipes1201.written(ID, new Object(), false);
        assertNull(LocalRecipes1201.fallback(ID, "somemod.Serializer", true, new RuntimeException()));
    }

    @Test
    void anotherIdIsNotAnswered() {
        LocalRecipes1201.written(ID, new Object(), true);
        assertNull(LocalRecipes1201.fallback(Identifier.fromNamespaceAndPath("somemod", "other"), "somemod.Serializer", true, new RuntimeException()));
    }

    /** A reader that catches its own failure and answers null (Mekanism's "Error reading ... recipe from packet") gets the same fallback. */
    @Test
    void aReaderThatAnswersNoRecipeGetsTheServersOnALocalClient() {
        Object recipe = new Object();
        LocalRecipes1201.written(ID, recipe, true);
        assertSame(recipe, LocalRecipes1201.noRecipeRead(ID, "somemod.Serializer", true));
        assertNull(LocalRecipes1201.noRecipeRead(ID, "somemod.Serializer", false), "a remote client: no recipe, as on Forge");
    }

    @Test
    void noServerMeansNotLocal() {
        assertFalse(LocalRecipes1201.localServer());
    }
}
