package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;

/**
 * Registry entries a 1.20.1 mod adds to the files the registry loader found (All The Trims: a trim material per item), as resources it makes itself on the pack of one of
 * the files that are there. 1.20.1 sent every entry's content to the client; 1.21.1 sends only the id of an entry whose pack both sides have, and the client
 * then reads the file from its own copy, which has none: nobody could join. Such an entry is registered without its pack, so its content is sent.
 */
public final class KnownPackEntries1201 {
    private KnownPackEntries1201() {}

    public static RegistrationInfo info(Registry<?> registry, ResourceKey<?> key, Resource resource, RegistrationInfo info) {
        if (info.knownPackInfo().isEmpty() || !org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.needed()) return info;
        return info(FileToIdConverter.json(Registries.elementsDirPath(registry.key())).idToFile(key.identifier()), resource, info);
    }

    static RegistrationInfo info(Identifier file, Resource resource, RegistrationInfo info) {
        return resource.source().getResource(PackType.SERVER_DATA, file) != null ? info : new RegistrationInfo(Optional.empty(), info.lifecycle());
    }
}
