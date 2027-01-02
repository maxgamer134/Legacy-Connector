package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The files an old library reads in tasks of their own and collects in one loop (loader {@code JoinedFiles1201}): one it cannot read is left out and named,
 * the others count. Most often it is the file of a mod for the library's successor, which the old library never met in its own game.
 */
public final class JoinedFiles {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Resources");
    private static final Set<String> NAMED = ConcurrentHashMap.newKeySet();

    private JoinedFiles() {}

    /** {@code map.accept(key, file.join())}, unless {@code key} is a file's location and reading that file failed with an exception. */
    public static void accept(BiConsumer<Object, Object> map, Object key, CompletableFuture<?> file) {
        Object read;
        try {
            read = file.join();
        } catch (CompletionException e) {
            // an Error is no fault of the file, and a cancelled task is none of reading: both go on as they did
            if (!(key instanceof ResourceLocation) || !(e.getCause() instanceof Exception)) throw e;
            if (NAMED.add(key.toString())) LOG.warn("{} cannot be read by the library that collects such files, it is left out there and the others are used: {}", key, reason(e));
            return;
        }
        map.accept(key, read);
    }

    private static String reason(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String message = String.valueOf(t.getMessage());
        int line = message.indexOf('\n');
        return t.getClass().getSimpleName() + ": " + (line < 0 ? message : message.substring(0, line));
    }
}
