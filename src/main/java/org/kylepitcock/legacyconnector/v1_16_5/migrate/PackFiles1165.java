package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.io.File;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;

/**
 * 1.16's {@code new FilePackResources(file)} (forward stage A1, mc-calls.tsv; 1.21.1 opens a zip through its resources supplier; the folder pack is
 * {@link FolderPackResources1165}). Mods build them to hand to a pack finder; the pack id is the file's name, as 1.16's {@code getName()} answered.
 */
public final class PackFiles1165 {
    private PackFiles1165() {
    }

    static PackLocationInfo location(File file) {
        String name = file.getName();
        return new PackLocationInfo(name, Component.literal(name), PackSource.DEFAULT, Optional.empty());
    }

    /** 1.16's {@code new FilePackResources(file)}: a zip pack. */
    public static FilePackResources zip(File file) {
        return (FilePackResources) new FilePackResources.FileResourcesSupplier(file).openPrimary(location(file));
    }
}
