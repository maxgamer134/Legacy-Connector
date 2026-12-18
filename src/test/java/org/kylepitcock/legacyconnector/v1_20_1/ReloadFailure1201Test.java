package org.kylepitcock.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A failed resource reload is put on the translated mod whose code threw, with the reload as its context. */
class ReloadFailure1201Test {
    @Test
    void backsUpSelectionWithoutChangingTheSelectedPacks(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        List<String> packs = List.of("file/broken-assets.zip");
        List<String> incompatible = List.of("file/old-pack.zip");
        java.nio.file.Path backup = dir.resolve(".legacyconnector/packs.json");
        ReloadFailure1201.backupPacks(backup, "somemod", packs, incompatible);
        var saved = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(backup)).getAsJsonObject();
        assertEquals(packs.get(0), saved.getAsJsonArray("resourcePacks").get(0).getAsString());
        assertEquals(incompatible.get(0), saved.getAsJsonArray("incompatibleResourcePacks").get(0).getAsString());
        assertEquals("somemod", saved.get("failureOwner").getAsString());
        assertEquals(List.of("file/broken-assets.zip"), packs);
    }

    @Test
    void theFailureGoesToTheModThatThrewWithTheReloadAsContext() {
        List<Object[]> seen = new ArrayList<>();
        Throwable failure = new java.util.concurrent.CompletionException(new IncompatibleClassChangeError("Found interface a.Bone, but class was expected"));

        String mod = ReloadFailure1201.report(failure, (t, context) -> {
            seen.add(new Object[] {t, context});
            return "somelib";
        });

        assertEquals("somelib", mod);
        assertEquals(1, seen.size());
        assertSame(failure, seen.get(0)[0]);
        assertTrue(((String) seen.get(0)[1]).startsWith("resource reload"), String.valueOf(seen.get(0)[1]));
    }

    @Test
    void aFailureOfNoTranslatedModIsLeftToMinecraft() {
        assertNull(ReloadFailure1201.report(new IllegalStateException("vanilla"), (t, context) -> null));
        assertNull(ReloadFailure1201.report(null, (t, context) -> "never"));
    }
}
