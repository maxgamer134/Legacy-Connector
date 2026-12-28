package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * {@code Pack.open()} for legacy code. Forge's {@code mod_resources} / {@code mod_data} pack held every mod's files, and mods opened it to read
 * assets on their own (Selene builds a resource manager from the {@code vanilla} and {@code mod_resources} packs to paint Supplementaries' signs).
 * NeoForge's pack of that id is an empty group whose mods are child packs, so such a read found nothing. A group pack opens as one pack over its
 * children, as Forge's delegating pack answered: the first child that has a file serves it.
 */
public final class GroupPacks1201 {
    private GroupPacks1201() {}

    /** {@code pack.open()}: the pack itself, or for a group pack its own files and its children's. */
    public static PackResources open(Pack pack) {
        PackResources own = pack.open();
        List<Pack> children = pack.getChildren();
        if (children == null || children.isEmpty()) return own;
        List<PackResources> opened = new ArrayList<>(children.size());
        for (Pack child : children) opened.add(child.open());
        return new Group(own, opened);
    }

    /** A group pack's files: its children's first, in their order, then its own. */
    static final class Group implements PackResources {
        private final PackResources own;
        private final List<PackResources> children;

        Group(PackResources own, List<PackResources> children) {
            this.own = own;
            this.children = children;
        }

        @Override
        public IoSupplier<InputStream> getRootResource(String... elements) {
            for (PackResources child : children) {
                IoSupplier<InputStream> found = child.getRootResource(elements);
                if (found != null) return found;
            }
            return own.getRootResource(elements);
        }

        @Override
        public IoSupplier<InputStream> getResource(PackType type, Identifier location) {
            for (PackResources child : children) {
                IoSupplier<InputStream> found = child.getResource(type, location);
                if (found != null) return found;
            }
            return own.getResource(type, location);
        }

        @Override
        public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
            Set<Identifier> seen = new java.util.HashSet<>();
            ResourceOutput first = (location, supplier) -> {
                if (seen.add(location)) output.accept(location, supplier);
            };
            for (PackResources child : children) child.listResources(type, namespace, path, first);
            own.listResources(type, namespace, path, first);
        }

        @Override
        public Set<String> getNamespaces(PackType type) {
            Set<String> out = new LinkedHashSet<>(own.getNamespaces(type));
            for (PackResources child : children) out.addAll(child.getNamespaces(type));
            return out;
        }

        @Override
        public <T> T getMetadataSection(MetadataSectionSerializer<T> deserializer) throws IOException {
            return own.getMetadataSection(deserializer);
        }

        @Override
        public PackLocationInfo location() {
            return own.location();
        }

        @Override
        public void close() {
            for (PackResources child : children) child.close();
            own.close();
        }
    }
}
