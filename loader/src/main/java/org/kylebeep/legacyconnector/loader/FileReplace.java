package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Puts a newly written file where an older one stands, also while somebody holds the old one open.
 *
 * <p>Windows refuses an atomic replace of an open file. Our cache jars can be open while they are rewritten: a start-up accelerator notes the jars the last
 * start handed to FML and opens them again before the mods are looked for, and so does a virus scanner or a second game on the same folder. The old file then
 * goes aside under another name (allowed for a file that is open or mapped through NIO) and is deleted now, or by the cache clean-up of a later start.</p>
 */
public final class FileReplace {
    private FileReplace() {}

    /** Moves {@code tmp} to {@code target}, atomically where the file system allows it. */
    public static void replace(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (FileSystemException refused) {
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (FileSystemException stillRefused) {
                if (!Files.isRegularFile(target)) throw stillRefused;
                Path aside = Files.createTempFile(target.toAbsolutePath().getParent(), target.getFileName().toString() + ".", ".held");
                Files.delete(aside);
                Files.move(target, aside);
                Files.move(tmp, target);
                try {
                    Files.deleteIfExists(aside);
                } catch (IOException held) {
                    // not in the cache's keep set: pruneCache deletes it at a later start
                }
            }
        }
    }
}
