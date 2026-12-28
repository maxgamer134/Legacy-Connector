package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.io.InputStream;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import org.junit.jupiter.api.Test;

/** All The Trims puts a trim material per item among the loaded files, as resources of the game's pack: a client asked for the file could not find it. */
class KnownPackEntries1201Test {
    private static final KnownPack GAME = new KnownPack("minecraft", "core", "1.21.1");
    private static final Identifier THERE = Identifier.withDefaultNamespace("trim_material/gold.json");

    private static final PackResources PACK = new PackResources() {
        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier file) {
            return type == PackType.SERVER_DATA && file.equals(THERE) ? InputStream::nullInputStream : null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput out) {}

        @Override
        public Set<String> getNamespaces(PackType type) {
            return Set.of("minecraft");
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> section) {
            return null;
        }

        @Override
        public PackLocationInfo location() {
            return new PackLocationInfo("vanilla", Component.literal("vanilla"), PackSource.BUILT_IN, Optional.of(GAME));
        }

        @Override
        public void close() {}
    };

    @Test
    void anEntryItsPackDoesNotHoldIsSentWithItsContent() {
        Resource resource = new Resource(PACK, InputStream::nullInputStream);
        RegistrationInfo info = new RegistrationInfo(resource.knownPackInfo(), Lifecycle.stable());
        assertSame(info, KnownPackEntries1201.info(THERE, resource, info), "the game's own file is read by the client");
        RegistrationInfo made = KnownPackEntries1201.info(Identifier.withDefaultNamespace("trim_material/stone.json"), resource, info);
        assertTrue(made.knownPackInfo().isEmpty());
        assertSame(info.lifecycle(), made.lifecycle());
    }
}
