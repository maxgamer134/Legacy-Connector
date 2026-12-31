package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * A data pack somebody wrote for 1.13 to 1.20.1 ({@code pack_format} up to 15) and put into the world for its mods: the game loads it, but looks for
 * {@code tags/item}, {@code recipe} and {@code loot_table} where the pack has {@code tags/items}, {@code recipes} and {@code loot_tables}, and so read nothing. Its
 * files are found under their old folders, and recipes, loot tables and advancements handed out in 1.21.1's shape, as for a pack of a mod's own
 * ({@link PackPaths1201}). A pack that names a newer version as supported is left alone, and so are all packs of a game without mods of these versions.
 */
public record OldDataPacks1201(Pack.ResourcesSupplier found) implements Pack.ResourcesSupplier {
    /** 1.20 and 1.20.1. */
    private static final int LAST = 15;

    @Override
    public PackResources openPrimary(PackLocationInfo location) {
        return open(found.openPrimary(location));
    }

    @Override
    public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
        return open(found.openFull(location, metadata));
    }

    private static PackResources open(PackResources pack) {
        return Forge1201Runtime.active() ? read(pack) : pack;
    }

    /** The pack itself, or what reads it when it is an old one. */
    static PackResources read(PackResources pack) {
        PackMetadataSection meta;
        try {
            meta = pack.getMetadataSection(PackMetadataSection.TYPE);
        } catch (IOException | RuntimeException e) {
            return pack; // the game reports it
        }
        if (meta == null || meta.packFormat() > LAST || meta.supportedFormats().isPresent() && meta.supportedFormats().get().maxInclusive() > LAST) return pack;
        return new Old(pack);
    }

    private record Old(PackResources pack) implements PackResources {
        @Override
        public IoSupplier<InputStream> getRootResource(String... elements) {
            return pack.getRootResource(elements);
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
            return PackPaths1201.get(pack::getResource, type, location);
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput out) {
            PackPaths1201.list(pack::listResources, type, namespace, path, out);
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return pack.getNamespaces(type);
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> deserializer) throws IOException {
            return pack.getMetadataSection(deserializer);
        }

        @Override
        public PackLocationInfo location() {
            return pack.location();
        }

        @Override
        public boolean isHidden() {
            return pack.isHidden();
        }

        @Override
        public void close() {
            pack.close();
        }
    }
}
