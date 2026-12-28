package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.junit.jupiter.api.Test;

/** Fisk's Heroes: a hero pack installed in a running game brings a domain and a sounds.json the game's resource manager was made without. */
class SoundDefinitionsTest {
    private static final class LivePack extends AbstractPackResources {
        final Set<String> domains = new HashSet<>();
        boolean closed;

        LivePack() {
            super(new PackLocationInfo("test", Component.literal("test"), PackSource.BUILT_IN, Optional.empty()));
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... path) {
            return null;
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
            return id.getPath().equals("sounds.json") && domains.contains(id.getNamespace()) ? () -> new ByteArrayInputStream(new byte[] {'{', '}'}) : null;
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {}

        @Override
        public Set<String> getNamespaces(PackType type) {
            return Set.copyOf(domains);
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    @Test
    void aDomainAPackGotWhileTheGameRunsIsRead() {
        LivePack pack = new LivePack();
        pack.domains.add("fiskheroes");
        ResourceManager game = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of(pack));
        pack.domains.add("sind");
        List<String> read = new ArrayList<>();
        List<String> applied = new ArrayList<>();
        SoundDefinitions.reread(new SimplePreparableReloadListener<List<String>>() {
            @Override
            protected List<String> prepare(ResourceManager manager, ProfilerFiller profiler) {
                for (String domain : manager.getNamespaces()) {
                    if (manager.getResource(Identifier.fromNamespaceAndPath(domain, "sounds.json")).isPresent()) read.add(domain);
                }
                return read;
            }

            @Override
            protected void apply(List<String> found, ResourceManager manager, ProfilerFiller profiler) {
                applied.addAll(found);
            }
        }, game);
        assertEquals(Set.of("fiskheroes", "sind"), Set.copyOf(applied), "read and applied before the call returns");
        assertEquals(false, pack.closed, "the packs stay the game's");
    }
}
