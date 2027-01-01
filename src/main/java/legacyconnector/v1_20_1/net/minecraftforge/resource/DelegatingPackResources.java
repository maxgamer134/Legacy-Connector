package legacyconnector.v1_20_1.net.minecraftforge.resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/**
 * Forge 1.20.1's {@code DelegatingPackResources}: one pack made of several, searched in order (the first delegate that has a resource wins; listings and
 * namespaces are merged). Mods subclass it to filter or combine packs (Aether, TaCZ). 1.21.1 has {@code CompositePackResources} for the same job, but its
 * constructor wants a primary pack and its methods are not overridable by a subclass of this shape, so the facade keeps the 1.20.1 constructor and methods.
 */
public class DelegatingPackResources implements PackResources {
    private final String packId;
    private final boolean builtin;
    private final PackMetadataSection packMeta;
    private final List<PackResources> delegates;
    /** Namespace to the packs that have it, as Forge kept them; a mod reads these by reflection to see every pack's copy of a file. */
    private final java.util.Map<String, List<PackResources>> namespacesAssets;
    private final java.util.Map<String, List<PackResources>> namespacesData;

    /** Forge 1.19.2's {@code DelegatingResourcePack(id, name, metadata, packs)} (renamed to this class in 1.19.3): a pack that is not built in. */
    public DelegatingPackResources(String id, String name, PackMetadataSection metadata, List<? extends PackResources> packs) {
        this(id, false, metadata, packs);
    }

    public DelegatingPackResources(String id, boolean isBuiltin, PackMetadataSection metadata, List<? extends PackResources> packs) {
        this.packId = id;
        this.builtin = isBuiltin;
        this.packMeta = metadata;
        this.delegates = new ArrayList<>(packs);
        this.namespacesAssets = byNamespace(PackType.CLIENT_RESOURCES, delegates);
        this.namespacesData = byNamespace(PackType.SERVER_DATA, delegates);
    }

    private static java.util.Map<String, List<PackResources>> byNamespace(PackType type, List<PackResources> packs) {
        java.util.Map<String, List<PackResources>> out = new java.util.HashMap<>();
        for (PackResources pack : packs) {
            for (String namespace : pack.getNamespaces(type)) out.computeIfAbsent(namespace, k -> new ArrayList<>()).add(pack);
        }
        out.replaceAll((namespace, found) -> List.copyOf(found));
        return out;
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... paths) {
        for (PackResources pack : delegates) {
            IoSupplier<InputStream> found = pack.getRootResource(paths);
            if (found != null) return found;
        }
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        for (PackResources pack : delegates) {
            IoSupplier<InputStream> found = pack.getResource(type, location);
            if (found != null) return found;
        }
        return null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        for (PackResources pack : delegates) pack.listResources(type, namespace, path, output);
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> namespaces = new LinkedHashSet<>();
        for (PackResources pack : delegates) namespaces.addAll(pack.getNamespaces(type));
        return namespaces;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) throws IOException {
        if (packMeta != null && serializer.getMetadataSectionName().equals(PackMetadataSection.TYPE.getMetadataSectionName())) return (T) packMeta;
        for (PackResources pack : delegates) {
            T found = pack.getMetadataSection(serializer);
            if (found != null) return found;
        }
        return null;
    }

    /** The 1.20.1 name of the pack (now {@link #packId()}). */
    public String getName() {
        return packId;
    }

    /** Forge's name for the delegates. */
    public java.util.Collection<PackResources> getChildren() {
        return delegates;
    }

    /** The packs searched, in order. */
    public List<PackResources> getDelegates() {
        return delegates;
    }

    @Override
    public PackLocationInfo location() {
        return new PackLocationInfo(packId, Component.literal(packId), builtin ? PackSource.BUILT_IN : PackSource.DEFAULT, Optional.empty());
    }

    @Override
    public void close() {
        for (PackResources pack : delegates) pack.close();
    }
}
