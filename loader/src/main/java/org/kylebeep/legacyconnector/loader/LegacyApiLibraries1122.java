package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads classes from user-supplied 1.12.2 API jars without running the old mod alongside its native replacement. */
public final class LegacyApiLibraries1122 {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    public static List<SideBySide.Unit> discover(Path modsDir, Path workDir, Set<String> modern, List<LegacyJar> jars) throws IOException {
        return discover(modsDir, workDir, modern, jars, Set.of());
    }

    /** As above; the jars of {@code donorSources} only lend classes to a provider ({@link LegacyApiDonors}) and are left alone. */
    /** Jars outside {@code mods/1.12.2/api/} that serve as API libraries where they are (a pack's files are never moved). */
    private static final Set<Path> IN_PLACE = new java.util.concurrent.ConcurrentSkipListSet<>();

    /** Serves a 1.12.2 mod jar that is not run (a native mod replaces it) as an API library from where it is. */
    public static void addInPlace(Path jar) {
        if (jar != null) IN_PLACE.add(jar.toAbsolutePath().normalize());
    }

    /** Whether a jar of that file name part is an API library (in the api folder or in place). */
    public static boolean holdsInPlace(String namePart) {
        String part = namePart.toLowerCase(java.util.Locale.ROOT);
        return IN_PLACE.stream().anyMatch(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).contains(part));
    }

    /** Forgets the in-place libraries of an earlier discovery (the locator runs once per launch; tests run it several times). */
    public static void clearInPlace() {
        IN_PLACE.clear();
    }

    public static List<SideBySide.Unit> discover(Path modsDir, Path workDir, Set<String> modern, List<LegacyJar> jars, Set<Path> donorSources) throws IOException {
        Path dir = modsDir.resolve("1.12.2/api");
        List<Path> candidates = new ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (var paths = Files.list(dir)) {
                candidates.addAll(paths.filter(p -> p.getFileName().toString().endsWith(".jar")).sorted().toList());
            }
        }
        candidates.addAll(IN_PLACE);
        if (candidates.isEmpty()) return List.of();
        Files.createDirectories(workDir);
        List<SideBySide.Unit> units = new ArrayList<>();
        for (Path path : candidates) {
            if (donorSources.contains(path.toAbsolutePath().normalize())) continue;
            try {
                add(path, workDir, modern, jars, units);
            } catch (IOException | RuntimeException e) {
                LOG.warn("Legacy Connector: skipping API library {}: {}", ArchivePaths.shown(path), e.toString());
            }
        }
        return units;
    }

    private static void add(Path path, Path workDir, Set<String> modern, List<LegacyJar> jars, List<SideBySide.Unit> units) throws IOException {
        LegacyJar source = LegacyJarInspector.inspect(path);
        if (source == null || source.version != LegacyVersion.V1_12_2 || !source.hasMods()) {
            LOG.warn("Legacy Connector: {} is not a Forge 1.12.2 mod with an identifiable API package", ArchivePaths.shown(path));
            return;
        }
        String id = source.mods.getFirst().modernId();
        String nativeId = LibraryBridges.alias(id);
        boolean duplicate = units.stream().anyMatch(u -> u.modId().equals(id))
                || jars.stream().anyMatch(j -> j.version == source.version && j.mods.stream().anyMatch(m -> m.modernId().equals(id)));
        // the provider: a native mod of that id, or a legacy jar of another version that stands in for it (Tinkers' Construct 1.7.10 for
        // the 1.12.2 add-ons' Tinkers API)
        boolean provided = modern.contains(nativeId)
                || jars.stream().anyMatch(j -> j.version != source.version && j.hasMods() && j.mods.stream().anyMatch(m -> m.modernId().equals(nativeId)));
        if (!provided || duplicate) {
            LOG.warn("Legacy Connector: skipping {} API: provider {} present={}, legacy copy present={}", id, nativeId, provided, duplicate);
            return;
        }
        Set<String> roots = new TreeSet<>();
        for (var mod : source.mods) {
            int split = mod.mainClass.lastIndexOf('/');
            if (split <= 0) throw new IOException("main class has no package: " + mod.mainClass);
            roots.add(mod.mainClass.substring(0, split));
        }
        // Forge APIs are often published in packages beside (not beneath) the @Mod entrypoint package.
        // Those classes still belong to the declared API library and callers need the same side-by-side
        // relocation as classes under the mod's main package.
        for (String[] api : source.apis) {
            if (api.length > 3 && api[3] != null && !api[3].isBlank()) {
                roots.add(api[3].replace('.', '/'));
            }
        }
        if (units.stream().flatMap(u -> u.roots().stream()).anyMatch(a -> roots.stream().anyMatch(b -> a.equals(b) || a.startsWith(b + "/") || b.startsWith(a + "/")))) {
            throw new IOException("overlapping API package roots " + roots);
        }
        Path jarPath = workDir.resolve(id + "-legacy-api.jar");
        Path tmp = Files.createTempFile(workDir, id + "-api-", ".tmp");
        try {
            try (ZipFile zip = new ZipFile(path.toFile()); ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tmp))) {
                Set<String> written = new java.util.HashSet<>();
                ArchiveBudget budget = new ArchiveBudget();
                for (var entry : zip.stream().filter(e -> e.getName().endsWith(".class")).toList()) {
                    try (var in = zip.getInputStream(entry)) {
                        copyClass(entry.getName(), budget.read(in), roots, nativeId, written, out);
                    }
                }
                // FML 1.12's ContainedDeps: jars nested in the mod jar (EnderCore keeps its coremod and mixin plugin in a "-core" jar) are
                // part of the library; the API package's classes there must come along or callers fail with NoClassDefFoundError.
                for (String nested : containedDeps(zip)) {
                    ZipEntry dep = zip.getEntry(nested);
                    if (dep == null) dep = zip.getEntry("META-INF/libraries/" + nested);
                    if (dep == null) continue;
                    try (var in = new java.util.zip.ZipInputStream(zip.getInputStream(dep))) {
                        for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                            if (e.getName().endsWith(".class")) copyClass(e.getName(), budget.read(in), roots, nativeId, written, out);
                        }
                    }
                }
            }
            extractAssets(path, workDir.resolve("assets"));
            if (!Files.exists(jarPath) || Files.mismatch(tmp, jarPath) != -1) {
                FileReplace.replace(tmp, jarPath);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
        LegacyJar api = new LegacyJar(jarPath);
        api.version = source.version;
        // a 1.8.9 to 1.11.2 library has that version's names and signatures: it needs the same tables as the add-ons built against it
        api.sourceVersion = source.sourceVersion;
        api.sourceVersionDetail = source.sourceVersionDetail;
        api.versionEvidence = "original API classes for native " + nativeId;
        jars.add(api);
        units.add(new SideBySide.Unit(source.version, id, id, roots, api.versionEvidence));
        LOG.info("Legacy Connector: isolated {} API packages {} for native {}", id, roots, nativeId);
    }

    private static void copyClass(String name, byte[] bytes, Set<String> roots, String nativeId, Set<String> written, ZipOutputStream out) throws IOException {
        if (roots.stream().noneMatch(root -> name.startsWith(root + "/")) || !written.add(name)) return;
        ZipEntry target = new ZipEntry(name);
        target.setTime(0L);
        out.putNextEntry(target);
        out.write(removeEntrypoints(bytes, nativeId));
        out.closeEntry();
    }

    /** The nested jar names of the manifest's {@code ContainedDeps} attribute (space separated), none when absent. */
    private static List<String> containedDeps(ZipFile zip) throws IOException {
        ZipEntry mf = zip.getEntry("META-INF/MANIFEST.MF");
        if (mf == null) return List.of();
        try (var in = zip.getInputStream(mf)) {
            String deps = new java.util.jar.Manifest(in).getMainAttributes().getValue("ContainedDeps");
            if (deps == null || deps.isBlank()) return List.of();
            return List.of(deps.trim().split("\\s+"));
        }
    }

    /**
     * The API jar's textures, texts and item models, extracted to {@code <work dir>/assets/<ns>/**}: the library itself is classes only
     * and no mod, so no resource pack covers it, but add-ons draw its textures (TAIGA's molten fluids are {@code tconstruct:blocks/fluids/molten_metal}) and show its names.
     * The runtime serves the folder as a pack (GameResourcesFolderPack, "API library textures"). Files already there with the same size are kept.
     */
    private static void extractAssets(Path source, Path assets) throws IOException {
        int written = 0;
        try (ZipFile zip = new ZipFile(source.toFile())) {
            for (var entry : zip.stream().toList()) {
                if (entry.isDirectory()) continue;
                try (var in = zip.getInputStream(entry)) {
                    written += extractAsset(entry.getName(), entry.getSize(), in, assets);
                }
            }
            // textures of the ContainedDeps jars nested in the library, as its classes
            for (String nested : containedDeps(zip)) {
                ZipEntry dep = zip.getEntry(nested);
                if (dep == null) dep = zip.getEntry("META-INF/libraries/" + nested);
                if (dep == null) continue;
                try (var in = new java.util.zip.ZipInputStream(zip.getInputStream(dep))) {
                    for (ZipEntry e; (e = in.getNextEntry()) != null; ) if (!e.isDirectory()) written += extractAsset(e.getName(), -1, in, assets);
                }
            }
        }
        if (written > 0) LOG.info("Legacy Connector: extracted {} asset file(s) of API library {} for its add-ons", written, source.getFileName());
    }

    /** Item models and {@code materials/} (Tinkers' looks of its materials) are read by the library's own model loaders when an add-on's item is drawn. */
    private static final List<String> EXTRACTED = List.of("textures/", "lang/", "models/item/", "materials/");

    /** One entry: copied when it is in one of the folders above and not already there with the same size; 1 when written. */
    private static int extractAsset(String name, long size, java.io.InputStream in, Path assets) throws IOException {
        if (!name.startsWith("assets/") || name.contains("..")) return 0;
        String rel = name.substring("assets/".length());
        int slash = rel.indexOf('/');
        if (slash <= 0 || EXTRACTED.stream().noneMatch(folder -> rel.startsWith(folder, slash + 1))) return 0;
        Path target = assets.resolve(rel).normalize();
        if (!target.startsWith(assets)) return 0;
        byte[] bytes = in.readAllBytes();
        if (Files.isRegularFile(target) && Files.size(target) == (size >= 0 ? size : bytes.length)) return 0;
        Files.createDirectories(target.getParent());
        Files.write(target, bytes);
        return 1;
    }

    private static byte[] removeEntrypoints(byte[] bytes, String nativeId) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        var node = new org.objectweb.asm.tree.ClassNode();
        reader.accept(new ClassVisitor(Opcodes.ASM9, node) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (descriptor.equals("Lnet/minecraftforge/fml/common/Mod;")
                        || descriptor.equals("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;")
                        || descriptor.equals("Lnet/minecraftforge/common/config/Config;")) return null;
                return super.visitAnnotation(descriptor, visible);
            }
        }, 0);
        org.kylebeep.legacyconnector.loader.transform.compat.TinkersApiBootstrap1122.isolate(nativeId, node);
        // a mod-specific adapter that answers the old API with a native mod: native bridging (experimental.nativeApiLibraries, on by default)
        if (NativeSuccessorApis1122.enabled()) org.kylebeep.legacyconnector.loader.transform.compat.TwilightForestApi1122.isolate(nativeId, node);
        node.accept(writer);
        return writer.toByteArray();
    }
}
