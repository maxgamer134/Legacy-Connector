package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** One file a library cannot read is left out, the others are there. */
class JoinedFilesTest {
    private static final ResourceLocation FILE = ResourceLocation.parse("example:geo/one.geo.json");
    private final Map<Object, Object> read = new HashMap<>();

    private static CompletableFuture<Object> failing(Throwable t) {
        return CompletableFuture.supplyAsync(() -> {
            if (t instanceof Error e) throw e;
            throw (RuntimeException) t;
        });
    }

    @Test
    void aFileThatCannotBeReadIsLeftOut() {
        JoinedFiles.accept(read::put, FILE, failing(new RuntimeException(new java.io.IOException("Cannot deserialize FormatVersion\n at line 2"))));
        ResourceLocation other = ResourceLocation.parse("example:geo/two.geo.json");
        JoinedFiles.accept(read::put, other, CompletableFuture.completedFuture("model"));
        assertEquals(Map.of(other, "model"), read);
    }

    @Test
    void whatIsNoFaultOfAFileGoesOnAsBefore() {
        assertThrows(CompletionException.class, () -> JoinedFiles.accept(read::put, FILE, failing(new NoClassDefFoundError("a/B"))));
        assertThrows(CompletionException.class, () -> JoinedFiles.accept(read::put, "no file", failing(new IllegalStateException("x"))));
        CompletableFuture<Object> cancelled = new CompletableFuture<>();
        cancelled.cancel(false);
        assertThrows(CancellationException.class, () -> JoinedFiles.accept(read::put, FILE, cancelled));
        // the collector's own failure is not the file's
        assertThrows(IllegalStateException.class, () -> JoinedFiles.accept((k, v) -> {
            throw new IllegalStateException("full");
        }, FILE, CompletableFuture.completedFuture("model")));
        assertEquals(Map.of(), read);
    }
}
