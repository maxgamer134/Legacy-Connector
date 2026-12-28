package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.io.InputStream;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;

/**
 * 1.16-1.18's {@code new SimpleResource(packName, id, stream, metadataStream)}: a resource a mod made from streams it opened itself (a file of its own
 * folder, a generated page). 1.19 made {@code Resource} a class built from its source pack and suppliers. The resource answers the same stream every
 * time it is opened (1.16's resource held the one stream too), its metadata is read from the metadata stream on first use (none: empty), and its
 * source is an empty pack that carries only the pack name ({@code sourcePackId()}, 1.16's {@code getSourceName()}).
 */
public final class SimpleResource1182 {
    private SimpleResource1182() {}

    public static Resource newResource(String packName, Identifier id, InputStream stream, InputStream metadata) {
        IoSupplier<ResourceMetadata> meta = metadata == null ? ResourceMetadata.EMPTY_SUPPLIER : new IoSupplier<>() {
            private ResourceMetadata read;

            @Override
            public synchronized ResourceMetadata get() throws java.io.IOException {
                if (read == null) read = ResourceMetadata.fromJsonStream(metadata);
                return read;
            }
        };
        return new Resource(new Named(packName == null ? "legacy" : packName), () -> stream, meta);
    }

    /** The source of a 1.19.2 {@code new Resource(packId, stream[, metadata])}: an empty pack carrying the id (forward/1.19.2/mc-calls.tsv). */
    public static PackResources namedPack(String packId) {
        return new Named(packId == null ? "legacy" : packId);
    }

    /** A pack with a name and nothing in it: the source of a resource a mod made itself. */
    private record Named(String name) implements PackResources {
        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
            return null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, PackResources.ResourceOutput output) {
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            return Set.of();
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
            return null;
        }

        @Override
        public PackLocationInfo location() {
            return new PackLocationInfo(name, Component.literal(name), PackSource.BUILT_IN, Optional.empty());
        }

        @Override
        public void close() {
        }
    }
}
