package legacyconnector.v1_20_1.net.minecraftforge.resource;

import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.repository.PackSource;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Forge 1.20.1's {@code PathPackResources}, backed by the NeoForge 1.21.1 secure-jar root.
 *
 * <p>Palladium 4.5.10 wraps this type and reads both {@link #getSource()} and
 * {@link #isBuiltin()} from its parent, so both values must be preserved by this facade.
 */
public class PathPackResources extends net.minecraft.server.packs.PathPackResources {
    /** Forge 1.20.1's logger of this class (mods' mixins into it shadow it). */
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private final Path source;
    private final boolean builtin;
    /** The mod file this pack reads, when it is a mod's own pack (Forge 36-37's {@code ModFileResourcePack}); null otherwise. */
    private net.neoforged.fml.loading.moddiscovery.ModFile modFile;
    /**
     * Forge 1.19.2-1.20.1's index of this pack's files (mods' mixins shadow it). 1.21.1 packs keep no index, so it never caches
     * ({@link ResourceCacheManager#shouldUseCache()}).
     */
    private final ResourceCacheManager cacheManager = new ResourceCacheManager(true, "indexModPackCachesOnThread",
            (packType, namespace) -> resolve(packType.getDirectory(), namespace).toAbsolutePath());

    public PathPackResources(String packId, Path source) {
        this(packId, true, source);
    }

    public PathPackResources(String packId, boolean isBuiltin, Path source) {
        super(new PackLocationInfo(
                packId,
                Component.literal(packId),
                isBuiltin ? PackSource.BUILT_IN : PackSource.DEFAULT,
                Optional.empty()),
                java.util.Objects.requireNonNull(source, "source"));
        this.source = source;
        this.builtin = isBuiltin;
    }

    /** A mod's own pack opened at the location the game asks for (the layer's {@code createPackForMod} for NeoForge's mod packs). */
    public PathPackResources(PackLocationInfo location, boolean isBuiltin, Path source) {
        super(location, java.util.Objects.requireNonNull(source, "source"));
        this.source = source;
        this.builtin = isBuiltin;
    }

    /**
     * Forge 36-37's {@code new ModFileResourcePack(modFile)}: Forge 38 turned the mod file pack into this class (the loader maps the old class here), named
     * after the file as the old pack was, reading the file's jar root.
     */
    public PathPackResources(net.neoforged.fml.loading.moddiscovery.ModFile modFile) {
        this(modFile.getFileName(), true, org.kylebeep.legacyconnector.core.ModFileRoots.of(modFile));
        this.modFile = modFile;
    }

    /** Forge 36-37's {@code ModFileResourcePack.getModFile()}: the mod file of a mod's own pack, null for other packs. */
    public net.neoforged.fml.loading.moddiscovery.ModFile getModFile() {
        return modFile;
    }

    /** Records the mod file of a mod's own pack (the layer's {@code createPackForMod}). */
    public PathPackResources withModFile(net.neoforged.neoforgespi.locating.IModFile file) {
        if (file instanceof net.neoforged.fml.loading.moddiscovery.ModFile mf) this.modFile = mf;
        return this;
    }

    /** Forge's accessor used by legacy mods; returns the actual root containing assets and data. */
    public Path getSource() {
        return source;
    }

    /**
     * Forge 1.20.1's path resolver. Palladium 4.5.10 uses a Mixin invoker for this
     * protected method when wrapping a mod pack. The 1.21.1 vanilla superclass no
     * longer declares it, so the compatibility facade must keep the legacy method
     * on this concrete class for that invoker to bind.
     *
     * <p>Each argument is a path component (and may itself contain slash-separated
     * directories), matching Forge 1.20.1's implementation.
     */
    protected Path resolve(String... paths) {
        Path resolved = getSource();
        for (String path : paths) {
            resolved = resolved.resolve(path);
        }
        return resolved;
    }

    /**
     * Forge 1.19.2's {@code getResource(name)} ({@code PathResourcePack}, renamed to this class in 1.19.3): the stream of the file at
     * {@link #resolve resolve(name)}. Subclasses override it to serve their files another way, calling it for the plain answer.
     */
    protected java.io.InputStream getResource(String name) throws java.io.IOException {
        Path path = resolve(name);
        if (!java.nio.file.Files.exists(path)) throw new java.io.FileNotFoundException("Can't find resource " + name + " at " + getSource());
        return java.nio.file.Files.newInputStream(path, java.nio.file.StandardOpenOption.READ);
    }

    /**
     * Forge 1.19.2's {@code hasResource(name)}: whether the file at {@link #resolve resolve(name)} exists. Subclasses override it (a pack that
     * also answers for a generated {@code pack.mcmeta}) and call it for the plain answer.
     */
    protected boolean hasResource(String name) {
        return java.nio.file.Files.exists(resolve(name));
    }

    /**
     * Whether a subclass overrides {@link #resolve} (Forge 1.19.2-1.20.1 read every file through it: a pack over a jar or an archive maps paths there)
     * or 1.19.2's {@link #getResource(String)}: then this class reads through them, as Forge did. Packs that override neither read through 1.21.1's
     * superclass, which reads the same root.
     */
    private static final ClassValue<Boolean> READS_THROUGH_LEGACY = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != PathPackResources.class; c = c.getSuperclass()) {
                for (java.lang.reflect.Method m : Declared.methods(c)) {
                    if (m.getName().equals("resolve") && java.util.Arrays.equals(m.getParameterTypes(), new Class<?>[] {String[].class})) return true;
                    if (m.getName().equals("getResource") && java.util.Arrays.equals(m.getParameterTypes(), new Class<?>[] {String.class})) return true;
                }
            }
            return false;
        }
    };

    private boolean readsThroughLegacy() {
        return READS_THROUGH_LEGACY.get(getClass());
    }

    /*
     * Forge 1.20.1 declared these on this class (mods' mixins inject into them, and Mixin only finds methods the target declares itself). The 1.21.1 vanilla
     * superclass reads the same root, so each one is the superclass's own answer, unless a subclass maps paths itself (readsThroughLegacy).
     */

    @Override
    public net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream> getRootResource(String... paths) {
        if (!readsThroughLegacy()) return super.getRootResource(paths);
        return legacyFile(String.join("/", paths));
    }

    @Override
    public net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream> getResource(net.minecraft.server.packs.PackType type,
            net.minecraft.resources.Identifier location) {
        if (!readsThroughLegacy()) {
            String path = location.getPath();
            String plain = withoutEmptyParts(path);
            // the path is valid already (only slashes were dropped), so withPath does not throw; an empty rest names no file
            if (plain.isEmpty()) return null;
            return super.getResource(type, plain.equals(path) ? location : location.withPath(plain));
        }
        return legacyFile(String.join("/", getPathFromLocation(type, location)));
    }

    /**
     * A path without its empty parts ({@code /icons/back.png}, {@code gui//icon.png}). Forge's mod packs handed the name to the jar's file system,
     * which drops doubled slashes, so mods' locations with a leading slash found their file; 1.21.1 refuses an empty part as an invalid path.
     */
    static String withoutEmptyParts(String path) {
        if (!path.startsWith("/") && !path.endsWith("/") && !path.contains("//")) return path;
        StringBuilder out = new StringBuilder(path.length());
        for (String part : path.split("/")) {
            if (part.isEmpty()) continue;
            if (out.length() > 0) out.append('/');
            out.append(part);
        }
        return out.toString();
    }

    /** A file read as Forge did: present when {@link #resolve} finds it, opened through {@link #getResource(String)}. */
    private net.minecraft.server.packs.resources.IoSupplier<java.io.InputStream> legacyFile(String name) {
        if (name.contains("..")) return null;
        try {
            if (!java.nio.file.Files.exists(resolve(name))) return null;
        } catch (RuntimeException e) {
            return null;
        }
        return () -> getResource(name);
    }

    @Override
    public void listResources(net.minecraft.server.packs.PackType type, String namespace, String path,
            net.minecraft.server.packs.PackResources.ResourceOutput output) {
        if (!readsThroughLegacy()) {
            super.listResources(type, namespace, path, output);
            return;
        }
        // Forge 1.19.2-1.20.1: walk resolve(type folder, namespace) below the path; metadata files are read beside their file
        Path root = resolve(type.getDirectory(), namespace).toAbsolutePath();
        Path start = root.resolve(path);
        if (!java.nio.file.Files.isDirectory(start)) return;
        try (java.util.stream.Stream<Path> files = java.nio.file.Files.walk(start)) {
            files.filter(java.nio.file.Files::isRegularFile).forEach(file -> {
                String rel = root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                if (rel.endsWith(".mcmeta")) return;
                net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryBuild(namespace, rel);
                if (id == null) {
                    LOGGER.warn("Invalid path in pack: {}:{}, ignoring", namespace, rel);
                    return;
                }
                String name = type.getDirectory() + "/" + namespace + "/" + rel;
                output.accept(id, () -> getResource(name));
            });
        } catch (java.io.IOException | RuntimeException e) {
            LOGGER.warn("Failed to list path {} in pack {}", start, packId(), e);
        }
    }

    @Override
    public java.util.Set<String> getNamespaces(net.minecraft.server.packs.PackType type) {
        if (!readsThroughLegacy()) return super.getNamespaces(type);
        java.util.Set<String> out = new java.util.HashSet<>();
        Path root = resolve(type.getDirectory());
        if (!java.nio.file.Files.isDirectory(root)) return out;
        try (java.util.stream.Stream<Path> dirs = java.nio.file.Files.list(root)) {
            dirs.filter(java.nio.file.Files::isDirectory).forEach(dir -> {
                String name = dir.getFileName().toString().replace(dir.getFileSystem().getSeparator(), "");
                if (net.minecraft.resources.Identifier.isValidNamespace(name)) out.add(name);
            });
        } catch (java.io.IOException | RuntimeException e) {
            LOGGER.warn("Failed to list namespaces of pack {}", packId(), e);
        }
        return out;
    }

    /** Forge 1.20.1's split of a location into path elements: the pack type's folder, the namespace, then the path's parts. */
    private static String[] getPathFromLocation(net.minecraft.server.packs.PackType type, net.minecraft.resources.Identifier location) {
        String[] parts = location.getPath().split("/");
        String[] result = new String[parts.length + 2];
        result[0] = type.getDirectory();
        result[1] = location.getNamespace();
        System.arraycopy(parts, 0, result, 2, parts.length);
        return result;
    }

    /** Retains Forge 1.20.1's explicit builtin flag for wrappers such as Palladium's ModResourcePack. */
    public boolean isBuiltin() {
        return builtin;
    }
}
