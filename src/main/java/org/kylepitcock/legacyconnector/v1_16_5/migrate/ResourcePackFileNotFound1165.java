package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 1.16's {@code ResourcePackFileNotFoundException} (removed in 1.19.3): a file missing from a resource pack, which mods' own pack implementations
 * throw and catch. Same message as 1.16's.
 */
public class ResourcePackFileNotFound1165 extends FileNotFoundException {
    public ResourcePackFileNotFound1165(File pack, String path) {
        super(String.format(java.util.Locale.ROOT, "'%s' in ResourcePack '%s'", path, pack));
    }
}
