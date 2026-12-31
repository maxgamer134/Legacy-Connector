package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Minecraft 1.19.2's {@code AbstractPackResources} for the mod classes that extend it (forward stage C, mc-classes.tsv): a pack made from a file,
 * whose subclass answers {@code getResource(String path)} and {@code hasResource(String path)} for paths like {@code data/ns/recipes/x.json} and
 * lists with {@code getResources(type, namespace, path, filter)}. 1.21.1's class takes a {@code PackLocationInfo} and wants suppliers and a listing
 * output; this class answers those from the 1.19.2 methods. The 1.19.2 {@code getResource(type, id)} returning a stream is the one of
 * {@link PackResources1192} (a mod subclass overriding it is bridged by mc-bridges.tsv).
 */
public abstract class LegacyAbstractPackResources1192 extends AbstractPackResources
        implements PackResources1192.Has, PackResources1192.Root, PackResources1192.Listing {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Packs1192");

    protected final File file;

    protected LegacyAbstractPackResources1192(File file) {
        this(MiscCompat.packLocation(file.getName(), true), file);
    }

    /** A pack the game found in a pack folder, with the location 1.21.1 gave it. */
    protected LegacyAbstractPackResources1192(net.minecraft.server.packs.PackLocationInfo location, File file) {
        super(location);
        this.file = file;
    }

    // ---- the 1.19.2 shape ------------------------------------------------------------------------------------------------------

    protected abstract InputStream getResource(String path) throws IOException;

    protected abstract boolean hasResource(String path);

    @Override
    public abstract Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter);

    @Override
    public boolean hasResource(PackType type, ResourceLocation id) {
        return hasResource(path(type, id));
    }

    /** 1.19.2's {@code getRootResource(name)}: a file at the pack's root, never a path. */
    @Override
    public InputStream getRootResource(String name) throws IOException {
        if (name.contains("/") || name.contains("\\")) throw new IllegalArgumentException("Root resources can only be filenames, not paths (no / allowed!)");
        return getResource(name);
    }

    /** 1.19.2's {@code getName()}: the file's name (a subclass's own getName is its packId, mc-overrides.tsv). */
    public String getName() {
        return file.getName();
    }

    protected void logWarning(String message) {
        LOG.warn("ResourcePack: ignored non-lowercase namespace: {} in {}", message, file);
    }

    private static String path(PackType type, ResourceLocation id) {
        return type.getDirectory() + "/" + id.getNamespace() + "/" + id.getPath();
    }

    // ---- 1.21.1 ---------------------------------------------------------------------------------------------------------------------

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        // the pack knows data by the old folder names (recipes/, tags/items/)
        return PackPaths1201.get((t, asked) -> {
            String path = path(t, asked);
            return hasResource(path) ? () -> getResource(path) : null;
        }, type, id);
    }

    /**
     * A root file ({@code pack.mcmeta}, {@code pack.png}). 1.19.2 read these through {@code getResource(name)} without asking {@code hasResource}: a pack
     * that serves its metadata from elsewhere (a bundled proxy file) answers false there, so the stream itself is the answer.
     */
    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        String name = String.join("/", path);
        if (hasResource(name)) return () -> getResource(name);
        try (InputStream probe = getResource(name)) {
            return probe == null ? null : () -> getResource(name);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        PackPaths1201.list((t, ns, folder, out) -> {
            Collection<ResourceLocation> ids = getResources(t, ns, folder, id -> true);
            if (ids == null) return;
            for (ResourceLocation id : ids) {
                String file = path(t, id);
                out.accept(id, () -> getResource(file));
            }
        }, type, namespace, path, output);
    }
}
