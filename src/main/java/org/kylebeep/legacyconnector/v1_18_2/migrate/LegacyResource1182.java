package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;

/**
 * A mod's own resource of 1.18.2, where {@code Resource} was an interface (getLocation, getInputStream, hasMetadata, getMetadata, getSourceName,
 * close) that mods implemented: a resource manager of their own answering from a pack (Selene's dynamic resource packs). 1.19 made it the class
 * of a pack entry. Forward stage B makes a mod class that implemented it (and extended nothing else) extend this class ({@code mc-uninterfaces.txt},
 * {@code StageInterfaces.adopt}), so 1.21.1 code can hold it, and its 1.21.1 methods answer from the mod's:
 * <ul>
 *   <li>{@link #open()} reads {@link #getInputStream()}, {@link #sourcePackId()} is {@link #getSourceName()}, {@link #metadata()} asks
 *   {@link #getMetadata} per section;</li>
 *   <li>the old calls a mod makes on any resource ({@code Resources1182.getLocation}, {@code hasMetadata}, {@code getMetadata}, {@code close}) reach
 *   the mod's own methods for such a resource.</li>
 * </ul>
 * Not covered: {@link #source()} is null (there is no pack object behind it), so code that asks for the pack itself gets nothing; the known-pack info is
 * empty, as for a resource of a mod's own pack.
 */
public abstract class LegacyResource1182 extends Resource {
    protected LegacyResource1182() {
        super(null, () -> {
            throw new FileNotFoundException("legacy resource without a stream");
        });
    }

    // ---- 1.18.2's interface, which the mod's class implements (these are its defaults where it did not)

    public Identifier getLocation() {
        return null;
    }

    public InputStream getInputStream() throws IOException {
        throw new FileNotFoundException(String.valueOf(getLocation()));
    }

    public boolean hasMetadata() {
        return false;
    }

    public <T> T getMetadata(MetadataSectionSerializer<T> serializer) {
        return null;
    }

    public String getSourceName() {
        return "legacy";
    }

    public void close() throws IOException {}

    // ---- 1.21.1's class, answered from the mod's methods

    @Override
    public InputStream open() throws IOException {
        return getInputStream();
    }

    @Override
    public String sourcePackId() {
        return getSourceName();
    }

    @Override
    public Optional<net.minecraft.server.packs.repository.KnownPack> knownPackInfo() {
        return Optional.empty();
    }

    @Override
    public ResourceMetadata metadata() {
        if (!hasMetadata()) return ResourceMetadata.EMPTY;
        return new ResourceMetadata() {
            @Override
            public <T> Optional<T> getSection(MetadataSectionSerializer<T> serializer) {
                return Optional.ofNullable(getMetadata(serializer));
            }
        };
    }
}
