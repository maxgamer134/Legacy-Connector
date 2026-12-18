package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.Locale;
import java.util.zip.ZipFile;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;
import org.kylepitcock.legacyconnector.loader.shim.ClassInfo;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.kylepitcock.legacyconnector.loader.synth.SynthDemand;
import org.kylepitcock.legacyconnector.loader.synth.SynthJarBuilder;
import org.kylepitcock.legacyconnector.loader.transform.LegacyJarTransformer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entry point of the loader half, discovered by FML as an {@link IModFileCandidateLocator} service.
 *
 * <p>Runs before the built-in mods-folder locator (higher priority), claims every legacy Forge jar in the mods
 * folder via {@link ILaunchContext#addLocated(Path)} so FML does not reject it as "made for an older Forge",
 * translates it into a cached NeoForge jar and submits that instead. The original jar is never modified.</p>
 */
public final class LegacyModLocator implements IModFileCandidateLocator {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    /** Nested runtime (shim) mod inside the distributed loader jar. Absent in development. */
    static final String EMBEDDED_RUNTIME = "/META-INF/legacyconnector/runtime";

    /**
     * 1.12 jars may carry libraries and coremods as nested jars named by the {@code ContainedDeps} manifest attribute (stored under
     * {@code META-INF/libraries/}); Forge unpacked them next to the mods. They are extracted and handled as legacy jars of their own.
     */
    private static void addContainedDeps(Path jarPath, Path nestedDir, List<LegacyJar> legacy, java.util.Set<String> seenNames) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jarPath.toFile())) {
            var entry = zip.getEntry("META-INF/MANIFEST.MF");
            if (entry == null) return;
            String deps;
            try (var in = zip.getInputStream(entry)) {
                deps = new Manifest(in).getMainAttributes().getValue("ContainedDeps");
            }
            if (deps == null || deps.isBlank()) return;
            for (String dep : deps.trim().split("\\s+")) {
                var nested = zip.getEntry("META-INF/libraries/" + dep);
                if (nested == null) nested = zip.getEntry(dep);
                if (nested == null || !seenNames.add(dep.toLowerCase())) continue;
                Files.createDirectories(nestedDir);
                Path target = nestedDir.resolve(dep);
                try (var in = zip.getInputStream(nested)) {
                    Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                LegacyJar jar = LegacyJarInspector.inspect(target);
                if (jar != null) legacy.add(jar);
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not read the contained dependencies of {}", jarPath, e);
        }
    }

    /**
     * Forge 1.20.1 Jar-in-Jar mods are translated by Forge1201Transformer,
     * but they are not separate entries in the top-level legacy jar list.
     * Include their mod IDs in the runtime facade event fan-out so nested
     * mods (for example PalladiumCore) receive the old Forge registration
     * events that their translated code subscribes to.
     */
    static Set<String> nestedForge1201ModIds(LegacyJar parent, Path scanDir) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        try (ZipFile zip = new ZipFile(parent.existing().toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.endsWith(".jar")
                        || !(name.startsWith("META-INF/jarjar/") || name.startsWith("META-INF/jars/"))) {
                    continue;
                }

                Files.createDirectories(scanDir);
                Path nestedPath = Files.createTempFile(scanDir, "legacyconnector-forge1201-modid-", ".jar");
                try {
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, nestedPath, StandardCopyOption.REPLACE_EXISTING);
                    }
                    LegacyJar nested = LegacyJarInspector.inspect(nestedPath);
                    if (nested == null || nested.version != LegacyVersion.V1_20_1) continue;
                    // a copy the translator hosts side by side next to its native build loads under its own id (NestedCopies1201)
                    boolean ownCopy = org.kylepitcock.legacyconnector.loader.transform.NestedCopies1201.decide(parent.existing(), Files.readAllBytes(nestedPath)) != null;
                    for (LegacyModDecl mod : nested.mods) {
                        String id = ownCopy ? SideBySide.newIdFor(mod.modernId(), LegacyVersion.V1_20_1) : mod.fmlId();
                        if (id != null && !id.isBlank()) ids.add(id);
                    }
                } finally {
                    Files.deleteIfExists(nestedPath);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not inspect nested Forge 1.20.1 mod IDs in {}", parent.fileName(), e);
        }
        return ids;
    }

    /** More mod archives than one mod's distribution bundle carries (the mod, its core, a library or two). */
    private static final int MAX_BUNDLE_ARCHIVES = 4;

    /**
     * The number of mod archives inside {@code archive} when it is a collection of mods (no classes of its own and more than {@link #MAX_BUNDLE_ARCHIVES}
     * inner {@code .jar}/{@code .zip}, a modpack zipped into mods/), otherwise 0.
     */
    static int modpackArchiveSize(Path archive) {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            int inner = 0;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String n = e.getName();
                if (e.isDirectory() || n.startsWith("__MACOSX/") || n.startsWith("META-INF/")) continue;
                String lower = n.toLowerCase();
                if (lower.endsWith(".class")) return 0;
                if (lower.endsWith(".jar") || lower.endsWith(".zip")) inner++;
            }
            return inner > MAX_BUNDLE_ARCHIVES ? inner : 0;
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    /**
     * A bundle: an archive with no classes of its own whose entries (any depth, outside META-INF) include mod archives ({@code .jar}/{@code .zip}
     * that inspect as legacy mods). One level only. The inner archives are copied to {@code nestedDir} as {@code <bundle>-<inner>} (content hash of
     * the copy keys the translation cache, so an updated bundle re-translates). Empty when the archive is not a bundle.
     */
    public static List<Path> bundledMods(Path archive, Path nestedDir) {
        List<Path> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            List<ZipEntry> inner = new ArrayList<>();
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String n = e.getName();
                if (e.isDirectory() || n.startsWith("__MACOSX/")) continue;
                String lower = n.toLowerCase();
                if (lower.endsWith(".class")) return List.of();
                if (n.startsWith("META-INF/")) continue;
                if (lower.endsWith(".jar") || lower.endsWith(".zip")) inner.add(e);
            }
            String base = archive.getFileName().toString().replaceAll("(?i)[.](zip|jar)$", "");
            for (ZipEntry e : inner) {
                String n = e.getName();
                Files.createDirectories(nestedDir);
                Path target = nestedDir.resolve(base + "-" + n.substring(n.lastIndexOf('/') + 1));
                try (InputStream in = zip.getInputStream(e)) {
                    Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                }
                try {
                    if (LegacyJarInspector.inspect(target) != null) out.add(target);
                    else Files.deleteIfExists(target);
                } catch (IOException | RuntimeException ex) {
                    Files.deleteIfExists(target);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not look for bundled mods in {}", archive, e);
            return List.of();
        }
        return out;
    }

    /**
     * Distribution archives of the 1.6 era carried the mod itself as an archive in a folder named "Put contents into the Mods Folder" next to a
     * server-jar patch (Goblins! Mod: the patch has the classes only, the textures and sounds are in the inner zip). Users unzipped them; this extracts
     * the inner archive and loads that instead of the wrapper. Null when the archive is not such a wrapper.
     */
    private static Path packagedMod(Path archive, Path nestedDir) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String n = e.getName();
                if (e.isDirectory() || !n.matches("(?i)[^/]*mods?[ _-]?folder[^/]*/[^/]+[.](zip|jar)")) continue;
                Files.createDirectories(nestedDir);
                Path target = nestedDir.resolve(archive.getFileName().toString().replaceAll("[.](zip|jar)$", "") + "-" + n.substring(n.lastIndexOf('/') + 1));
                try (var in = zip.getInputStream(e)) {
                    Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                return target;
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not look for a packaged mod in {}", archive, e);
        }
        return null;
    }

    /**
     * A jar of the Forge era that is, or nests under {@code META-INF/jarjar/}, an FML language provider ({@code FMLModType: LANGPROVIDER}: Forge's Kotlin for
     * Forge 4.x, Scala providers). NeoForge 1.21.1's FML has no such type and stops the launch on it. A jar with {@code neoforge.mods.toml} is not taken.
     */
    static boolean forgeLanguageProvider(Path archive) {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) return false;
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (n.equals("META-INF/MANIFEST.MF")) {
                    try (InputStream in = zip.getInputStream(e)) {
                        if (langProviderManifest(in.readAllBytes())) return true;
                    }
                } else if (n.startsWith("META-INF/jarjar/") && n.endsWith(".jar")) {
                    try (InputStream in = zip.getInputStream(e)) {
                        if (nestedLanguageProvider(in.readAllBytes(), 1)) return true;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }

    private static boolean nestedLanguageProvider(byte[] data, int depth) {
        if (depth > 3) return false;
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data))) {
            for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
                String n = e.getName();
                if (n.equals("META-INF/MANIFEST.MF") && langProviderManifest(zin.readAllBytes())) return true;
                if (n.startsWith("META-INF/jarjar/") && n.endsWith(".jar") && nestedLanguageProvider(zin.readAllBytes(), depth + 1)) return true;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }

    private static boolean langProviderManifest(byte[] manifest) throws IOException {
        String type = new java.util.jar.Manifest(new java.io.ByteArrayInputStream(manifest)).getMainAttributes().getValue("FMLModType");
        return type != null && type.strip().equalsIgnoreCase("LANGPROVIDER");
    }

    private static boolean nativeModArchive(Path archive) {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            return zip.getEntry("META-INF/neoforge.mods.toml") != null
                    || zip.getEntry("META-INF/mods.toml") != null
                    || zip.getEntry("fabric.mod.json") != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static void submitSplitPackages(
            SplitPackageResolver.Outcome split,
            List<Path> inputs,
            Map<Path, Path> overlayOriginals,
            List<Path> nativeModArchives,
            ILaunchContext context,
            IDiscoveryPipeline pipeline,
            Set<Path> keep) {
        for (Path archive : nativeModArchives) context.addLocated(archive);
        if (split.sharedLibrary() != null) {
            LOG.info("Legacy Connector: {} packages shared by multiple mod jars were merged into {}",
                    split.sharedPackages().size(), split.sharedLibrary().getFileName());
            if (keep != null) keep.add(split.sharedLibrary());
            pipeline.addPath(split.sharedLibrary(), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
        }
        Map<Path, Path> served = new LinkedHashMap<>();
        for (int i = 0; i < split.jars().size(); i++) {
            Path path = split.jars().get(i);
            if (keep != null) keep.add(path);
            // the stripped copy of a class-only translation keeps its index (SplitPackageResolver copies every entry but moved classes)
            Path original = i < inputs.size() ? overlayOriginals.get(inputs.get(i)) : null;
            if (original != null && OverlayJars.isOverlay(path)) {
                try {
                    // addPath marks its path located (and skips a path located before); addJarContent does not
                    if (!context.addLocated(path)) continue;
                    pipeline.addJarContent(OverlayJars.contents(path, original), ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR)
                            .ifPresent(file -> SingleArchiveResources.record(file, path));
                    served.put(path, original);
                    continue;
                } catch (IOException | RuntimeException e) {
                    LOG.error("Legacy Connector: {} cannot be read together with {}; loading the translated classes alone", path.getFileName(), original, e);
                }
            }
            pipeline.addPath(path, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR)
                    .ifPresent(file -> SingleArchiveResources.record(file, path));
        }
        LoaderFlags.OVERLAY_ORIGINALS.set(OverlayJars.describe(served));
        if (!served.isEmpty()) LOG.info("Legacy Connector: {} translated mod(s) read their unchanged files from the installed jars (class-only cache)", served.size());
    }

    /** Whether {@code original} can serve a class-only translation's files: a regular .jar or .zip file outside the layer's own folder. */
    static boolean overlayable(Path original, Path layerDir) {
        if (original == null || !Files.isRegularFile(original)) return false;
        String name = original.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (!name.endsWith(".jar") && !name.endsWith(".zip")) return false;
        return !original.toAbsolutePath().normalize().startsWith(layerDir);
    }

    /**
     * A cached translation is usable unless it is a class-only one whose original no longer holds the listed files unchanged, or the switch
     * is off (then it is translated again, whole).
     */
    private static boolean overlayUsable(Path translated, Path original, boolean classOnly) {
        if (!OverlayJars.isOverlay(translated)) return true;
        if (!classOnly) return false;
        if (OverlayJars.matches(translated, original)) return true;
        LOG.info("Legacy Connector: {} is translated again: files it reads from {} changed", translated.getFileName(), original.getFileName());
        return false;
    }

    /**
     * A zip or jar whose whole content sits in one top-level folder ("Advanced Survival/mymod/Main.class", "Advanced Survival/assets/...",
     * optionally next to {@code __MACOSX/} or a manifest-only {@code META-INF/}): Forge's archive reader took classes by their package, but
     * assets and mcmod.info under the folder were never found. Repacked here with the folder removed and unpacked to a sibling directory so
     * {@code ModContainer.getSource()} is a real folder for mods that list their own files; returns {@code [unwrappedJar, unpackedDir]} or
     * null when the archive is not shaped like that.
     */
    static Path[] unwrapRootFolder(Path archive, Path nestedDir) {
        String lower = archive.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".zip") && !lower.endsWith(".jar")) return null;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
            String root = null;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                String n = entries.nextElement().getName();
                if (n.startsWith("__MACOSX/") || n.endsWith(".DS_Store")
                        || n.equals("META-INF/") || n.equalsIgnoreCase("META-INF/MANIFEST.MF")) continue;
                int slash = n.indexOf('/');
                if (slash <= 0) return null;
                String top = n.substring(0, slash + 1);
                if (root == null) root = top;
                else if (!root.equals(top)) return null;
            }
            if (root == null || root.equalsIgnoreCase("META-INF/") || root.equals("assets/") || root.equals("mods/") || root.equals("net/") || root.equals("cpw/")) return null;
            // a mod's own package folder is not a wrapper: the folder has to hold the archive's root files (assets, mcmod.info)
            if (zip.getEntry(root + "assets/") == null && zip.getEntry(root + "mcmod.info") == null && zip.getEntry(root + "pack.mcmeta") == null) return null;
            Files.createDirectories(nestedDir);
            String base = archive.getFileName().toString().replaceAll("(?i)[.](zip|jar)$", "");
            Path target = nestedDir.resolve(base + "-unwrapped.jar");
            Path dir = nestedDir.resolve(base + "-dir").normalize();
            Path stampFile = nestedDir.resolve(base + "-unwrapped.stamp");
            String stamp = Files.size(archive) + ":" + Files.getLastModifiedTime(archive).toMillis();
            if (Files.isRegularFile(target) && Files.isDirectory(dir) && Files.isRegularFile(stampFile)
                    && stamp.equals(Files.readString(stampFile).trim())) {
                return new Path[] {target, dir};
            }
            Files.createDirectories(dir);
            try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(Files.newOutputStream(target))) {
                entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String n = e.getName();
                    if (n.startsWith("__MACOSX/") || n.endsWith(".DS_Store") || n.equals(root) || e.isDirectory()) continue;
                    String rel = n.substring(root.length());
                    byte[] bytes;
                    try (var in = zip.getInputStream(e)) {
                        bytes = in.readAllBytes();
                    }
                    out.putNextEntry(new ZipEntry(rel));
                    out.write(bytes);
                    out.closeEntry();
                    Path dest = dir.resolve(rel).normalize();
                    if (dest.startsWith(dir)) {
                        Files.createDirectories(dest.getParent());
                        Files.write(dest, bytes);
                    }
                }
            }
            Files.writeString(stampFile, stamp);
            return new Path[] {target, dir};
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not unwrap the root folder of {}", archive, e);
            return null;
        }
    }

    private static boolean forge1201NoticeLogged;

    /** Forge 1.20.1 support is experimental but on by default; {@code experimental.forge1201=false} (config) or {@code -Dlegacyconnector.forge1201=false} turns it off. */
    /** The jar holds CodeChickenLib's {@code CCRenderState} (its own package or a repackaged copy): static scratch state shared by every renderer built on it. */
    private static boolean sharesStaticRenderState(Path jar) {
        if (jar == null || !java.nio.file.Files.isRegularFile(jar)) return false;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.endsWith("/lib/render/CCRenderState.class")) return true;
            }
        } catch (java.io.IOException | RuntimeException e) {
            // an unreadable jar is reported elsewhere
        }
        return false;
    }

    private static boolean forge1201Enabled(Path modsDir) {
        LoaderFlags.FORGE1201_SOFTLINK.set(Boolean.toString(LibraryBridges.forge1201SoftLinkOn(modsDir)));
        return LibraryBridges.forge1201On(modsDir);
    }

    @Override
    public int getPriority() {
        return 100; // before ModsFolderLocator (0)
    }

    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
        Path gameDir = FMLPaths.GAMEDIR.get();
        org.kylepitcock.legacyconnector.loader.transform.compat.MixinAdmissionPolicy.configure(gameDir);
        org.kylepitcock.legacyconnector.loader.transform.MixinToggleConfigs.configure(gameDir);
        Path modsDir = FMLPaths.MODSDIR.get();
        QUARANTINED = Quarantine.enabled(modsDir) ? Quarantine.read(gameDir, loaderBuildId()) : Map.of();
        Path cacheDir = gameDir.resolve(".legacyconnector").resolve("cache");
        Path coremodEvidence = gameDir.resolve(".legacyconnector").resolve("coremod-transform-evidence.tsv");
        Path coremodRequests = gameDir.resolve(".legacyconnector").resolve("coremod-mixin-requests.tsv");
        LoaderFlags.COREMOD_TRANSFORM_EVIDENCE.clear();
        LoaderFlags.COREMOD_MIXIN_REQUESTS.clear();
        org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.clearNotification();
        try {
            try { Files.deleteIfExists(coremodEvidence); Files.deleteIfExists(coremodRequests); }
            catch (IOException e) { LOG.warn("Cannot remove old coremod proof; it will not be used", e); }
            Files.createDirectories(cacheDir);
            loadDigestStore(gameDir.resolve(".legacyconnector").resolve("jar-digests.txt"));
            currentSide = side();
            Path runtimeJar = extractRuntime(cacheDir);

            LOG.info("Legacy Connector {} (loader) starting", Provenance.translatorVersion());
            Mc125Jars.configure(LibraryBridges.readConfig(modsDir));
            Mc1112Jars.configure(LibraryBridges.readConfig(modsDir));
            Mc172Jars.configure(LibraryBridges.readConfig(modsDir));
            Mc1192Jars.configure(LibraryBridges.readConfig(modsDir));
            Mc1182Jars.configure(LibraryBridges.readConfig(modsDir));
            Mc1171Jars.configure(LibraryBridges.readConfig(modsDir));
            Mc1165Jars.configure(LibraryBridges.readConfig(modsDir));
            // addons' class patches (loader API LegacyClassPatcher): read before any jar is translated, part of each patched jar's cache key
            org.kylepitcock.legacyconnector.loader.transform.AddonClassPatchers.init(modsDir, LibraryBridges.readConfig(modsDir));
            if (Mc125Jars.enabled()) {
                if (org.kylepitcock.legacyconnector.loader.transform.Notch125To147.available()) {
                    LOG.info("Legacy Connector: Minecraft 1.2.5 support is on (alpha; {}=false turns it off): 1.2.5 mods are hosted through the 1.4.7 chain, some load and then do little", Mc125Jars.CONFIG_KEY);
                } else {
                    LOG.info("Legacy Connector: this build has no 1.2.5 name table, so Minecraft 1.2.5 jars are reported as unsupported and not loaded (use a release or nightly build, or build with -Pmappings125)");
                }
            }
            ShimIndex index = loadShimIndex(runtimeJar);
            org.kylepitcock.legacyconnector.loader.audit.LivenessSource liveness = org.kylepitcock.legacyconnector.loader.audit.LivenessSource.load(
                    runtimeJar, LoaderFlags.SHIM_INDEX.get());
            AUDIT_SIDECARS.clear();
            LOG.info("Legacy Connector: shim index has {} legacy API classes", index.size());

            unreadableNotes.clear();
            notSupportedNotes.clear();
            List<LegacyJar> legacy = new ArrayList<>();
            List<Path> nativeModArchives = new ArrayList<>();
            java.util.Set<String> seenNames = new java.util.HashSet<>();
            // FML also loaded mods/<minecraft version>/ (where dependency downloaders such as CodeChickenCore's put
            // CodeChickenLib); a jar present in both places is taken from mods/. These folders are also where jars that ship
            // launcher services (a shaded Mixin, as many 1.12.2 mods have) must go: NeoForge's early scan of mods/ itself
            // loads such jars as launcher services before anything can translate them, and the game stops.
            // mods/b1.7.3/: Beta 1.7.3 ModLoader/Forge mods (BetaJars)
            List<Path> modDirs = List.of(modsDir, modsDir.resolve("1.4.7"), modsDir.resolve("1.5.2"), modsDir.resolve("1.6.4"), modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2"), modsDir.resolve(Mc1112Jars.FOLDER), modsDir.resolve(Mc1165Jars.FOLDER), modsDir.resolve(Mc1171Jars.FOLDER), modsDir.resolve(Mc1182Jars.FOLDER), modsDir.resolve(Mc1192Jars.FOLDER), modsDir.resolve("1.20.1"), modsDir.resolve(BetaJars.FOLDER), modsDir.resolve(Mc125Jars.FOLDER));
            prefetchInspections(modDirs, context);
            for (Path dir : modDirs) {
                if (!Files.isDirectory(dir)) continue;
                try (Stream<Path> files = Files.list(dir)) {
                    for (Path p0 : files.filter(f -> isModArchive(f))
                            .sorted(Comparator.comparing(f -> f.getFileName().toString().toLowerCase())).toList()) {
                        Path p = p0;
                        if (context.isLocated(p) || !seenNames.add(p.getFileName().toString().toLowerCase())) continue;
                        try {
                            Path nestedRoot = gameDir.resolve(".legacyconnector").resolve("nested");
                            int packed = modpackArchiveSize(p);
                            if (packed > 0) {
                                // FML never looked inside a zip for more mods: a whole pack zipped into mods/ (often next to the same
                                // jars unpacked) was ignored, so it is not exploded into a second copy of every mod here either
                                context.addLocated(p);
                                LOG.warn("Legacy Connector: {} is an archive of {} mod files, not a mod; it is not loaded (unpack the mods you want into mods/)",
                                        p.getFileName(), packed);
                                notSupportedNotes.add(p.getFileName() + ": an archive of " + packed + " mod files (a modpack zip?), not a mod; not loaded. Unpack the mods you want into mods/.");
                                continue;
                            }
                            List<Path> bundled = bundledMods(p, nestedRoot);
                            if (!bundled.isEmpty()) {
                                // a distribution archive that only wraps mod archives: each inner mod is its own legacy jar, the outer file is named as its source
                                for (Path inner : bundled) {
                                    LegacyJar innerJar = LegacyJarInspector.inspect(inner);
                                    if (innerJar == null) continue;
                                    innerJar.bundledIn = p.getFileName().toString();
                                    innerJar.notes.add("Unpacked from the bundle " + innerJar.bundledIn);
                                    legacy.add(innerJar);
                                    addContainedDeps(inner, nestedRoot, legacy, seenNames);
                                }
                                continue;
                            }
                            Path packaged = packagedMod(p, nestedRoot);
                            Path unwrappedDir = null;
                            if (packaged == null) {
                                Path[] unwrapped = unwrapRootFolder(p, nestedRoot);
                                if (unwrapped != null) {
                                    packaged = unwrapped[0];
                                    unwrappedDir = unwrapped[1];
                                }
                            }
                            if (packaged == null && forgeLanguageProvider(p)) {
                                // NeoForge 1.21.1's FML has no LANGPROVIDER type: located by NeoForge, such a jar (or one nested in it) stops the whole launch.
                                // Claimed, not moved: FML already holds the file open at this point, so a move fails on Windows.
                                context.addLocated(p);
                                LOG.warn("Legacy Connector: {} is a Forge language provider (FMLModType LANGPROVIDER), which NeoForge 1.21.1 cannot load; it is not loaded."
                                        + " Mods that need it use its NeoForge 1.21.1 build when that is installed.", p.getFileName());
                                notSupportedNotes.add(p.getFileName() + ": Forge language provider (FMLModType LANGPROVIDER); NeoForge 1.21.1 cannot load it, so it is not loaded."
                                        + " Install its NeoForge 1.21.1 build for the mods that need it");
                                continue;
                            }
                            LegacyJar jar = inspectPrefetched(packaged != null ? packaged : p);
                            if (jar != null && !Mc125Jars.enabled() && jar.sourceVersion != LegacyVersion.V1_2_5 && dir.getFileName().toString().equals(Mc125Jars.FOLDER)) {
                                // mods/1.2.5 holds 1.2.5 jars only: with the experiment off they are reported, never half-loaded
                                context.addLocated(p);
                                notSupportedNotes.add(Mc125Jars.reportLine(p.getFileName().toString(), "in mods/" + Mc125Jars.FOLDER));
                                continue;
                            }
                            if (jar != null && jar.sourceVersion == LegacyVersion.V1_7_2 && !Mc172Jars.enabled()) {
                                // Minecraft 1.7.2 support switched off: reported, not loaded
                                context.addLocated(p);
                                notSupportedNotes.add(Mc172Jars.reportLine(p.getFileName().toString(), jar.versionEvidence));
                                continue;
                            }
                            String apiDist = jar == null ? Mc125Jars.takeApiDistribution(packaged != null ? packaged : p) : null;
                            if (apiDist != null) {
                                // the ModLoader / ModLoaderMP / Forge zip itself: the layer provides that API, loading a second copy would only shadow it
                                context.addLocated(p);
                                LOG.warn("Legacy Connector: {} is a {}; Legacy Connector provides that API, so it is not loaded", p.getFileName(), apiDist);
                                notSupportedNotes.add(Mc125Jars.apiDistributionLine(p.getFileName().toString(), apiDist));
                                continue;
                            }
                            String unsupported = jar == null ? Mc125Jars.takeUnsupported(packaged != null ? packaged : p) : null;
                            if (unsupported != null) {
                                // a Minecraft version this layer recognises but does not host yet: reported, never mis-hosted as another version
                                context.addLocated(p);
                                LOG.warn("Legacy Connector: {} is a Minecraft 1.2.5 mod ({}); not loaded{}", p.getFileName(), unsupported, Mc125Jars.enabled() || unsupported.contains("no 1.2.5 name table") ? "" : " (" + Mc125Jars.HOW_TO_ENABLE + ")");
                                notSupportedNotes.add(Mc125Jars.reportLine(p.getFileName().toString(), unsupported));
                                continue;
                            }
                            if (jar == null && packaged == null && MixinOnlyJars.isMixinOnly(p)) {
                                // a legacy mod's mixin-config jar (Solaris's solaris-mixins.jar): no classes, so no version of its own; its
                                // configs go to the jar holding the mixins (MixinOnlyJars.adopt). Claimed so NeoForge's scan of mods/ does not
                                // warn that it is "not a valid mod file".
                                context.addLocated(p);
                                LOG.info("Legacy Connector: {} only declares mixin configs; they are applied with the legacy jar that holds the mixin classes", p.getFileName());
                                continue;
                            }
                            String tweak = jar == null && packaged == null ? MixinOnlyJars.tweakerOnly(p) : null;
                            if (tweak != null) {
                                // a LaunchWrapper tweaker with no Forge mod in it (a 1.x engine patch such as an FPS tweak): there is no
                                // LaunchWrapper to run it on 1.21.1. Claimed so NeoForge's scan of mods/ does not call it "not a valid mod file".
                                context.addLocated(p);
                                LibraryBridges.EngineMod engine = LibraryBridges.engineModNamed(tweak);
                                LOG.info("Legacy Connector: {} is a LaunchWrapper tweaker ({}), not a Forge mod; not loaded{}", p.getFileName(), tweak,
                                        engine != null ? ": " + engine.reason() + (engine.replacement() == null || engine.replacement().isBlank() ? "" : " (use " + engine.replacement() + ")") : "");
                                continue;
                            }
                            if (jar == null && packaged == null && nativeModArchive(p)) nativeModArchives.add(p);
                            if (jar == null && LegacyJarInspector.takeDerivative(p)) {
                                // a translated jar taken out of a cache: only Legacy Connector itself loads those, from its own cache
                                context.addLocated(p);
                                LOG.warn("Legacy Connector: {} is a translated copy of another mod made by Legacy Connector (not an original). "
                                        + "It is not loaded; put the original mod in mods/ instead and Legacy Connector translates it here.", p.getFileName());
                                continue;
                            }
                            if (jar != null && jar.version == LegacyVersion.V1_20_1 && !forge1201Enabled(modsDir)) {
                                if (!forge1201NoticeLogged) {
                                    forge1201NoticeLogged = true;
                                    LOG.info("Legacy Connector: Forge 1.20.1 mods (such as {}) are left alone: experimental.forge1201=false in config/legacyconnector.properties turns that support off. "
                                            + "Remove the line (or set it to true) to load them.", p.getFileName());
                                }
                                continue;
                            }
                            if (jar != null && jar.version != null && dir.equals(modsDir) && autoSortMods(modsDir)) {
                                Path moved = moveIntoVersionFolder(p, modsDir, jar.sourceVersion != null ? jar.sourceVersion : jar.version);
                                if (moved != null) {
                                    if (jar.path != null && jar.path.equals(p)) jar.path = moved;
                                    p = moved;
                                }
                            }
                            if (jar != null) {
                                if (unwrappedDir != null) jar.sourceDir = unwrappedDir;
                                legacy.add(jar);
                            }
                            addContainedDeps(p, gameDir.resolve(".legacyconnector").resolve("nested"), legacy, seenNames);
                        } catch (IOException | RuntimeException e) {
                            // a truncated or corrupt archive: skipped with a warning and a report line, the other mods are translated as usual
                            noteUnreadable(p, e);
                        }
                    }
                }
                // legacy mods distributed as a folder (MCHeli): packed into a jar, the legacy container's source stays the folder
                for (Path[] packed : DirectoryMods.pack(dir, gameDir.resolve(".legacyconnector").resolve("dirmods"))) {
                    if (!seenNames.add(packed[0].getFileName().toString().toLowerCase())) continue;
                    try {
                        LegacyJar jar = LegacyJarInspector.inspect(packed[0]);
                        if (jar == null) continue;
                        jar.sourceDir = packed[1];
                        legacy.add(jar);
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("Legacy Connector: could not inspect {}", packed[1], e);
                    }
                }
            }
            // a native mod that backs a legacy mod's API with another mod stays out when the pack holds the real legacy mod
            LegacyApiProviders.standDown(legacy, nativeModArchives, context::addLocated);
            // a provider that takes classes from the user's own copy of the legacy mod (mods/<version>/api/): merged below, once translated
            List<LegacyApiDonors.Donor> donors = LegacyApiDonors.find(modsDir, nativeModArchives);
            for (LegacyApiDonors.Donor d : donors) {
                if (d.source() != null) continue;
                LOG.warn("Legacy Connector: {}", d.missing());
                pipeline.addIssue(ModLoadingIssue.warning("{0}", d.missing()));
            }
            SplitPackageResolver.PackageConflicts moduleConflicts = new SplitPackageResolver.PackageConflicts(List.of(), Set.of());
            SplitPackageResolver.nativeLibraries(nativeModArchives);
            if (runtimeJar != null && !nativeModArchives.isEmpty()) {
                try {
                    moduleConflicts = SplitPackageResolver.findConflicts(runtimeJar, nativeModArchives);
                } catch (IOException e) {
                    LOG.debug("Legacy Connector: could not inspect native mod packages for module conflicts", e);
                }
            }
            if (legacy.isEmpty()) {
                if (runtimeJar == null) return;
                if (moduleConflicts.jars().isEmpty()) {
                    pipeline.addPath(runtimeJar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                    return;
                }
                List<Path> moduleJars = new ArrayList<>();
                moduleJars.add(runtimeJar);
                moduleJars.addAll(moduleConflicts.jars());
                try {
                    SplitPackageResolver.Outcome split = SplitPackageResolver.resolve(moduleJars, cacheDir, Set.of(), Set.copyOf(moduleJars));
                    submitSplitPackages(split, moduleJars, Map.of(), moduleConflicts.jars(), context, pipeline, null);
                } catch (IOException e) {
                    LOG.error("Legacy Connector could not resolve packages shared with native mods", e);
                    pipeline.addPath(runtimeJar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                }
                return;
            }
            // active() first (it records the native mods), then the relocation before duplicates are resolved: a 1.12.2 Tinkers beside
            // Tinkers 1.7.10 is an API library, not a second copy loaded side by side
            List<LibraryBridges.Bridge> bridges = LibraryBridges.active(modsDir);
            LegacyApiLibraries1122.clearInPlace();
            org.kylepitcock.legacyconnector.loader.compat.TinkersApiRelocation1122.apply(modsDir, legacy, LibraryBridges.seenModernIds());
            // a 1.12.2 mod a native mod of the same id replaces (experimental.nativeApiLibraries, on by default): its jar is that mod's API library
            NativeSuccessorApis1122.apply(modsDir, legacy, LibraryBridges.seenModernIds(), bridges);
            List<SideBySide.Unit> crossVersionUnits = dropDuplicateMods(legacy, SideBySide.enabled(LibraryBridges.readConfig(modsDir)));
            boolean tinkersReplaced = org.kylepitcock.legacyconnector.loader.compat.TinkersReplaced1710.apply(legacy, LibraryBridges.seenModernIds());
            List<SideBySide.Unit> apiUnits = SideBySide.enabled(LibraryBridges.readConfig(modsDir))
                    ? LegacyApiLibraries1122.discover(modsDir, gameDir.resolve(".legacyconnector/api"), LibraryBridges.seenModernIds(), legacy, LegacyApiDonors.sources(donors))
                    : List.of();
            crossVersionUnits = new ArrayList<>(crossVersionUnits);
            crossVersionUnits.addAll(apiUnits);
            SideBySide.setCurrent(SideBySide.NONE);
            NativeLibraries1201.setIsolated(Set.of());
            Map<LegacyJar, String> sideBySideNotes = Map.of();
            {
                SideBySidePlanner.Result sbs = SideBySidePlanner.plan(legacy, forge1201Enabled(modsDir) ? LibraryBridges.installedModernIds() : Set.of(),
                        LibraryBridges.readConfig(modsDir), crossVersionUnits, j -> LibraryBridges.bridgedBy(j, bridges) != null);
                SideBySide.setCurrent(sbs.plan());
                sideBySideNotes = sbs.notes();
                for (String line : sbs.notes().values()) LOG.info("Legacy Connector:{}", line.stripTrailing());
            }
            {
                // a library jar translated as the fallback is the API its callers link against (not the native build's, see Mc1201Tables)
                Set<String> roots = forge1201Enabled(modsDir) ? NativeLibraries1201.fallbackRoots(legacy, LibraryBridges.installedModernIds()) : Set.of();
                org.kylepitcock.legacyconnector.loader.transform.Mc1201Tables.setFallbackRoots(roots);
                if (!roots.isEmpty()) LOG.info("Legacy Connector: 1.20.1 library jar(s) loaded as the fallback, callers link their own API: {}", roots);
            }
            Map<LegacyJar, String> dependencyNotes = Map.of();
            if (forge1201Enabled(modsDir)) {
                for (String missing : NativeLibraries1201.missing(legacy, LibraryBridges.installedModernIds())) LOG.warn("Legacy Connector: {}", missing);
                dependencyNotes = NativeLibraries1201.dependencyNotes(legacy, LibraryBridges.installedModernIds());
            }
            // Scala, trove, ... are handed to FML only when a legacy mod uses them and nothing else in the pack provides them.
            Set<Path> libraryKeep = new HashSet<>();
            LIBRARY_SKIPS.clear();
            BundledLibraries.Result libraries = BundledLibraries.provide(pipeline, cacheDir,
                    legacy.stream().filter(j -> skipReason(j) == null && LibraryBridges.replacing(j, bridges) == null && LibraryBridges.obsoleteReason(j) == null).toList(),
                    List.of(modsDir, modsDir.resolve("1.4.7"), modsDir.resolve("1.5.2"), modsDir.resolve("1.6.4"), modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2"), modsDir.resolve(Mc1112Jars.FOLDER)), LOADER_DIGEST, libraryKeep);
            LIBRARY_SKIPS.putAll(libraries.unsupported());
            if (forge1201Enabled(modsDir)) {
                Map<LegacyJar, NativeLibraries1201.RefusedDep> refusedDeps = NativeLibraries1201.dependentsOfRefusedDetails(legacy, LibraryBridges.installedModernIds());
                for (Map.Entry<LegacyJar, NativeLibraries1201.RefusedDep> e : refusedDeps.entrySet()) {
                    LIBRARY_SKIPS.put(e.getKey(), e.getValue().reason());
                    LOG.error("Legacy Connector: {} {}", e.getKey().fileName(), e.getValue().reason());
                    pipeline.addIssue(LegacyDependencies.missingDependencyIssue(
                            e.getValue().depId(), e.getValue().ownerName(), "", e.getValue().installHint(), e.getKey().path));
                }
                Map<LegacyJar, Forge1201Holdbacks.Missing> missingLangs = Forge1201Holdbacks.missingLanguageDetails(legacy, nativeJars(modsDir));
                for (Map.Entry<LegacyJar, Forge1201Holdbacks.Missing> e : missingLangs.entrySet()) {
                    LIBRARY_SKIPS.put(e.getKey(), e.getValue().reason());
                    LOG.error("Legacy Connector: {} {}", e.getKey().fileName(), e.getValue().reason());
                    pipeline.addIssue(LegacyDependencies.missingDependencyIssue(
                            e.getValue().depId(), e.getValue().ownerName(), e.getValue().versionRange(), e.getValue().installHint(), e.getKey().path));
                }
                Set<String> nativePresent = new HashSet<>(LibraryBridges.installedModernIds());
                for (LibraryBridges.Bridge b : bridges) if (b.legacyModId() != null) nativePresent.add(b.legacyModId().toLowerCase(java.util.Locale.ROOT));
                Path nestedScan = gameDir.resolve(".legacyconnector").resolve("nested-mod-scan");
                Map<LegacyJar, Forge1201Holdbacks.Missing> unmet = Forge1201Holdbacks.unmetRequiredDetails(legacy,
                        j -> skipReason(j) == null && LibraryBridges.replacing(j, bridges) == null && LibraryBridges.obsoleteReason(j) == null,
                        nativePresent, j -> nestedForge1201ModIds(j, nestedScan), "CLIENT".equals(side()));
                for (Map.Entry<LegacyJar, Forge1201Holdbacks.Missing> e : unmet.entrySet()) {
                    Forge1201Holdbacks.Missing m = e.getValue();
                    LIBRARY_SKIPS.put(e.getKey(), m.reason());
                    LOG.error("Legacy Connector: {} {}", e.getKey().fileName(), m.reason());
                    if (!m.transitive()) {
                        pipeline.addIssue(LegacyDependencies.missingDependencyIssue(
                                m.depId(), m.ownerName(), m.versionRange(), m.installHint(), e.getKey().path));
                    }
                }
            }
            // b1.7.3 mods released as a client and a server build: the build for this side loads
            LIBRARY_SKIPS.putAll(BetaJars.selectBuilds(legacy, side()));
            // Minecraft 1.2.5 mods (opt-in) come the same way
            LIBRARY_SKIPS.putAll(Mc125Builds.select(legacy, side()));
            org.kylepitcock.legacyconnector.loader.transform.Notch125To147.registerSet(legacy.stream().filter(j -> !LIBRARY_SKIPS.containsKey(j)).toList());
            libraryNotes = libraries.notes();
            liteNotes = liteLoaderNotes(List.of(modsDir, modsDir.resolve("1.5.2"), modsDir.resolve("1.6.4"), modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2")));
            LegacyVersion.setBridgedRoots(bridges.stream().map(LibraryBridges.Bridge::apiRoot).toList());
            // a mod that is never loaded (an engine mod, one the pack switched off) is not there: integrations would call its missing classes
            // (Slab Machines extended FastWorkbench's container). Dependencies on it still count as satisfied (obsoleteIds).
            // A client-only mod on a dedicated server is not there either: FML dropped it, so isModLoaded said false and its integrations stayed off
            // (Roots and Mystical World call Just Enough Resources' API when it is loaded).
            List<String> present = new ArrayList<>(legacy.stream().filter(j -> LibraryBridges.obsoleteReason(j) == null && !clientOnlyHere(j)).flatMap(j -> j.mods.stream())
                    .map(m -> m.legacyId).toList());
            // the runtime's copy names each jar's version family ("1.12.2:twilightforest"): a mod of another family counts as loaded for a family
            // only when its API links there (cross-version fit). Untagged entries (bridged libraries, declared APIs) count for every family.
            List<String> presentTagged = new ArrayList<>();
            for (LegacyJar j : legacy) {
                if (LibraryBridges.obsoleteReason(j) != null || clientOnlyHere(j)) continue;
                for (var m : j.mods) presentTagged.add(j.version == null ? m.legacyId : j.version.family().id() + ":" + m.legacyId);
            }
            for (SideBySide.Unit u : apiUnits) {
                present.add(u.modId());
                presentTagged.add(LegacyVersion.V1_12_2.id() + ":" + u.modId());
            }
            if (tinkersReplaced) {
                present.add("TConstruct");
                presentTagged.add("TConstruct");
            }
            for (LibraryBridges.Bridge b : bridges) if (b.legacyModId() != null) present.add(b.legacyModId());
            // APIs a jar declares (@API in a package-info) were mods to FML: @Optional and dependencies name them
            // (Forestry's BuildCraft pipe code is @Optional.Method(modid = "BuildCraftAPI|transport")).
            java.util.Map<String, String> apis = new java.util.LinkedHashMap<>();
            java.util.Set<String> apiPackages = new java.util.LinkedHashSet<>();
            for (LegacyJar j : legacy) for (String[] api : clientOnlyHere(j) ? java.util.List.<String[]>of() : j.apis) {
                apis.putIfAbsent(api[0], api[1] == null ? "" : api[1]);
                apiPackages.add(api[3]);
            }
            present.addAll(apis.keySet());
            for (LibraryBridges.Bridge b : bridges) if (b.legacyModId() != null) presentTagged.add(b.legacyModId());
            presentTagged.addAll(apis.keySet());
            LoaderFlags.LEGACY_APIS.set(apis.entrySet().stream().map(e -> e.getKey() + "@" + e.getValue())
                    .collect(java.util.stream.Collectors.joining(",")));
            LoaderFlags.LEGACY_API_PACKAGES.set(String.join(",", apiPackages));
            // Coremods decide what to strip while the jars are translated, before any mod is registered with the game.
            LoaderFlags.PRESENT_LEGACY_MODS.set(String.join(",", presentTagged));
            // A render library that keeps its state in statics (CodeChickenLib's CCRenderState, also repackaged inside other mods): block, tile entity and item
            // renderers built on it must not run at once, which they do when chunks mesh on worker threads while the render thread draws items.
            if (LoaderFlags.RENDER_LOCK.get() == null) {
                for (LegacyJar j : legacy) {
                    if (skipReason(j) == null && j.version != LegacyVersion.V1_12_2 && j.version != LegacyVersion.V1_20_1 && sharesStaticRenderState(j.path)) {
                        LoaderFlags.RENDER_LOCK.set("true");
                        LOG.info("Legacy Connector: {} has a render library with static state; legacy renderers on the render thread take the capture lock", j.path.getFileName());
                        break;
                    }
                }
            }
            // tools/dev/client-once.sh finds the game to stop by this line (the game's command line is not readable on Windows)
            LOG.info("Legacy Connector: process id {} game directory {}", ProcessHandle.current().pid(), System.getProperty("user.dir"));
            String loaderSwitches = LoaderFlags.nonDefaultSummary();
            if (!loaderSwitches.isEmpty()) LOG.info("Legacy Connector: loader switches set to a non-default value: {}", loaderSwitches);
            // Read by the runtime's Loader.isModLoaded: bridged libraries count as loaded.
            LoaderFlags.BRIDGED_MODS.set(String.join(",", java.util.stream.Stream.concat(bridges.stream().map(LibraryBridges.Bridge::legacyModId),
                    java.util.stream.Stream.of(tinkersReplaced ? "TConstruct" : null)).filter(java.util.Objects::nonNull).toList()));
            if (!bridges.isEmpty()) LOG.info("Legacy Connector: bridging {} to their modern replacements", bridges);
            // Mods whose required dependency is not installed do not run: FML would not have started them either.
            MISSING_DEPENDENCIES.clear();
            {
                List<LegacyJar> checked = legacy.stream().filter(j -> skipReason(j) == null && LibraryBridges.replacing(j, bridges) == null
                        && LibraryBridges.obsoleteReason(j) == null).toList();
                Set<String> have = LegacyDependencies.presentIds(legacy, bridges, LibraryBridges.seenModernIds(), apis.keySet());
                if (tinkersReplaced) have.add("tconstruct");
                // mods a 1.20.1 jar carries in its Jar-in-Jar archives are installed too (a series' core library shipped inside its first module)
                for (LegacyJar j : checked) {
                    if (j.version != LegacyVersion.V1_20_1) continue;
                    for (String id : nestedForge1201ModIds(j, gameDir.resolve(".legacyconnector").resolve("nested-mod-scan"))) have.add(id.toLowerCase(java.util.Locale.ROOT));
                }
                StringBuilder lines = new StringBuilder();
                List<LegacyDependencies.Problem> problems = new ArrayList<>(LegacyDependencies.check(checked, have, bridges, "CLIENT".equals(side())));
                List<Path> allJars = new ArrayList<>(legacy.stream().map(LegacyJar::existing).toList());
                allJars.addAll(nativeJars(modsDir));
                problems.addAll(MissingLegacyApi.check(checked, LegacyDependencies.presentIds(legacy, bridges, Set.of(), apis.keySet()), LibraryBridges.seenModernIds(), allJars,
                        c -> index.contains("legacyconnector/v1_12_2/" + c) || index.contains("legacyconnector/v1_7_10/" + c), donors));
                for (LegacyDependencies.Problem p : problems) {
                    LegacyJar owner = checked.stream().filter(j -> j.mods.contains(p.mod())).findFirst().orElse(null);
                    if (p.fatal()) {
                        LOG.error("Legacy Connector: {}", p.message());
                        // Standard NeoForge missing-dependency error screen (fml.modloadingissue.missingdependency), matching native mods.
                        pipeline.addIssue(LegacyDependencies.missingDependencyIssue(p, owner));
                        MISSING_DEPENDENCIES.computeIfAbsent(owner, k -> new ArrayList<>()).add(p.message());
                        lines.append(p.mod().legacyId).append("\t").append(p.message()).append("\n");
                    } else {
                        LOG.warn("Legacy Connector: {}", p.message());
                        if (owner != null) owner.notes.add(p.message());
                    }
                }
                LoaderFlags.MISSING_DEPENDENCIES.set(lines.toString());
                warnOptionalMods(checked, LibraryBridges.seenModernIds(), modsDir, pipeline);
            }
            String side = side();
            LegacyJarTransformer transformer = new LegacyJarTransformer(index, LegacyModLocator.class.getClassLoader()).presentMods(present).side(side);
            // class-only cache: the user's jar serves the files the translation takes over unchanged (not for donors, whose classes are copied
            // elsewhere, nor for a jar that itself lives in the layer's folder: an unpacked folder mod, a nested jar)
            final boolean classOnly = OverlayJars.enabled(modsDir);
            final Path layerDir = cacheDir.getParent().toAbsolutePath().normalize();
            if (classOnly) transformer.overlays((jar0, out0) -> !out0.getFileName().toString().startsWith("donor-") && overlayable(jar0.existing(), layerDir));
            // Legacy coremods' class transformers, loaded on the first cache miss (only then is anything translated).
            List<LegacyJar> loading = legacy.stream()
                    .filter(j -> skipReason(j) == null && LibraryBridges.replacing(j, bridges) == null && LibraryBridges.obsoleteReason(j) == null).toList();
            transformer.accessTransformers(org.kylepitcock.legacyconnector.loader.transform.LegacyAccessTransformers.of(loading));
            // The runtime wires the Forge 1.20.1 facades (events, capabilities, networking) for translated
            // mods and translated Forge 1.20.1 mods nested in their Jar-in-Jar archives.
            Set<String> forge1201Mods = new java.util.LinkedHashSet<>();
            Set<String> nestedForge1201Mods = new java.util.LinkedHashSet<>();
            List<String> forge1201Sources = new ArrayList<>(); // id=version of the jars of an older version on the 1.20.1 pipeline
            Path nestedModScanDir = gameDir.resolve(".legacyconnector").resolve("nested-mod-scan");
            for (LegacyJar jar : loading) {
                if (jar.version != LegacyVersion.V1_20_1) continue;
                for (LegacyModDecl mod : jar.mods) {
                    String id = mod.fmlId();
                    if (id != null && !id.isBlank()) {
                        forge1201Mods.add(id);
                        if (jar.sourceVersion != null && jar.sourceVersion != LegacyVersion.V1_20_1) forge1201Sources.add(id + "=" + jar.sourceVersion.id());
                    }
                }
                Set<String> nestedIds = nestedForge1201ModIds(jar, nestedModScanDir);
                nestedForge1201Mods.addAll(nestedIds);
            }
            forge1201Mods.addAll(nestedForge1201Mods);
            LoaderFlags.FORGE1201_MODS.set(String.join(",", forge1201Mods));
            LoaderFlags.FORGE1201_SOURCES.set(String.join(",", forge1201Sources));
            Quarantine.writeLoaded(gameDir, loading, loaderBuildId());
            for (LegacyJar jar : legacy) {
                Quarantine.Entry q = Quarantine.matching(QUARANTINED, jar, currentSide);
                if (q == null) continue;
                String text = q.reason().startsWith(Quarantine.CLIENT_ONLY)
                        ? "{0} was left out: it is a client-only mod (" + q.reason().substring(Quarantine.CLIENT_ONLY.length()) + ")."
                        : "{0} was left out because " + Quarantine.leftOutText(q) + ".";
                LOG.warn("Legacy Connector: {}", text.replace("{0}", jar.fileName()));
                if ("CLIENT".equals(side())) pipeline.addIssue(ModLoadingIssue.warning(text, jar.fileName()));
            }
            if (!nestedForge1201Mods.isEmpty()) {
                LOG.info("Legacy Connector: Forge 1.20.1 facade event routing includes nested mod IDs: {}", nestedForge1201Mods);
            }
            // The hooks legacy coremods put into Minecraft's own classes, one list per Minecraft version (CoremodHookScan; read by the run time's CoremodSites)
            Map<String, Path> coremodHooks = new LinkedHashMap<>();
            for (String mc : List.of("1.7.10", "1.6.4", "1.5.2", "1.4.7", "1.12.2")) coremodHooks.put(mc, cacheDir.resolve("coremod-hooks-" + mc + ".txt"));
            LoaderFlags.COREMOD_HOOKS.set(coremodHooks.values().stream().map(Path::toString).collect(java.util.stream.Collectors.joining(java.io.File.pathSeparator)));
            // One coremod class loader per API flavour (1.7.10; 1.6.4 and 1.5.2; 1.12.2), loaded on the first class of a jar that uses it.
            var coremods = new java.util.EnumMap<LegacyVersion, org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers>(LegacyVersion.class);
            boolean captureThaumcraftFix = org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.eligible(loading);
            Map<Path, Path> proofOwners = new LinkedHashMap<>();
            Set<Path> rebuiltCoremodTargets = new HashSet<>();
            Set<String> otherModTargets = java.util.concurrent.ConcurrentHashMap.newKeySet();
            // the loaded transformer sets, readable without the lock: a class already run (the hierarchy scan read it) is answered from there
            var coremodsReady = new java.util.concurrent.ConcurrentHashMap<LegacyVersion, org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers>();
            transformer.patcher((jar, name, bytes) -> {
                if (!org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.supports(jar.version)) return bytes;
                LegacyVersion api = org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.apiFor(jar.version);
                var ready = coremodsReady.get(api);
                if (ready != null) {
                    byte[] known = ready.remembered(name, bytes);
                    if (known != null) {
                        if (known != bytes && (jar.coreModClass == null || jar.coreModClass.isBlank()) && otherModTargets.add(jar.fileName())) {
                            LOG.info("Legacy Connector: a legacy coremod of this mod set changes classes of {} (first: {}); its added members are part of the translated jar", jar.fileName(), name.replace('/', '.'));
                        }
                        return known;
                    }
                }
                // Legacy coremod transformers keep their own state and were written for one thread: one class at a time.
                synchronized (coremods) {
                    var transformers = coremods.get(api);
                    if (transformers == null) {
                        if (captureThaumcraftFix && api == LegacyVersion.V1_12_2) {
                            transformers = org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.load(loading, cacheDir, gameDir, side, runtimeJar, api,
                                    null, true, org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence::captureClass,
                                    (plugin, loader) -> org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.captureLate(plugin, loader, present), libraryKeep);
                            transformers.observeOnly(org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.select(loading));
                        } else {
                            transformers = org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.load(loading, cacheDir, gameDir, side, runtimeJar, api,
                                    null, false, className -> true, null, libraryKeep);
                        }
                        coremods.put(api, transformers);
                        coremodsReady.put(api, transformers);
                        // Coremods' hooks in Minecraft's own classes: listed once per translation for the run time (CoremodSites)
                        if (!transformers.isEmpty()) {
                            Set<String> versions = new java.util.TreeSet<>();
                            for (LegacyJar j : loading) {
                                if (j.coreModClass != null && !j.coreModClass.isBlank() && org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.supports(j.version)
                                        && org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.apiFor(j.version) == api) versions.add(j.version.id());
                            }
                            for (String mc : versions) {
                                Path list = coremodHooks.get(mc);
                                if (list == null) continue;
                                Path vanilla = org.kylepitcock.legacyconnector.loader.transform.VanillaJar.find(gameDir, LibraryBridges.readConfig(modsDir), mc);
                                if (vanilla != null) org.kylepitcock.legacyconnector.loader.transform.CoremodHookScan.write(transformers, vanilla,
                                        org.kylepitcock.legacyconnector.loader.transform.ForgeJar.patches(gameDir, LibraryBridges.readConfig(modsDir), mc), list, mc);
                            }
                        }
                    }
                    byte[] patched = transformers.apply(jar.path, name, bytes);
                    // A coremod that extends another mod's class (Logistics Pipes into Thermal Dynamics): the structural change is part of the class from here on, so
                    // the jar's translation, link check and peers see it; the jar's cache entry is keyed by the whole set's digest, which includes the coremod's jar.
                    if (patched != bytes && (jar.coreModClass == null || jar.coreModClass.isBlank()) && otherModTargets.add(jar.fileName())) {
                        LOG.info("Legacy Connector: a legacy coremod of this mod set changes classes of {} (first: {}); its added members are part of the translated jar", jar.fileName(), name.replace('/', '.'));
                    }
                    return patched;
                }
            });
            LegacyModDecl.setFmlIds(fmlIdRenames(loading, legacy, List.of(modsDir, modsDir.resolve("1.4.7"), modsDir.resolve("1.5.2"), modsDir.resolve("1.6.4"), modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2"))));
            if (!LegacyModDecl.fmlIds().isEmpty()) LOG.info("Legacy Connector: mod ids a modern mod also uses; the legacy mods load as {}", LegacyModDecl.fmlIds());
            org.kylepitcock.legacyconnector.loader.meta.ModMetadataGenerator.setLoadedMods(legacy.stream()
                    .filter(j -> skipReason(j) == null && LibraryBridges.replacing(j, bridges) == null && LibraryBridges.obsoleteReason(j) == null)
                    .flatMap(j -> j.mods.stream()).map(LegacyModDecl::fmlId).toList());
            // which era's build of a library is hosted (a Patchouli book goes where the Patchouli that reads it looks: DataConverter1201)
            Map<String, String> hostedVersions = new java.util.HashMap<>();
            for (LegacyJar j : legacy) {
                if (skipReason(j) != null || LibraryBridges.replacing(j, bridges) != null || LibraryBridges.obsoleteReason(j) != null) continue;
                String v = (j.sourceVersion != null ? j.sourceVersion : j.version).id();
                for (LegacyModDecl d : j.mods) hostedVersions.putIfAbsent(d.modernId(), v);
            }
            org.kylepitcock.legacyconnector.loader.meta.ModMetadataGenerator.setHostedVersions(hostedVersions);
            Map<LegacyJar, String> outcomes = new LinkedHashMap<>();
            // the translation-time audits run beside the translations (a big pack's audits took seconds of this thread, one jar after the
            // other); their text joins each jar's outcome once every jar is translated, in the same place of the report as before
            Map<LegacyJar, java.util.concurrent.CompletableFuture<org.kylepitcock.legacyconnector.loader.audit.AuditSidecar.Loaded>> audits =
                    new LinkedHashMap<>();
            List<Path> translated = new ArrayList<>();
            Map<Path, Path> overlayOriginals = new HashMap<>(); // class-only translations: translated jar -> the user's jar serving its unchanged files
            java.util.Set<Path> ownerKeeping = new java.util.HashSet<>(); // 1.4.7 jars: Forestry (and Binnie's mods) look their own jar up by file
            Set<Path> keep = new HashSet<>(libraryKeep);
            if (runtimeJar != null) keep.add(runtimeJar);
            keep.addAll(coremodHooks.values());
            for (Path list : coremodHooks.values()) keep.add(list.resolveSibling(list.getFileName().toString().replace("coremod-hooks-", "coremod-structure-")));
            for (Path list : coremodHooks.values()) keep.add(list.resolveSibling(list.getFileName().toString().replace("coremod-hooks-", "coremod-swaps-")));
            for (LegacyVersion api : List.of(LegacyVersion.V1_7_10, LegacyVersion.V1_6_4, LegacyVersion.V1_12_2)) {
                keep.add(cacheDir.resolve(org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.apiJarName(api)));
            }
            // Mods link against each other (RotaryCraft extends DragonAPI classes), so a jar's translation depends on
            // every legacy jar of its version: that set is part of the cache key, and peers are scanned on a miss.
            var crossVersion = crossVersionPackages(loading, legacy, List.of(modsDir, modsDir.resolve("1.4.7"), modsDir.resolve("1.5.2"), modsDir.resolve("1.6.4"), modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2")));
            if (!crossVersion.modernClashes().isEmpty()) {
                Set<String> pkgs = crossVersion.modernClashes();
                LOG.info("Legacy Connector: {} packages that legacy jars share with modern mods are relocated in the legacy jars: {}",
                        pkgs.size(), pkgs.size() > 12 ? new ArrayList<>(pkgs).subList(0, 12) + " ..." : pkgs);
            }
            if (!crossVersion.isEmpty()) {
                transformer.crossVersion(crossVersion);
                for (LegacyVersion v : LegacyVersion.values()) {
                    Set<String> pkgs = crossVersion.relocated(v);
                    if (!pkgs.isEmpty()) LOG.info("Legacy Connector: {} packages that {} jars share with another legacy version are relocated in its jars: {}",
                            pkgs.size(), v.id(), pkgs.size() > 12 ? new ArrayList<>(pkgs).subList(0, 12) + " ..." : pkgs);
                }
            }
            Map<LegacyVersion, Set<String>> bundledElsewhere = classesOfOtherVersions(legacy);
            transformer.bundledByOtherVersions(bundledElsewhere);
            // which other-version mods each version's mods can work with (their API links), and which family alone holds each class: calls into
            // another version's classes are linked through the cross-version bridge (CrossVersionCalls)
            boolean bridgeVersions = !"false".equalsIgnoreCase(LoaderFlags.CROSS_VERSION.get());
            var fit = bridgeVersions
                    ? org.kylepitcock.legacyconnector.loader.transform.CrossVersionFit.compute(
                            legacy.stream().filter(j -> j.version != null && skipReason(j) == null).toList(), cacheDir, () -> runtimeResource(runtimeJar, CROSS_FILLS))
                    : org.kylepitcock.legacyconnector.loader.transform.CrossVersionFit.Result.NONE;
            LoaderFlags.CROSS_VERSION_MODS.set(String.join(",", fit.fit()));
            if (!fit.fit().isEmpty()) LOG.info("Legacy Connector: mods of other legacy versions that count as loaded (their API links): {}", fit.fit());
            for (String note : fit.notes()) LOG.info("Legacy Connector: {}", note);
            transformer.crossVersionFit(fit);
            // native 1.21.1 mods calling a library hosted here as a 1.12.2 or 1.7.10 jar: their classes that name its classes are rewritten when they
            // load (NativeCrossCallsCoreMod), the game objects converted at each call as between legacy versions
            if (!"false".equalsIgnoreCase(LoaderFlags.NATIVE_CROSS_CALLS.get())) {
                try {
                    org.kylepitcock.legacyconnector.loader.transform.NativeCrossCalls.prepare(
                            loading.stream().filter(j -> j.version != null && j.version.family() != LegacyVersion.V1_20_1).toList(),
                            nativeJars(modsDir), index, transformer.foreignDescriptors(), cacheDir);
                    LoaderFlags.NATIVE_CALLED.set(String.join(",", org.kylepitcock.legacyconnector.loader.transform.NativeCrossCalls.calledMods()));
                } catch (RuntimeException e) {
                    LOG.warn("Legacy Connector: could not look for native mods calling hosted legacy classes: {}", e.toString());
                }
            }
            var modernLibs = modernRequiredLibraries(loading, legacy, List.of(modsDir, modsDir.resolve("1.4.7"), modsDir.resolve("1.5.2"), modsDir.resolve("1.6.4"), modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2")));
            transformer.modernLibraries(modernLibs);
            MixinOnlyJars.adopt(legacy, List.of(modsDir, modsDir.resolve(Mc172Jars.FOLDER), modsDir.resolve("1.7.10"), modsDir.resolve("1.12.2")));
            Map<LegacyVersion, byte[]> fullSet = modSetDigests(legacy, bridges, crossVersion, bundledElsewhere, modernLibs, fit.fingerprint());
            // 1.20.1 translations are keyed on the jar and the launch-wide inputs only; what each asked about the other jars is in its dependency file
            // (TranslationDeps), so a changed mod set re-translates the jars whose answers changed, not all of them
            Map<LegacyVersion, byte[]> modSet = new EnumMap<>(fullSet);
            boolean recordDeps = !"false".equalsIgnoreCase(LoaderFlags.TRANSLATION_DEPS.get()) && fullSet.containsKey(LegacyVersion.V1_20_1)
                    && crossVersion.relocated(LegacyVersion.V1_20_1).isEmpty() && crossVersion.modernClashes().isEmpty();
            if (recordDeps) modSet.put(LegacyVersion.V1_20_1, baseDigest1201(legacy, bridges, crossVersion, bundledElsewhere, fit.fingerprint()));
            final PeerAnswers peerAnswers = new PeerAnswers(transformer, legacy, bridges, LegacyVersion.V1_20_1);
            final RuntimeProviderIndex runtimeProviders = new RuntimeProviderIndex(transformer, legacy, bridges, cacheDir.resolve("runtime-providers"));
            org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.setIndex(runtimeProviders::kept);
            final org.kylepitcock.legacyconnector.loader.transform.TranslationDeps.Answers depAnswers = (kind, q) -> switch (kind) {
                case "peer" -> peerAnswers.answer(q);
                case "native-info", "native-presence", "native-libpkg" -> org.kylepitcock.legacyconnector.loader.transform.NativeClasses1201.answer(kind, q);
                case "loaded-mod" -> String.valueOf(org.kylepitcock.legacyconnector.loader.meta.ModMetadataGenerator.loadedAnswer(q));
                case "hosted-version" -> org.kylepitcock.legacyconnector.loader.meta.ModMetadataGenerator.hostedVersionAnswer(q);
                case "native-assets" -> LibraryBridges.nativeAssetsAnswer(q);
                case "runtime-provider" -> org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.answer(q);
                default -> null;
            };
            final boolean depsOn = recordDeps;
            Set<Path> depsLogged = java.util.concurrent.ConcurrentHashMap.newKeySet();
            Map<Path, Boolean> overlayChecked = new java.util.concurrent.ConcurrentHashMap<>();
            java.util.function.BiPredicate<LegacyJar, Path> cachedOk = (jar0, out0) -> {
                if (!Files.exists(out0) || !Files.exists(out0.resolveSibling(out0.getFileName() + ".synth.txt"))) return false;
                Boolean overlayOk = overlayChecked.computeIfAbsent(out0, o -> overlayUsable(o, jar0.existing(), classOnly));
                if (!overlayOk) return false;
                if (!depsOn || jar0.version != LegacyVersion.V1_20_1) return true;
                String changed = org.kylepitcock.legacyconnector.loader.transform.TranslationDeps.mismatch(depsFile(out0), depAnswers, fullSet.get(jar0.version));
                if (changed != null && depsLogged.add(out0)) LOG.info("Legacy Connector: {} is translated again: what it used of the mod set changed ({})", jar0.fileName(), changed);
                return changed == null;
            };
            Map<LegacyJar, org.kylepitcock.legacyconnector.loader.transform.TranslationDeps> depsOf = new java.util.concurrent.ConcurrentHashMap<>();
            java.util.function.Function<LegacyJar, org.kylepitcock.legacyconnector.loader.transform.TranslationDeps> depsFor = j -> !depsOn || j.version != LegacyVersion.V1_20_1 ? null
                    : depsOf.computeIfAbsent(j, k -> new org.kylepitcock.legacyconnector.loader.transform.TranslationDeps(depAnswers));
            Map<LegacyVersion, Map<String, ClassInfo>> peers = new EnumMap<>(LegacyVersion.class);
            Map<LegacyVersion, SynthDemand> demand = new EnumMap<>(LegacyVersion.class);
            // Donors of versions other than 1.12.2 are translated first: the add-ons of the provider are translated against the donated API
            // classes (a reference to a class that exists nowhere is stubbed to throw NoClassDefFoundError), and they load as a game library
            Set<LegacyApiDonors.Donor> earlyDonors = new HashSet<>();
            Map<String, Path> donatedLibs = new HashMap<>();
            for (LegacyApiDonors.Donor d : donors) {
                LegacyJar src = d.source();
                if (src == null || src.version == LegacyVersion.V1_12_2) continue;
                try {
                    Path out = cacheDir.resolve("donor-" + cacheName(src, modSet.getOrDefault(src.version, new byte[0])));
                    Path demandFile = out.resolveSibling(out.getFileName() + ".synth.txt");
                    if (!Files.exists(out) || !Files.exists(demandFile)) {
                        Map<String, ClassInfo> srcPeers = peers.computeIfAbsent(src.version, v -> scanPeers(transformer, legacy, v, bridges));
                        long start = System.nanoTime();
                        LegacyJarTransformer.Result result = transformer.transform(src, out, srcPeers);
                        result.demand.write(demandFile);
                        LOG.info("Legacy Connector: translated {} for {} ({} classes) in {} ms", src.fileName(), d.provider().getFileName(), result.classes,
                                (System.nanoTime() - start) / 1_000_000);
                    }
                    demand.computeIfAbsent(src.version, v -> new SynthDemand()).merge(SynthDemand.read(demandFile));
                    keep.add(out);
                    keep.add(demandFile);
                    Path lib = LegacyApiDonors.library(d, out, cacheDir);
                    keep.add(lib);
                    pipeline.addPath(lib, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                    Path merged = LegacyApiDonors.merge(d, out, cacheDir);
                    keep.add(merged);
                    donatedLibs.put(d.legacyId().toLowerCase(java.util.Locale.ROOT), merged);
                    earlyDonors.add(d);
                } catch (IOException | RuntimeException e) {
                    String text = "{0} could not take its classes from your copy of the legacy mod: " + e;
                    LOG.error("Legacy Connector: {}", text.replace("{0}", d.provider().getFileName().toString()), e);
                    pipeline.addIssue(ModLoadingIssue.warning(text, d.provider().getFileName().toString()));
                }
            }
            if (!donatedLibs.isEmpty()) {
                for (var e : donatedLibs.entrySet()) modernLibs = modernLibs.withJar(e.getKey(), e.getValue());
                transformer.modernLibraries(modernLibs);
                modSet = modSetDigests(legacy, bridges, crossVersion, bundledElsewhere, modernLibs, fit.fingerprint());
            }
            List<RiskyMods.Entry> risky = new ArrayList<>();
            int uncached = 0;
            Map<LegacyJar, Path> proofScratch = new java.util.IdentityHashMap<>();
            Path proofTarget = captureThaumcraftFix
                    ? org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.targetPath(loading) : null;
            // The proof of an earlier launch of this exact mod set (same loader build, same jars: same translation) is published again instead of
            // translating the target and running every coremod plugin anew; the run time still checks its owner and target hashes and fails closed.
            Path proofStore = coremodEvidence.resolveSibling("coremod-proof");
            String proofDigest = captureThaumcraftFix && modSet.get(LegacyVersion.V1_12_2) != null
                    ? java.util.HexFormat.of().formatHex(modSet.get(LegacyVersion.V1_12_2)) : null;
            Path reusedProofOwner = proofDigest == null ? null : reusableProof(proofStore, proofDigest, coremodEvidence, coremodRequests);
            if (reusedProofOwner != null) proofTarget = null;
            // Optional shared translation cache (-Dlegacyconnector.sharedCache / LEGACYCONNECTOR_SHARED_CACHE): a local miss is filled from it before counting.
            SharedCache shared = SharedCache.configured();
            for (LegacyJar jar : legacy) {
                if (skipReason(jar) != null || LibraryBridges.replacing(jar, bridges) != null || LibraryBridges.obsoleteReason(jar) != null) continue;
                Path cached = cacheDir.resolve(cacheName(jar, modSet.get(jar.version)));
                if (shared != null && !cachedOk.test(jar, cached)) {
                    String key = sharedKey(jar, modSet.get(jar.version));
                    if (shared.fetch(key, sharedParts(cached))) LOG.info("Legacy Connector: {} taken from the shared cache ({})", jar.fileName(), key.substring(key.length() - 12));
                }
                if (proofTarget != null && proofTarget.equals(jar.path) && Files.exists(cached)
                        && Files.exists(cached.resolveSibling(cached.getFileName() + ".synth.txt"))) {
                    try {
                        Path fresh = org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixProofScratch.create(gameDir, cached);
                        retainCachedTranslation(cached, keep);
                        proofScratch.put(jar, fresh);
                        LOG.info("Legacy Connector: rechecking legacy coremod patches in an isolated translation for this launch");
                    } catch (IOException e) {
                        LOG.warn("Cannot recheck cached coremod target; native mixin admission will fail closed", e);
                    }
                }
                Path selected = proofScratch.getOrDefault(jar, cached);
                if (!cachedOk.test(jar, selected)) uncached++;
            }
            translatedThisLaunch = uncached > 0;
            TranslationProgress progress = new TranslationProgress(uncached);
            // The jars that are not cached are independent of each other once all classes have been scanned: translate them in parallel.
            TranslationPool pool = new TranslationPool(transformer, TranslationPool.defaultThreads(uncached));
            if (uncached > 1) {
                progress.step("reading all legacy jars");
                // largest first: the longest translations start at once instead of after the small ones, so the last one no longer runs alone
                List<LegacyJar> bySize = new ArrayList<>(legacy);
                bySize.sort(java.util.Comparator.comparingLong((LegacyJar j) -> {
                    try {
                        return Files.size(j.path);
                    } catch (IOException | RuntimeException e) {
                        return 0L;
                    }
                }).reversed());
                for (LegacyJar jar : bySize) {
                    if (skipReason(jar) != null || LibraryBridges.replacing(jar, bridges) != null || LibraryBridges.obsoleteReason(jar) != null) continue;
                    Path out = proofScratch.getOrDefault(jar, cacheDir.resolve(cacheName(jar, modSet.get(jar.version))));
                    if (cachedOk.test(jar, out)) continue;
                    Map<String, ClassInfo> jarPeers = peers.computeIfAbsent(jar.version, v -> scanPeers(transformer, legacy, v, bridges));
                    pool.submit(jar, out, jarPeers, depsFor.apply(jar));
                }
            }
            for (LegacyJar jar : legacy) {
                // Claim the original even if we end up skipping it, so FML does not raise its own
                // "this is an old Forge mod" error on top of ours.
                context.addLocated(jar.path);
                LibraryBridges.Bridge replacedBy = LibraryBridges.replacing(jar, bridges);
                String obsolete = LibraryBridges.obsoleteReason(jar);
                String skip = replacedBy != null ? ("native1201".equals(replacedBy.configKey()) ? "native bridge: " : "") + "replaced by " + (replacedBy.modernModId() == null ? "NeoForge" : replacedBy.modernModId()) + " (legacy " + replacedBy.legacyModId()
                        + " API bridged)" : obsolete != null ? "not loaded: " + obsolete : skipReason(jar);
                if (skip != null) {
                    outcomes.put(jar, skip);
                    // Only logged: a ModLoadingIssue opens FML's warning screen (Crash Assistant reads it as a crash). Bridged libraries are expected.
                    if (replacedBy == null && obsolete == null) LOG.warn("Legacy Connector skipped {}: {}", jar.fileName(), skip);
                    continue;
                }
                boolean translating = false;
                for (;;) {
                try {
                    Path out = proofScratch.getOrDefault(jar, cacheDir.resolve(cacheName(jar, modSet.get(jar.version))));
                    Path linkReport = out.resolveSibling(out.getFileName() + ".links.txt");
                    Path demandFile = out.resolveSibling(out.getFileName() + ".synth.txt");
                    Path riskFile = out.resolveSibling(out.getFileName() + ".risk.txt");
                    if (!cachedOk.test(jar, out)) {
                        translating = true;
                        if (jar.version == LegacyVersion.V1_20_1) {
                            // flagged only (a client convenience must load): named so that the engine list can take it; checked when the jar is translated
                            String suspect = EngineSignature.note(jar.path);
                            if (suspect != null) LOG.info("Legacy Connector: {} {}", jar.fileName(), suspect);
                        }
                        if (!peers.containsKey(jar.version)) progress.step("reading all legacy jars");
                        Map<String, ClassInfo> jarPeers = peers.computeIfAbsent(jar.version, v -> scanPeers(transformer, legacy, v, bridges));
                        progress.starting(jar.fileName());
                        long start = System.nanoTime();
                        var deps = depsFor.apply(jar);
                        LegacyJarTransformer.Result result = pool.take(jar, out, jarPeers, deps);
                        overlayChecked.remove(out);
                        result.demand.write(demandFile);
                        if (deps != null) deps.write(depsFile(out), fullSet.get(jar.version));
                        else Files.deleteIfExists(depsFile(out));
                        rebuiltCoremodTargets.add(jar.path);
                        LOG.info("Legacy Connector: translated {} ({} classes, {} JDK fixes, {} virtual fields, {} synthesized API classes) in {} ms",
                                jar.fileName(), result.classes, result.compatRedirects, result.virtualFieldRedirects,
                                result.links.synthesizedClasses.size(), (System.nanoTime() - start) / 1_000_000);
                        StringBuilder text = new StringBuilder();
                        for (String n : result.notes) text.append("  note: ").append(n).append('\n');
                        text.append("  ").append(result.links.errorCount()).append(" unresolved link(s)")
                                .append(result.links.errorCount() == 0 ? " - every legacy API reference links\n" : ":\n");
                        text.append(result.links.render());
                        Files.writeString(linkReport, text);
                        try {
                            RiskyMods.write(riskFile, RiskyMods.summarize(result.links));
                        } catch (IOException | RuntimeException e) {
                            LOG.debug("Legacy Connector: could not write the risk summary of {}", jar.fileName(), e);
                        }
                        if (result.links.errorCount() > 0) {
                            LOG.warn("Legacy Connector: {} has {} reference(s) that cannot be linked; see logs/legacyconnector-report.txt",
                                    jar.fileName(), result.links.errorCount());
                        }
                        if (!result.links.otherVersionClasses.isEmpty()) {
                            LOG.warn("Legacy Connector: {} ({}) uses {} that only jars of another legacy version hold: its {} dependency is not installed, and "
                                    + "the other version's copy has a different API (calls into it fail). Install that dependency for {} too; see "
                                    + "logs/legacyconnector-report.txt", jar.fileName(), jar.version.id(), result.links.otherVersionPackages(), jar.version.id(),
                                    jar.version.id());
                        }
                    }
                    demand.computeIfAbsent(jar.version, v -> new SynthDemand()).merge(SynthDemand.read(demandFile));
                    if (shared != null && !proofScratch.containsKey(jar) && Files.exists(out) && Files.exists(demandFile)) {
                        String key = sharedKey(jar, modSet.get(jar.version));
                        String name = jar.fileName(), shortKey = key.substring(key.length() - 12);
                        shared.publishLater(key, sharedParts(out), () -> LOG.info("Legacy Connector: {} published to the shared cache ({})", name, shortKey));
                    }
                    keep.add(out);
                    keep.add(linkReport);
                    keep.add(demandFile);
                    keep.add(riskFile);
                    keep.add(depsFile(out));
                    // the translation-time audit (docs/wiki/Diagnostics.md): bytecode of this jar against the shim's liveness index; cached beside the translation
                    if (!"false".equalsIgnoreCase(LoaderFlags.AUDIT.get())) {
                        Path auditFile = out.resolveSibling(out.getFileName() + ".audit.json");
                        keep.add(auditFile);
                        Path auditOf = out;
                        LegacyJar auditJar = jar;
                        audits.put(jar, java.util.concurrent.CompletableFuture.supplyAsync(
                                () -> org.kylepitcock.legacyconnector.loader.audit.AuditSidecar.ensure(auditOf, auditFile, auditJar, index, liveness), AUDIT_POOL));
                    }
                    RiskyMods.Summary risk = RiskyMods.read(riskFile);
                    if (risk != null) risky.add(RiskyMods.entry(jar, risk));
                    if (risk != null) {
                        for (String lib : risk.libs()) {
                            String id = lib.substring(0, lib.indexOf(':'));
                            String ownerName = jar.mods.isEmpty() ? jar.fileName() : jar.mods.get(0).name != null && !jar.mods.get(0).name.isBlank() ? jar.mods.get(0).name : jar.mods.get(0).legacyId;
                            String hint = "Install the legacy " + id + " jar for Minecraft " + jar.version.id() + " in mods/" + jar.version.id() + "/";
                            String message = ownerName
                                    + " requires " + id + " (required dependency): only a modern mod with that id is installed and it lacks " + lib.substring(lib.indexOf(':') + 1)
                                    + " class(es) of the legacy API this mod was built for; install the legacy " + id + " jar for Minecraft " + jar.version.id() + " in mods/" + jar.version.id() + "/";
                            LOG.error("Legacy Connector: {}", message);
                            pipeline.addIssue(LegacyDependencies.missingDependencyIssue(id, ownerName, "", hint, jar.path));
                            MISSING_DEPENDENCIES.computeIfAbsent(jar, k -> new ArrayList<>()).add(message);
                            String lines = LoaderFlags.MISSING_DEPENDENCIES.get("");
                            LoaderFlags.MISSING_DEPENDENCIES.set(lines + (jar.mods.isEmpty() ? "" : jar.mods.get(0).legacyId) + "\t" + message + "\n");
                        }
                    }
                    outcomes.put(jar, sideBySideNotes.getOrDefault(jar, "") + dependencyNotes.getOrDefault(jar, "") + (Files.exists(linkReport) ? Files.readString(linkReport) : "  (cached, no link report)\n"));
                    translated.add(out);
                    if (classOnly && OverlayJars.isOverlay(out)) overlayOriginals.put(out, jar.existing());
                    if (captureThaumcraftFix) proofOwners.put(jar.path, out);
                    if (jar.version != null && jar.version.flatNames()) ownerKeeping.add(out);
                    break;
                } catch (Exception e) {
                    Path cached = cacheDir.resolve(cacheName(jar, modSet.get(jar.version)));
                    if (org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixProofScratch.canUseCached(proofScratch.get(jar), cached, jar.path, rebuiltCoremodTargets)) {
                        proofScratch.remove(jar);
                        LOG.warn("Coremod proof translation failed; keeping the existing cached mod and disabling its current-launch proof", e);
                        continue;
                    }
                    LOG.error("Legacy Connector: failed to translate {}", jar.fileName(), e);
                    outcomes.put(jar, "translation failed: " + e);
                    pipeline.addIssue(ModLoadingIssue.error("Legacy Connector could not translate " + jar.fileName())
                            .withAffectedPath(jar.path).withCause(e));
                    break;
                }
                }
                if (translating) progress.finished();
            }
            progress.close();
            pool.close();
            for (var e : audits.entrySet()) {
                var audit = e.getValue().join();
                if (audit == null) continue;
                outcomes.computeIfPresent(e.getKey(), (jar, text) -> text + audit.text());
                AUDIT_SIDECARS.put(e.getKey(), audit.whole());
            }
            for (var e : coremods.entrySet()) {
                String timing = e.getValue().timingSummary(5);
                if (!timing.isEmpty()) LOG.info("Legacy Connector: legacy coremod transformers ({} API) this launch: {}", e.getKey().id(), timing);
                e.getValue().releaseResults();
            }
            // every jar is translated: the coremod changes (a before and an after tree of each class a coremod touched, about 15k
            // ClassNodes and 230 MB in a 35-mod pack) are not read again and must not stay for the game's life
            org.kylepitcock.legacyconnector.loader.transform.CoremodAdditionMixins.clear();
            if (shared != null) {
                LOG.info("Legacy Connector: {}", shared.summary());
                shared.pruneLater();
            }

            // providers that take classes from the user's copy of a legacy mod: the copy is translated (never loaded as a mod) and the listed
            // classes go into a copy of the provider jar, which loads in its place
            for (LegacyApiDonors.Donor d : donors) {
                LegacyJar src = d.source();
                if (src == null || earlyDonors.contains(d)) continue;
                try {
                    Path out = cacheDir.resolve("donor-" + cacheName(src, modSet.getOrDefault(src.version, new byte[0])));
                    Path demandFile = out.resolveSibling(out.getFileName() + ".synth.txt");
                    if (!Files.exists(out) || !Files.exists(demandFile)) {
                        Map<String, ClassInfo> srcPeers = peers.computeIfAbsent(src.version, v -> scanPeers(transformer, legacy, v, bridges));
                        long start = System.nanoTime();
                        LegacyJarTransformer.Result result = transformer.transform(src, out, srcPeers);
                        result.demand.write(demandFile);
                        LOG.info("Legacy Connector: translated {} for {} ({} classes) in {} ms", src.fileName(), d.provider().getFileName(), result.classes,
                                (System.nanoTime() - start) / 1_000_000);
                    }
                    demand.computeIfAbsent(src.version, v -> new SynthDemand()).merge(SynthDemand.read(demandFile));
                    keep.add(out);
                    keep.add(demandFile);
                    if (src.version == LegacyVersion.V1_12_2) {
                        Path merged = LegacyApiDonors.merge(d, out, cacheDir);
                        keep.add(merged);
                        context.addLocated(d.provider());
                        pipeline.addPath(merged, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                    } else {
                        // other versions: a game library beside the unchanged provider (the add-ons read libraries, not a native mod's module)
                        Path lib = LegacyApiDonors.library(d, out, cacheDir);
                        keep.add(lib);
                        pipeline.addPath(lib, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                    }
                } catch (IOException | RuntimeException e) {
                    String text = "{0} could not take its classes from " + src.fileName() + " (" + e + "); it loads without them";
                    LOG.error("Legacy Connector: {}", text.replace("{0}", d.provider().getFileName().toString()), e);
                    pipeline.addIssue(ModLoadingIssue.warning(text, d.provider().getFileName().toString()));
                }
            }

            // One generated jar per legacy version with every API class/member the shim lacks, for all mods at once
            // (mods pass these types to each other, so there must be exactly one copy of each).
            for (var e : demand.entrySet()) {
                if (e.getValue().isEmpty()) continue;
                Path synthJar = buildSynthJar(cacheDir, e.getKey(), index, e.getValue());
                keep.add(synthJar);
                pipeline.addPath(synthJar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
            }
            // embedded stand-in mods (a modern mod id provided on top of a hosted legacy mod), unless the real mod is installed
            for (Path standIn : StandIns.select(cacheDir, legacy, nativeModArchives)) {
                keep.add(standIn);
                pipeline.addPath(standIn, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
            }

            SplitPackageResolver.Outcome split;
            boolean splitSubmitted = false;
            List<Path> splitInputs;
            if (moduleConflicts.jars().isEmpty() || runtimeJar == null) {
                if (runtimeJar != null) pipeline.addPath(runtimeJar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                splitInputs = translated;
                split = SplitPackageResolver.resolve(splitInputs, cacheDir, ownerKeeping, Set.copyOf(proofScratch.values()));
            } else {
                List<Path> moduleJars = new ArrayList<>();
                moduleJars.add(runtimeJar);
                moduleJars.addAll(moduleConflicts.jars());
                moduleJars.addAll(translated);
                Set<Path> contentHashed = new HashSet<>(moduleJars.subList(0, 1 + moduleConflicts.jars().size()));
                contentHashed.addAll(proofScratch.values());
                try {
                    splitInputs = moduleJars;
                    split = SplitPackageResolver.resolve(splitInputs, cacheDir, ownerKeeping, contentHashed);
                    submitSplitPackages(split, splitInputs, overlayOriginals, moduleConflicts.jars(), context, pipeline, keep);
                    splitSubmitted = true;
                } catch (IOException e) {
                    LOG.error("Legacy Connector could not resolve packages shared with native mods", e);
                    pipeline.addPath(runtimeJar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
                    splitInputs = translated;
                    split = SplitPackageResolver.resolve(splitInputs, cacheDir, ownerKeeping, Set.copyOf(proofScratch.values()));
                }
            }
            if (captureThaumcraftFix && reusedProofOwner != null && coremods.get(LegacyVersion.V1_12_2) == null) {
                org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.bindNotification(reusedProofOwner);
                LoaderFlags.COREMOD_TRANSFORM_EVIDENCE.set(coremodEvidence.toAbsolutePath().normalize().toString());
                LoaderFlags.COREMOD_MIXIN_REQUESTS.set(coremodRequests.toAbsolutePath().normalize().toString());
                LOG.info("Legacy Connector: reusing the coremod proof of the last launch of this mod set");
            } else if (captureThaumcraftFix) {
                try {
                    var staged = coremods.get(LegacyVersion.V1_12_2);
                    if (staged != null) {
                        var finalOwners = org.kylepitcock.legacyconnector.loader.transform.CoremodEvidenceFile.remapOwners(proofOwners, splitInputs, split.jars());
                        if (org.kylepitcock.legacyconnector.loader.transform.CoremodEvidenceFile.write(coremodEvidence, staged.transformEvidence(), finalOwners, rebuiltCoremodTargets)
                                && org.kylepitcock.legacyconnector.loader.transform.CoremodEvidenceFile.writeRequests(coremodRequests, staged.mixinRequests(), finalOwners)) {
                            var requestOwners = staged.mixinRequests().stream().map(r -> r.owner()).distinct().toList();
                            if (requestOwners.size() != 1 || finalOwners.get(requestOwners.getFirst()) == null)
                                throw new IOException("ambiguous original coremod request owner");
                            org.kylepitcock.legacyconnector.loader.transform.compat.ThaumcraftFixCoreEvidence.bindNotification(finalOwners.get(requestOwners.getFirst()));
                            LoaderFlags.COREMOD_TRANSFORM_EVIDENCE.set(coremodEvidence.toAbsolutePath().normalize().toString());
                            LoaderFlags.COREMOD_MIXIN_REQUESTS.set(coremodRequests.toAbsolutePath().normalize().toString());
                            if (proofDigest != null) storeProof(proofStore, proofDigest, coremodEvidence, coremodRequests, finalOwners.get(requestOwners.getFirst()));
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    LOG.warn("Could not publish current-launch coremod proof; native mixin admission must fail closed", e);
                }
            }
            if (!splitSubmitted) submitSplitPackages(split, splitInputs, overlayOriginals, List.of(), context, pipeline, keep);
            writeReport(gameDir, outcomes, split);
            saveRuntimeReads(cacheDir, legacy, modSet, keep);
            warnRiskyMods(pipeline, gameDir, modsDir, risky);
            pruneCache(cacheDir, keep);
        } catch (IOException e) {
            LOG.error("Legacy Connector: legacy mod discovery failed", e);
        } finally {
            releaseLoaderData(modsDir);
        }
    }

    /**
     * One consolidated loading warning for the risky mods (unresolved references, heavy stub use), shown once per distinct set:
     * the hash of the set is recorded when the warning is emitted (client: the loading screen with a Continue button; server: the log).
     * {@code warnings.riskyMods = false} turns it off. Never fails startup.
     */
    private static void warnRiskyMods(IDiscoveryPipeline pipeline, Path gameDir, Path modsDir, List<RiskyMods.Entry> risky) {
        try {
            if (risky.isEmpty()) return;
            if ("false".equalsIgnoreCase(LibraryBridges.readConfig(modsDir).getProperty("warnings.riskyMods", "true").trim())) return;
            Path state = gameDir.resolve(".legacyconnector");
            String hash = RiskyMods.hash(risky);
            if (RiskyMods.acknowledged(state, hash)) {
                LOG.info("Legacy Connector: {} risky mod(s) already acknowledged (warning not shown again until the set changes)", risky.size());
                return;
            }
            String text = RiskyMods.message(risky);
            if (text == null) return;
            // Not a ModLoadingIssue: any loading issue opens FML's warning/error screen, which tools such as Crash Assistant
            // take for a crash on every start. The runtime shows the text once in chat when the player joins a world.
            LOG.warn("Legacy Connector: {}", text.replace('\n', ' '));
            Files.createDirectories(state);
            Files.writeString(state.resolve(RiskyMods.NOTICE_FILE), text, java.nio.charset.StandardCharsets.UTF_8);
            RiskyMods.acknowledge(state, hash);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: risky mods summary failed", e);
        }
    }

    /**
     * {@code warnings.optionalMods} (default on): names the legacy mods with features that need Pehkui or Curios when that mod is
     * not installed. A client shows it on FML's loading-warnings screen; a server only logs it.
     */
    private static void warnOptionalMods(List<LegacyJar> jars, java.util.Set<String> modern, Path modsDir, IDiscoveryPipeline pipeline) {
        if ("false".equalsIgnoreCase(LibraryBridges.readConfig(modsDir).getProperty("warnings.optionalMods", "true").trim())) return;
        java.util.Set<OptionalModNeeds.Need> missing = java.util.EnumSet.noneOf(OptionalModNeeds.Need.class);
        if (!modern.contains("pehkui")) missing.add(OptionalModNeeds.Need.PEHKUI);
        // the legacy Baubles mod, where it is loaded, brings its own slots
        boolean baubles = jars.stream().anyMatch(j -> j.mods.stream().anyMatch(m -> m.legacyId.equalsIgnoreCase("Baubles")));
        if (!modern.contains("curios") && !baubles) missing.add(OptionalModNeeds.Need.CURIOS);
        Map<OptionalModNeeds.Need, List<String>> affected = new java.util.EnumMap<>(OptionalModNeeds.Need.class);
        for (LegacyJar jar : jars) {
            if (jar.version == LegacyVersion.V1_20_1 || jar.mods.isEmpty()) continue;
            java.util.Set<OptionalModNeeds.Need> wanted = java.util.EnumSet.noneOf(OptionalModNeeds.Need.class);
            wanted.addAll(missing);
            // only the 1.7.10 shim applies sizes through Pehkui
            if (jar.version != LegacyVersion.V1_7_10) wanted.remove(OptionalModNeeds.Need.PEHKUI);
            LegacyModDecl mod = jar.mods.get(0);
            String name = mod.name != null && !mod.name.isBlank() ? mod.name : mod.legacyId;
            for (OptionalModNeeds.Need need : OptionalModNeeds.scan(jar.path, wanted)) {
                affected.computeIfAbsent(need, k -> new ArrayList<>()).add(name);
            }
        }
        affected.forEach((need, names) -> {
            String list = String.join(", ", names);
            LOG.warn("Legacy Connector: {}", need.message().replace("{0}", list));
            if ("CLIENT".equals(side())) pipeline.addIssue(ModLoadingIssue.warning(need.message(), list));
        });
    }

    /**
     * {@code perf.releaseLoaderData} (default on): drops the static tables translation filled (legacy hierarchy, methods, fields,
     * MCP names, library class infos). This service's classes live as long as the game, and nothing reads the tables after
     * discovery; a later lookup would read them again.
     */
    private static void releaseLoaderData(Path modsDir) {
        try {
            if ("false".equalsIgnoreCase(LibraryBridges.readConfig(modsDir).getProperty("perf.releaseLoaderData", "true").trim())) return;
            org.kylepitcock.legacyconnector.loader.synth.SynthCaches.release();
            org.kylepitcock.legacyconnector.loader.mapping.McpMappings.releaseCaches();
            org.kylepitcock.legacyconnector.loader.mapping.PreSeventeenMethods.releaseCaches();
            org.kylepitcock.legacyconnector.loader.transform.Hierarchy.releaseCaches();
            HASHED.clear();
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Legacy Connector: could not release the loader's tables", e);
        }
    }

    static Map<String, ClassInfo> scanPeers(LegacyJarTransformer transformer, List<LegacyJar> legacy, LegacyVersion version, List<LibraryBridges.Bridge> bridges) {
        org.kylepitcock.legacyconnector.loader.transform.PeerClasses out = new org.kylepitcock.legacyconnector.loader.transform.PeerClasses();
        // Scan member signatures using original names of all available providers; otherwise a
        // peer's return type can be remapped to an optional shim even though the real API is present.
        // every version (it was 1.12.2 only): a 1.7.10 ProjectRed Base scanned without the real CodeChickenLib's class names had its
        // MCDataOutput return types mapped to the shim copy, and the jars calling it were linked against that descriptor (NoSuchMethodError)
        // Replaced or skipped libraries never provide peer classes at runtime, for any version.
        List<LegacyJar> providers = new ArrayList<>();
        for (LegacyJar jar : legacy) {
            if (jar.version != version || skipReason(jar) != null || LibraryBridges.replacing(jar, bridges) != null
                    || LibraryBridges.obsoleteReason(jar) != null) continue;
            providers.add(jar);
        }
        TranslationPool.heartbeat();
        // the jars are read in parallel (each scan reads its own jar); the results are added in the jars' order, as one after the other did
        Set<String> owned = java.util.concurrent.ConcurrentHashMap.newKeySet();
        providers.parallelStream().forEach(jar -> {
            try {
                owned.addAll(transformer.originalClassNames(jar));
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: could not read peer class names in {}", jar.fileName(), e);
            }
        });
        TranslationPool.heartbeat();
        Set<String> ownedView = java.util.Collections.unmodifiableSet(owned);
        List<List<ClassInfo>> scanned = providers.parallelStream().map(jar -> {
            try {
                return transformer.scan(jar, ownedView);
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: could not scan {}", jar.fileName(), e);
                return null;
            }
        }).toList();
        TranslationPool.heartbeat();
        for (List<ClassInfo> s : scanned) {
            if (s != null) out.add(s);
        }
        return out.classes();
    }

    /**
     * Legacy modern ids that a modern jar of the pack declares or names as a dependency, mapped to the FML id the legacy
     * mod gets instead ({@code witchery -> witchery_legacy}; see {@link LegacyModDecl#fmlId()}). Addons of Legacy
     * Connector (jars depending on it) mean the legacy mods and are not counted.
     */
    /**
     * A jar, or a zip: Forge 1.6.4 and older loaded mods from zips, and 1.4.x mods (RedPower 2, ModLoader ones above all) were mostly distributed that way,
     * so they are dropped into {@code mods/} as often as into {@code mods/1.4.7/}. Zips that are not mods (resource packs, shader packs) are rejected
     * by the inspector without a message.
     */
    private static boolean isModArchive(Path f) {
        String name = f.getFileName().toString().toLowerCase();
        return name.endsWith(".jar") || name.endsWith(".zip");
    }

    private static Map<String, String> fmlIdRenames(List<LegacyJar> loading, List<LegacyJar> allLegacy, List<Path> dirs) {
        Set<String> legacyIds = new HashSet<>();
        for (LegacyJar j : loading) for (LegacyModDecl m : j.mods) legacyIds.add(m.modernId());
        if (legacyIds.isEmpty()) return Map.of();
        Set<Path> legacyPaths = new HashSet<>();
        for (LegacyJar j : allLegacy) {
            legacyPaths.add(j.path.toAbsolutePath().normalize());
            legacyPaths.add(j.existing().toAbsolutePath().normalize());
        }
        Set<String> mentioned = new HashSet<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".jar")).toList()) {
                    if (p.getFileName().toString().toLowerCase().startsWith("legacyconnector") || legacyPaths.contains(p.toAbsolutePath().normalize())) continue;
                    try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(p.toFile())) {
                        var e = zip.getEntry("META-INF/neoforge.mods.toml");
                        if (e == null) continue;
                        String toml = new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
                        Set<String> ids = new HashSet<>();
                        ids.addAll(ModsToml.allModIds(toml));
                        if (ids.contains(org.kylepitcock.legacyconnector.loader.meta.ModMetadataGenerator.RUNTIME_MOD_ID)) continue;
                        mentioned.addAll(ids);
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("Legacy Connector: could not read the mod ids of {}", p, e);
                    }
                }
            } catch (IOException e) {
                LOG.debug("Legacy Connector: could not list {}", dir, e);
            }
        }
        Map<String, String> out = new java.util.TreeMap<>();
        for (String id : legacyIds) {
            if (!mentioned.contains(id)) continue;
            String fml = id + "_legacy";
            for (int n = 2; legacyIds.contains(fml) || mentioned.contains(fml); n++) fml = id + "_legacy" + n;
            out.put(id, fml);
        }
        return out;
    }

    /**
     * The modern mods (jars of the mods folders) whose id some legacy mod lists as a REQUIRED dependency, with the packages they define. A required id
     * that a modern mod of the same name satisfies is not proof that the mod's API is there (CodeChickenLib 1.21.1 for a 1.12.2 mod): the link check
     * then resolves such references class by class and member by member in that jar (see {@link org.kylepitcock.legacyconnector.loader.transform.ModernLibraries}).
     */
    private static org.kylepitcock.legacyconnector.loader.transform.ModernLibraries modernRequiredLibraries(List<LegacyJar> loading, List<LegacyJar> allLegacy, List<Path> dirs) {
        Set<String> required = new HashSet<>();
        for (LegacyJar j : loading) {
            for (LegacyModDecl m : j.mods) {
                for (LegacyDependencies.Dep d : LegacyDependencies.parse(m.dependencies)) {
                    if (d.required()) required.add(LibraryBridges.alias(d.id()).toLowerCase(java.util.Locale.ROOT));
                }
            }
        }
        required.removeAll(Set.of("forge", "fml", "minecraft", "minecraftforge", "mcp", "*"));
        if (required.isEmpty()) return org.kylepitcock.legacyconnector.loader.transform.ModernLibraries.NONE;
        Set<Path> legacyPaths = new HashSet<>();
        for (LegacyJar j : allLegacy) {
            legacyPaths.add(j.path.toAbsolutePath().normalize());
            legacyPaths.add(j.existing().toAbsolutePath().normalize());
        }
        Map<String, org.kylepitcock.legacyconnector.loader.transform.ModernLibraries.Lib> out = new HashMap<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".jar")).sorted().toList()) {
                    if (p.getFileName().toString().toLowerCase().startsWith("legacyconnector") || legacyPaths.contains(p.toAbsolutePath().normalize())) continue;
                    try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(p.toFile())) {
                        var e = zip.getEntry("META-INF/neoforge.mods.toml");
                        if (e == null) continue;
                        String toml = new String(zip.getInputStream(e).readAllBytes(), StandardCharsets.UTF_8);
                        Set<String> ids = new HashSet<>();
                        for (String id : ModsToml.allModIds(toml)) if (required.contains(id.toLowerCase(java.util.Locale.ROOT))) ids.add(id.toLowerCase(java.util.Locale.ROOT));
                        if (ids.isEmpty()) continue;
                        Set<String> packages = new HashSet<>();
                        var en = zip.entries();
                        while (en.hasMoreElements()) {
                            String n = en.nextElement().getName();
                            if (!n.endsWith(".class") || n.startsWith("META-INF/") || n.lastIndexOf('/') <= 0) continue;
                            packages.add(n.substring(0, n.lastIndexOf('/')));
                        }
                        for (String id : ids) out.putIfAbsent(id, new org.kylepitcock.legacyconnector.loader.transform.ModernLibraries.Lib(id, p, packages));
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("Legacy Connector: could not read the mod ids of {}", p, e);
                    }
                }
            } catch (IOException e) {
                LOG.debug("Legacy Connector: could not list {}", dir, e);
            }
        }
        return new org.kylepitcock.legacyconnector.loader.transform.ModernLibraries(out);
    }

    /** The class packages that jars of more than one legacy version define (see {@link CrossVersionPackages}). */
    private static org.kylepitcock.legacyconnector.loader.transform.CrossVersionPackages crossVersionPackages(List<LegacyJar> jars, List<LegacyJar> allLegacy, List<Path> modernDirs) {
        var out = new org.kylepitcock.legacyconnector.loader.transform.CrossVersionPackages();
        Set<Path> legacyPaths = new HashSet<>();
        for (LegacyJar j : allLegacy) {
            legacyPaths.add(j.path.toAbsolutePath().normalize());
            legacyPaths.add(j.existing().toAbsolutePath().normalize());
        }
        for (LegacyJar jar : jars) {
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.existing().toFile())) {
                var en = zip.entries();
                while (en.hasMoreElements()) {
                    String n = en.nextElement().getName();
                    if (!n.endsWith(".class") || n.startsWith("META-INF/") || n.lastIndexOf('/') <= 0) continue;
                    String name = n.substring(0, n.length() - ".class".length());
                    if (LegacyVersion.isRelocatedRoot(name)) continue; // Minecraft, Forge and bridged APIs go to each version's shim anyway
                    if (org.kylepitcock.legacyconnector.loader.transform.LegacyJarTransformer.isProvidedLibrary(name)) continue; // the game's copy serves it (lang3, Guava...): never relocated
                    out.add(jar.version, name);
                }
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: could not list {}", jar.fileName(), e);
            }
        }
        // modern mods' packages, as internal names (the scan reports a.b.c)
        Set<String> modern = new HashSet<>();
        for (String pkg : BundledLibraries.scanProviders(modernDirs, legacyPaths).keySet()) modern.add(pkg.replace('.', '/'));
        out.modern(modern, Set.of()); // @Mod class packages move too: the entrypoint follows (LegacyJarTransformer.relocateBundled)
        return out.done();
    }

    /**
     * For each legacy version, the class names (internal form) that the jars of the OTHER versions in this game hold; empty when only one version is
     * present. Read from the zip directories only.
     */
    private static Map<LegacyVersion, Set<String>> classesOfOtherVersions(List<LegacyJar> legacy) {
        Map<LegacyVersion, Set<String>> own = new EnumMap<>(LegacyVersion.class);
        for (LegacyJar jar : legacy) {
            if (jar.version == null || skipReason(jar) != null) continue;
            Set<String> names = own.computeIfAbsent(jar.version, v -> new HashSet<>());
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.existing().toFile())) {
                var en = zip.entries();
                while (en.hasMoreElements()) {
                    String n = en.nextElement().getName();
                    if (n.endsWith(".class") && n.indexOf('/') > 0) names.add(n.substring(0, n.length() - ".class".length()));
                }
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: could not list {}", jar.fileName(), e);
            }
        }
        Map<LegacyVersion, Set<String>> out = new EnumMap<>(LegacyVersion.class);
        if (own.size() < 2) return out;
        for (LegacyVersion v : own.keySet()) {
            Set<String> others = new HashSet<>();
            own.forEach((ov, names) -> {
                if (ov != v) others.addAll(names);
            });
            out.put(v, others);
        }
        return out;
    }

    private static List<Path> nativeJars(Path modsDir) {
        try (java.util.stream.Stream<Path> files = Files.list(modsDir)) {
            return files.filter(f -> f.toString().endsWith(".jar")).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static Map<LegacyVersion, byte[]> modSetDigests(List<LegacyJar> legacy, List<LibraryBridges.Bridge> bridges,
            org.kylepitcock.legacyconnector.loader.transform.CrossVersionPackages crossVersion, Map<LegacyVersion, Set<String>> bundledElsewhere,
            org.kylepitcock.legacyconnector.loader.transform.ModernLibraries modernLibs, String crossFit) throws IOException {
        Map<LegacyVersion, MessageDigest> digests = new EnumMap<>(LegacyVersion.class);
        // jars that are not in the digest store are hashed side by side (a first launch or a changed pack); the loop below reads the results
        legacy.parallelStream().forEach(j -> {
            try {
                fileDigest(j.existing());
            } catch (IOException | RuntimeException e) {
                // reported by the sequential read below
            }
        });
        for (LegacyJar jar : legacy) {
            MessageDigest md = digests.computeIfAbsent(jar.version, v -> SplitPackageResolver.sha256());
            md.update(fileDigest(jar.existing()));
            if (jar.version == LegacyVersion.V1_12_2) {
                md.update((byte) (org.kylepitcock.legacyconnector.loader.transform.compat.CraftTweakerSidecar1122.hasNativeCompiler() ? 1 : 0));
            }
            md.update(bridges.toString().getBytes(StandardCharsets.UTF_8));
            md.update(side().getBytes(StandardCharsets.UTF_8)); // @SideOnly stripping differs per side
            md.update(jar.droppedClasses.toString().getBytes(StandardCharsets.UTF_8));
        }
        // the relocations depend on the other versions' jars, the FML ids on the modern mods
        byte[] shared = (crossVersion.fingerprint() + "|fmlIds=" + new java.util.TreeMap<>(LegacyModDecl.fmlIds()) + "|" + SideBySide.current().fingerprint()
                + "|fallbackLibs=" + org.kylepitcock.legacyconnector.loader.transform.Mc1201Tables.fallbackRootsKey() + "|modernLibs=" + modernLibs.fingerprint()).getBytes(StandardCharsets.UTF_8);
        digests.forEach((v, md) -> md.update(shared));
        // the in-place lane reads the supertypes of native libraries' classes, so a library update re-translates those jars
        byte[] natives = org.kylepitcock.legacyconnector.loader.transform.NativeClasses1201.fingerprint().getBytes(StandardCharsets.UTF_8);
        digests.forEach((v, md) -> {
            if (v == LegacyVersion.V1_20_1) md.update(natives);
        });
        // the classes of the other versions' jars decide which optional references are stubbed as absent
        digests.forEach((v, md) -> md.update(Integer.toString(bundledElsewhere.getOrDefault(v, Set.of()).hashCode()).getBytes(StandardCharsets.UTF_8)));
        // calls into other versions' classes are rewritten only while the cross-version bridge is on
        byte[] bridge = ("|crossVersion=" + !"false".equalsIgnoreCase(LoaderFlags.CROSS_VERSION.get()) + "|" + crossFit).getBytes(StandardCharsets.UTF_8);
        digests.forEach((v, md) -> md.update(bridge));
        Map<LegacyVersion, byte[]> out = new EnumMap<>(LegacyVersion.class);
        digests.forEach((v, md) -> out.put(v, md.digest()));
        saveDigestStore();
        return out;
    }

    private record Hashed(long size, long modified, byte[] digest) {}
    private static final java.util.concurrent.ConcurrentHashMap<String, Hashed> HASHED = new java.util.concurrent.ConcurrentHashMap<>();

    private static String hex(byte[] b) {
        return HexFormat.of().formatHex(b);
    }

    /** Where the digests of earlier launches are kept ({@code .legacyconnector/jar-digests.txt}), set by {@link #findCandidates}. */
    private static volatile Path digestStore;
    private static final java.util.concurrent.ConcurrentHashMap<String, Hashed> PERSISTED = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean digestsDirty;

    /**
     * SHA-256 of a file; the originals are hashed several times per start (cache names, mod set, signatures), so the result is kept, and across launches
     * under the file's path, size and modification time (hashing every legacy jar was the largest fixed cost of a launch with a warm translation cache: about
     * 2 s for six jars, proportional to the pack). A jar that changes changes its size or time, as any build tool assumes.
     */
    private static byte[] fileDigest(Path p) throws IOException {
        long size = Files.size(p), modified = Files.getLastModifiedTime(p).toMillis();
        Hashed known = HASHED.get(p.toString());
        if (known != null && known.size == size && known.modified == modified) return known.digest;
        known = PERSISTED.get(p.toString());
        if (known != null && known.size == size && known.modified == modified) {
            HASHED.put(p.toString(), known);
            return known.digest;
        }
        byte[] d = hashFile(p);
        Hashed fresh = new Hashed(size, modified, d);
        HASHED.put(p.toString(), fresh);
        PERSISTED.put(p.toString(), fresh);
        digestsDirty = true;
        return d;
    }

    private static void loadDigestStore(Path file) {
        digestStore = file;
        PERSISTED.clear();
        try {
            if (!Files.exists(file)) return;
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] f = line.split("\t", 4);
                if (f.length == 4) PERSISTED.put(f[3], new Hashed(Long.parseLong(f[0]), Long.parseLong(f[1]), HexFormat.of().parseHex(f[2])));
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not read the jar digest store", e);
            PERSISTED.clear();
        }
    }

    /** Writes the digests when one was added; only the jars of this launch are kept (a removed jar drops out). */
    private static void saveDigestStore() {
        Path file = digestStore;
        if (file == null || !digestsDirty) return;
        digestsDirty = false;
        try {
            StringBuilder sb = new StringBuilder();
            for (var e : new java.util.TreeMap<>(HASHED).entrySet()) {
                Hashed h = e.getValue();
                sb.append(h.size).append('\t').append(h.modified).append('\t').append(HexFormat.of().formatHex(h.digest)).append('\t').append(e.getKey()).append('\n');
            }
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, sb, StandardCharsets.UTF_8);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not write the jar digest store", e);
        }
    }

    private static byte[] hashFile(Path p) throws IOException {
        MessageDigest md = SplitPackageResolver.sha256();
        try (InputStream in = Files.newInputStream(p)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return md.digest();
    }

    private static Path synthJarPath(Path cacheDir, LegacyVersion version, byte[] demandBytes) {
        MessageDigest md = SplitPackageResolver.sha256();
        md.update(demandBytes);
        md.update(LOADER_DIGEST);
        if (runtimeDigest != null) md.update(runtimeDigest);
        if (indexDigest != null) md.update(indexDigest);
        return cacheDir.resolve("legacyconnector-synth-" + version.id() + "-" + HexFormat.of().formatHex(md.digest()).substring(0, 16) + ".jar");
    }

    /** The synthesized API jars of this launch and their inputs (version, demand), so a changed runtime key can carry them over. */
    private static final Map<Path, Object[]> SYNTH_DEMAND = new java.util.concurrent.ConcurrentHashMap<>();

    private static Path buildSynthJar(Path cacheDir, LegacyVersion version, ShimIndex index, SynthDemand demand) throws IOException {
        Path tmpDemand = Files.createTempFile(cacheDir, "demand", ".txt");
        try {
            demand.write(tmpDemand);
            MessageDigest md = SplitPackageResolver.sha256();
            byte[] demandBytes = Files.readAllBytes(tmpDemand);
            Path target = synthJarPath(cacheDir, version, demandBytes);
            SYNTH_DEMAND.put(target, new Object[] {version, demandBytes});
            if (Files.exists(target)) return target;
            long start = System.nanoTime();
            Map<String, byte[]> classes = new SynthJarBuilder(version, index, LegacyModLocator.class.getClassLoader(), demand).build();
            Manifest m = new Manifest();
            m.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
            m.getMainAttributes().putValue("FMLModType", "GAMELIBRARY");
            m.getMainAttributes().putValue("Automatic-Module-Name", "legacyconnector.synth.v" + version.id().replace('.', '_'));
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (OutputStream os = Files.newOutputStream(tmp); JarOutputStream jos = new JarOutputStream(os, m)) {
                for (var e : classes.entrySet()) {
                    ZipEntry z = new ZipEntry(e.getKey() + ".class");
                    z.setTime(0);
                    jos.putNextEntry(z);
                    jos.write(e.getValue());
                    jos.closeEntry();
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            LOG.info("Legacy Connector: synthesized {} legacy {} API classes the shim does not implement yet ({} helpers) in {} ms",
                    classes.size(), version.id(), demand.helperCount(), (System.nanoTime() - start) / 1_000_000);
            return target;
        } finally {
            Files.deleteIfExists(tmpDemand);
        }
    }

    /** Translations of removed or updated mods would otherwise pile up forever. */
    static void retainCachedTranslation(Path jar, Set<Path> keep) {
        keep.addAll(sharedParts(jar).values());
    }

    static void pruneCache(Path cacheDir, Set<Path> keep) {
        try (Stream<Path> files = Files.list(cacheDir)) {
            for (Path p : files.toList()) {
                if (keep.contains(p) || !Files.isRegularFile(p) || p.getFileName().toString().equals(RUNTIME_READS)) continue;
                try {
                    Files.delete(p);
                } catch (IOException e) {
                    LOG.debug("Legacy Connector: could not prune {}", p, e);
                }
            }
        } catch (IOException e) {
            LOG.debug("Legacy Connector: could not prune cache", e);
        }
    }

    /** "CLIENT" or "SERVER". Dist is read reflectively: its class is not on the loader's compile classpath. */
    private static String side() {
        try {
            Object dist = net.neoforged.fml.loading.FMLLoader.class.getMethod("getDist").invoke(null);
            return String.valueOf(dist).equals("CLIENT") ? "CLIENT" : "SERVER";
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "CLIENT";
        }
    }

    /** Legacy jars that need a bundled library the pack makes impossible (see {@link BundledLibraries}). */
    /** Mods that broke the previous launch (see {@link Quarantine}); empty when {@code quarantine.enabled=false}. */
    private static volatile Map<String, Quarantine.Entry> QUARANTINED = Map.of();
    private static final Map<LegacyJar, String> LIBRARY_SKIPS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private static volatile List<String> libraryNotes = List.of();
    private static volatile List<String> liteNotes = List.of();

    /** Archives in the mod folders that could not be opened (truncated download, not a zip): listed in the report, never fatal. */
    private static final List<String> unreadableNotes = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Mods of a Minecraft version that is recognised but not hosted yet (1.2.5): listed in the report. */
    private static final List<String> notSupportedNotes = new java.util.concurrent.CopyOnWriteArrayList<>();

    static List<String> unreadableNotes() {
        return unreadableNotes;
    }

    static void noteUnreadable(Path archive, Exception e) {
        String reason = e.getClass().getSimpleName() + ": " + e.getMessage();
        LOG.warn("Legacy Connector: skipped {}: it could not be read as an archive ({}). Download the file again; the other mods are not affected.",
                archive.getFileName(), reason);
        LOG.debug("Legacy Connector: unreadable archive {}", archive, e);
        unreadableNotes.add(archive.getFileName() + ": skipped, unreadable archive (" + reason + ")");
    }

    /** Forge loaded .zip mods too (1.6.4 and older distributed most mods as zips); the inspector rejects the zips that are not mods. */
    private static boolean isModArchive(String lowerCaseName) {
        return lowerCaseName.endsWith(".jar") || lowerCaseName.endsWith(".zip");
    }

    /**
     * {@code .litemod} files (LiteLoader mods: VoxelMap, Reis Minimap, ...) are not Forge mods: they need the LiteLoader launch wrapper and the
     * game client, which this layer does not provide. They are left alone and the report says so.
     */
    private static List<String> liteLoaderNotes(List<Path> dirs) {
        List<String> notes = new ArrayList<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".litemod")).sorted().forEach(f -> {
                    LOG.info("Legacy Connector: {} is a LiteLoader mod, not a Forge mod; it is ignored", f.getFileName());
                    notes.add(f.getFileName() + ": LiteLoader mod (.litemod), not a Forge mod; ignored (LiteLoader is not supported)");
                });
            } catch (IOException e) {
                LOG.debug("Legacy Connector: could not list {}", dir, e);
            }
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(f -> isModArchive(f.getFileName().toString().toLowerCase())).sorted().forEach(f -> {
                    if (isPatchedGameJar(f)) {
                        LOG.warn("Legacy Connector: {} is a patched-game jar mod (it replaces Minecraft's own classes), not a Forge mod; it is ignored", f.getFileName());
                        notes.add(f.getFileName() + ": not supported: patched-game jar mod. It is installed by copying files over minecraft.jar and replaces Minecraft's own classes"
                                + " (Better Than Wolves and its add-ons are of this kind); this layer runs mods that add to the game, so the file is ignored");
                    }
                });
            } catch (IOException e) {
                LOG.debug("Legacy Connector: could not list {}", dir, e);
            }
        }
        return notes;
    }

    /**
     * A jar mod: a zip meant to be copied over minecraft.jar (folders such as {@code MINECRAFT-JAR/}, or obfuscated vanilla classes at the root) with no Forge mod
     * metadata. Such a patch replaces vanilla classes, which a translating layer cannot honour.
     */
    static boolean isPatchedGameJar(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            if (zip.getEntry("mcmod.info") != null || zip.getEntry("litemod.json") != null) return false;
            int rootShort = 0, minecraftDirs = 0;
            boolean modClass = false;
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                String up = n.toUpperCase(Locale.ROOT);
                if (up.startsWith("MINECRAFT-JAR/") || up.startsWith("MINECRAFT_SERVER-JAR/") || up.startsWith("MINECRAFT.JAR/")) minecraftDirs++;
                else if (n.endsWith(".class") && n.indexOf('/') < 0) {
                    if (n.length() <= 9) rootShort++;
                    else if (n.startsWith("mod_")) modClass = true;
                }
            }
            return minecraftDirs >= 10 || (rootShort >= 30 && !modClass);
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static volatile String currentSide = "CLIENT";

    /** The version folders under mods/ that Legacy Connector scans (a legacy jar belongs in the one named after its Minecraft version). */
    private static final java.util.Set<String> VERSION_FOLDERS = java.util.Set.of("1.2.5", "1.4.7", "1.5.2", "1.6.4", "1.7.10", "1.12.2", "1.11.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1", "b1.7.3");

    /** {@code legacy.autoSortMods} (default true): legacy jars found directly in mods/ are moved into mods/<minecraft version>/ on launch. */
    private static boolean autoSortMods(Path modsDir) {
        return !"false".equalsIgnoreCase(LibraryBridges.readConfig(modsDir).getProperty("legacy.autoSortMods", "true").trim());
    }

    /**
     * Moves a legacy jar out of mods/ into mods/<version>/ (1.12.2 jars that bundle Mixin break NeoForge's own scan of mods/ itself, and a
     * mods folder that mixes versions makes bug reports hard to read). Returns the new path, or null when it stayed where it is (a file of that
     * name is already in the folder, or the move failed): it is then loaded from where it is.
     */
    private static Path moveIntoVersionFolder(Path jar, Path modsDir, LegacyVersion version) {
        if (!VERSION_FOLDERS.contains(version.id())) return null;
        try {
            Path dir = modsDir.resolve(version.id());
            Path target = dir.resolve(jar.getFileName());
            if (Files.exists(target)) {
                LOG.warn("Legacy Connector: {} is also in mods/{}/; the copy in mods/ is left where it is (delete one of them).", jar.getFileName(), version.id());
                return null;
            }
            Files.createDirectories(dir);
            Files.move(jar, target);
            LOG.info("Legacy Connector: moved {} (a Minecraft {} mod) into mods/{}/ (legacy.autoSortMods=false turns this off)", jar.getFileName(), version.id(), version.id());
            return target;
        } catch (IOException | RuntimeException e) {
            LOG.warn("Legacy Connector: could not move {} into mods/{}/ ({}); it is loaded from where it is. Move it there yourself.", jar.getFileName(), version.id(), e.toString());
            return null;
        }
    }

    /** Jars left out because another jar holds the same mod id in a newer version (a player keeps two downloads of one mod in mods/). */
    private static final Map<LegacyJar, String> DUPLICATE_SKIPS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * FML refuses two files with one mod id; here the second copy used to make neither load (the mod never registered, with no message). Keeps the
     * jar with the highest declared version (ties: the newer file) and says which one was dropped.
     */
    /**
     * Two jars with one mod id: within a legacy version the newer one wins and the other is skipped. Across legacy versions (CodeChickenLib
     * for 1.7.10 and for 1.12.2) both stay when side-by-side libraries are on: the best copy of the primary version keeps the id, the others become
     * isolated units (their packages are relocated per version by {@link org.kylepitcock.legacyconnector.loader.transform.CrossVersionPackages}).
     * @return the units of the copies that run next to another version's copy (id isolation only)
     */
    private static List<SideBySide.Unit> dropDuplicateMods(List<LegacyJar> legacy, boolean sideBySide) {
        DUPLICATE_SKIPS.clear();
        dropIdenticalJars(legacy);
        List<SideBySide.Unit> units = new ArrayList<>();
        Map<String, List<LegacyJar>> byId = new java.util.LinkedHashMap<>();
        for (LegacyJar j : legacy) for (LegacyModDecl m : j.mods) byId.computeIfAbsent(m.modernId(), k -> new ArrayList<>()).add(j);
        for (Map.Entry<String, List<LegacyJar>> e : byId.entrySet()) {
            List<LegacyJar> jars = e.getValue().stream().distinct().toList();
            if (jars.size() < 2) continue;
            Map<LegacyVersion, LegacyJar> bestPerVersion = new java.util.LinkedHashMap<>();
            for (LegacyJar j : jars) {
                LegacyJar best = bestPerVersion.get(j.version);
                if (best == null || compareDeclared(j, e.getKey(), best, e.getKey()) > 0) bestPerVersion.put(j.version, j);
            }
            for (LegacyJar j : jars) {
                LegacyJar best = bestPerVersion.get(j.version);
                if (j == best || DUPLICATE_SKIPS.containsKey(j) || DUPLICATE_SKIPS.containsKey(best)) continue;
                // A jar that also holds a mod no other file has must not be dropped for its copy of this one: that mod would never load.
                // When the winner holds nothing the loser lacks, the loser (a superset) is kept instead.
                if (!onlyIn(j, byId).isEmpty()) {
                    if (onlyIn(best, byId).isEmpty() && modIds(j).containsAll(modIds(best))) {
                        bestPerVersion.put(j.version, j);
                        DUPLICATE_SKIPS.put(best, "another file holds the same mod (" + e.getKey() + ") together with mods this one lacks: " + j.fileName());
                        LOG.warn("Legacy Connector: {} and {} are two copies of the mod '{}'; {} also holds {}, so only it is loaded (remove the other from mods/).",
                                best.fileName(), j.fileName(), e.getKey(), j.fileName(), onlyIn(j, byId));
                    } else {
                        LOG.error("Legacy Connector: {} and {} both hold the mod '{}', and each also holds mods the other lacks ({} / {}); FML refuses one mod id in "
                                + "two files, so {} is not loaded and with it {} (remove the duplicate mod from one of the files).", j.fileName(), best.fileName(),
                                e.getKey(), onlyIn(j, byId), onlyIn(best, byId), j.fileName(), onlyIn(j, byId));
                        DUPLICATE_SKIPS.put(j, "another file holds the same mod (" + e.getKey() + "): " + best.fileName());
                    }
                    continue;
                }
                DUPLICATE_SKIPS.put(j, "another file holds the same mod (" + e.getKey() + ") in a newer version: " + best.fileName());
                LOG.warn("Legacy Connector: {} and {} are two copies of the mod '{}'; only {} is loaded (remove the other from mods/).",
                        j.fileName(), best.fileName(), e.getKey(), best.fileName());
            }
            if (bestPerVersion.size() < 2) continue;
            LegacyVersion primary = null;
            for (LegacyVersion v : bestPerVersion.keySet()) if (primary == null || v.ordinal() > primary.ordinal()) primary = v;
            for (var v : bestPerVersion.entrySet()) {
                if (v.getKey() == primary) continue;
                if (!sideBySide) {
                    DUPLICATE_SKIPS.put(v.getValue(), "another file holds the same mod (" + e.getKey() + ") for " + primary.id() + ": " + bestPerVersion.get(primary).fileName()
                            + " (experimental.sideBySideLibraries=false)");
                    continue;
                }
                units.add(new SideBySide.Unit(v.getKey(), e.getKey(), SideBySide.newIdFor(e.getKey(), v.getKey()), Set.of(),
                        "the " + primary.id() + " copy " + bestPerVersion.get(primary).fileName() + " has the same mod id"));
            }
        }
        return units;
    }

    private static Set<String> modIds(LegacyJar jar) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (LegacyModDecl m : jar.mods) ids.add(m.modernId());
        return ids;
    }

    /** The mod ids of the jar that no other (not skipped) file holds. */
    private static Set<String> onlyIn(LegacyJar jar, Map<String, List<LegacyJar>> byId) {
        Set<String> out = new java.util.LinkedHashSet<>();
        for (String id : modIds(jar)) {
            boolean elsewhere = false;
            for (LegacyJar other : byId.getOrDefault(id, List.of())) {
                if (other != jar && !DUPLICATE_SKIPS.containsKey(other)) elsewhere = true;
            }
            if (!elsewhere) out.add(id);
        }
        return out;
    }

    /**
     * Files without a mod (coremod-only jars and libraries) are not told apart by a mod id: a second byte-identical copy (a pack that keeps
     * every jar twice under two names) ran its coremod plugin and transformers twice. Identical copies are left out but one.
     */
    private static void dropIdenticalJars(List<LegacyJar> legacy) {
        Map<String, LegacyJar> byContent = new java.util.HashMap<>();
        Map<Long, List<LegacyJar>> bySize = new java.util.HashMap<>();
        for (LegacyJar j : legacy) {
            if (j.hasMods() || DUPLICATE_SKIPS.containsKey(j)) continue;
            try {
                bySize.computeIfAbsent(Files.size(j.existing()), k -> new ArrayList<>()).add(j);
            } catch (IOException | RuntimeException ignored) {
                // unreadable: left alone
            }
        }
        for (List<LegacyJar> same : bySize.values()) {
            if (same.size() < 2) continue;
            for (LegacyJar j : same) {
                String key;
                try (var in = Files.newInputStream(j.existing())) {
                    var digest = java.security.MessageDigest.getInstance("SHA-256");
                    byte[] buf = new byte[1 << 16];
                    for (int n; (n = in.read(buf)) > 0; ) digest.update(buf, 0, n);
                    key = j.version + ":" + java.util.HexFormat.of().formatHex(digest.digest());
                } catch (IOException | java.security.NoSuchAlgorithmException | RuntimeException ex) {
                    continue;
                }
                LegacyJar kept = byContent.putIfAbsent(key, j);
                if (kept == null) continue;
                DUPLICATE_SKIPS.put(j, "an identical copy of " + kept.fileName());
                LOG.warn("Legacy Connector: {} is an identical copy of {}; only {} is loaded (remove the other from mods/).", j.fileName(), kept.fileName(), kept.fileName());
            }
        }
    }

    private static int compareDeclared(LegacyJar a, String idA, LegacyJar b, String idB) {
        long[] na = numbers(declaredVersion(a, idA)), nb = numbers(declaredVersion(b, idB));
        for (int i = 0; i < Math.max(na.length, nb.length); i++) {
            long x = i < na.length ? na[i] : 0, y = i < nb.length ? nb[i] : 0;
            if (x != y) return Long.compare(x, y);
        }
        try {
            return Long.compare(Files.getLastModifiedTime(a.existing()).toMillis(), Files.getLastModifiedTime(b.existing()).toMillis());
        } catch (IOException | RuntimeException ex) {
            return 0;
        }
    }

    private static String declaredVersion(LegacyJar jar, String modernId) {
        return jar.mods.stream().filter(m -> m.modernId().equals(modernId)).map(m -> m.version).filter(java.util.Objects::nonNull).findFirst().orElse("");
    }

    /** The digit groups of a version string ("1.3.5 B3" gives 1, 3, 5, 3). */
    private static long[] numbers(String version) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d{1,9}").matcher(version);
        List<Long> out = new ArrayList<>();
        while (m.find()) out.add(Long.parseLong(m.group()));
        return out.stream().mapToLong(Long::longValue).toArray();
    }

    /** A jar whose mods are all client-only, on a dedicated server: FML never loaded it there. */
    private static boolean clientOnlyHere(LegacyJar jar) {
        return jar.hasMods() && "SERVER".equals(currentSide) && jar.mods.stream().allMatch(m -> m.clientSideOnly);
    }

    private static String skipReason(LegacyJar jar) {
        if (jar.otherVersionReason != null) return jar.otherVersionReason;
        Quarantine.Entry quarantined = Quarantine.matching(QUARANTINED, jar, currentSide);
        if (quarantined != null && quarantined.reason().startsWith(Quarantine.CLIENT_ONLY))
            return "client-only mod (" + quarantined.reason().substring(Quarantine.CLIENT_ONLY.length()) + "); not loaded on a dedicated server";
        if (quarantined != null) return "disabled because " + Quarantine.leftOutText(quarantined);
        String lib = LIBRARY_SKIPS.get(jar);
        if (lib != null) return lib;
        String noFallback = NativeLibraries1201.refusedFallback(jar, LibraryBridges.installedModernIds());
        if (noFallback != null) return noFallback;
        String dup = DUPLICATE_SKIPS.get(jar);
        if (dup != null) return dup;
        // A client-only mod (@Mod class under @SideOnly(CLIENT), or clientSideOnly = true) has nothing to do on a dedicated server: FML dropped it there.
        if (clientOnlyHere(jar)) {
            return "client-only mod (@SideOnly(CLIENT) mod class); not loaded on a dedicated server";
        }
        // A 1.12.2 library whose tweaker only installs its own class transformers (ChickenASM, needed by Forge Multipart) is kept as a library: other mods link against its classes.
        // Mixin loaders stay skipped (they bundle Mixin, which cannot load as a second copy).
        boolean libraryTweaker = jar.version == LegacyVersion.V1_12_2 && jar.tweakClass != null && !jar.tweakClass.toLowerCase(java.util.Locale.ROOT).contains("mixin");
        if (!jar.hasMods() && jar.tweakClass != null && !libraryTweaker) {
            return "LaunchWrapper tweaker (" + jar.tweakClass + ") with no @Mod; tweakers cannot run on modlauncher";
        }
        return null;
    }

    /**
     * Content hash of the jar + the loader's own content hash + runtime and shim index digests + the other legacy jars of its version: any
     * change re-translates. No hand-kept version number takes part (one existed until 0.5.2 and only duplicated {@link #LOADER_DIGEST}).
     */
    /** Keeps this launch's coremod proof for later launches of the same mod set (the published files are removed at every launch start). */
    private static void storeProof(Path store, String digest, Path evidence, Path requests, Path owner) {
        try {
            Files.createDirectories(store);
            Files.copy(evidence, store.resolve("evidence.tsv"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.copy(requests, store.resolve("requests.tsv"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(store.resolve("key.txt"), digest + "\n" + owner.toAbsolutePath().normalize() + "\n");
        } catch (IOException | RuntimeException e) {
            LOG.debug("Could not keep the coremod proof for later launches", e);
        }
    }

    /**
     * The stored coremod proof, when it was written for this mod set and all its files are there: published again (copied to the evidence and
     * request files) and its request owner returned; else null.
     */
    private static Path reusableProof(Path store, String digest, Path evidence, Path requests) {
        try {
            Path key = store.resolve("key.txt"), storedEvidence = store.resolve("evidence.tsv"), storedRequests = store.resolve("requests.tsv");
            if (!Files.isRegularFile(key) || !Files.isRegularFile(storedEvidence) || !Files.isRegularFile(storedRequests)) return null;
            List<String> lines = Files.readAllLines(key);
            if (lines.size() < 2 || !lines.get(0).equals(digest)) return null;
            Path owner = Path.of(lines.get(1));
            if (!Files.isRegularFile(owner)) return null;
            Files.copy(storedEvidence, evidence, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Files.copy(storedRequests, requests, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return owner;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String cacheName(LegacyJar jar, byte[] modSet) throws IOException {
        return baseName(jar) + "-" + HexFormat.of().formatHex(cacheDigest(jar, modSet)).substring(0, 16) + ".jar";
    }

    /** Key of the shared translation cache: the same digest as {@link #cacheName}, in full (64 hex digits), so entries cannot collide on a 64-bit prefix. */
    static String sharedKey(LegacyJar jar, byte[] modSet) throws IOException {
        return baseName(jar) + "-" + HexFormat.of().formatHex(cacheDigest(jar, modSet));
    }

    private static String baseName(LegacyJar jar) {
        String name = jar.fileName().replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.endsWith(".jar") || name.endsWith(".zip")) name = name.substring(0, name.length() - 4);
        return name;
    }

    private static byte[] cacheDigest(LegacyJar jar, byte[] modSet) throws IOException {
        MessageDigest md = SplitPackageResolver.sha256();
        md.update(fileDigest(jar.existing()));
        if ("false".equals(LoaderFlags.FORGE1201_SOFTLINK.get())) md.update("nosoftlink".getBytes(StandardCharsets.UTF_8));
        md.update(LOADER_DIGEST);
        // The runtime as translation sees it: the class files legacy coremods read (runtimeDigest); its shim surface is indexDigest.
        // Versions without legacy coremods (1.20.1) read no runtime class file while translating (RuntimeReads come only from coremods), so the
        // runtime part would only make their keys depend on the runtime build (or, without a reads record, on every file of it)
        if (runtimeDigest != null && org.kylepitcock.legacyconnector.loader.transform.LegacyCoreModTransformers.supports(jar.version)) md.update(runtimeDigest);
        if (indexDigest != null) md.update(indexDigest);
        if (modSet != null) md.update(modSet);
        translationSwitches(md, jar);
        if (org.kylepitcock.legacyconnector.loader.transform.AddonClassPatchers.any() && jar.version != null) org.kylepitcock.legacyconnector.loader.transform.AddonClassPatchers.updateDigest(md, jar.existing(), (jar.sourceVersion != null ? jar.sourceVersion : jar.version).id());
        org.kylepitcock.legacyconnector.loader.transform.compat.MixinAdmissionPolicy.updateDigest(md, jar);
        if (jar.version == LegacyVersion.V1_12_2 || jar.version == LegacyVersion.V1_7_10) {
            org.kylepitcock.legacyconnector.loader.transform.MixinToggleConfigs.updateDigest(md, jar.existing());
        }
        for (var e : jar.adoptedResources.entrySet()) {
            md.update(("|adopted=" + e.getKey()).getBytes(StandardCharsets.UTF_8));
            md.update(e.getValue());
        }
        return md.digest();
    }

    /**
     * The inputs of a translation that are neither bytes of the jar set nor the loader build: the source version a jar was detected as (1.2.5
     * hosting renames it to 1.4.7), whether 1.2.5 hosting is on, and every switch that changes translation (compat, workaround and debug
     * switches that are set to a non-default value, except paths). Nothing is added when none applies, so ordinary keys stay as they were.
     */
    private static void translationSwitches(MessageDigest md, LegacyJar jar) {
        StringBuilder sb = new StringBuilder();
        if (jar.sourceVersion != null && jar.sourceVersion != jar.version) sb.append("|source=").append(jar.sourceVersion);
        if (!Mc125Jars.enabled()) sb.append("|mc125=off");
        for (LoaderFlags f : LoaderFlags.values()) {
            if (f.category() != LoaderFlags.Category.COMPAT && f.category() != LoaderFlags.Category.WORKAROUND && f.category() != LoaderFlags.Category.DEBUG) continue;
            if (f.type() == LoaderFlags.Type.PATH || f == LoaderFlags.FORGE1201_SOFTLINK) continue;
            String v = f.nonDefaultValue();
            if (v != null) sb.append('|').append(f.property()).append('=').append(v);
        }
        if (sb.length() > 0) md.update(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The files of one cached translation, by the part names of {@link SharedCache}. */
    static Map<String, Path> sharedParts(Path out) {
        Map<String, Path> parts = new java.util.LinkedHashMap<>();
        parts.put("jar", out);
        parts.put("synth", out.resolveSibling(out.getFileName() + ".synth.txt"));
        parts.put("links", out.resolveSibling(out.getFileName() + ".links.txt"));
        parts.put("risk", out.resolveSibling(out.getFileName() + ".risk.txt"));
        parts.put("deps", depsFile(out));
        return parts;
    }

    /** What the translation in {@code out} asked about the mod set ({@link org.kylepitcock.legacyconnector.loader.transform.TranslationDeps}). */
    static Path depsFile(Path out) {
        return out.resolveSibling(out.getFileName() + ".deps.txt");
    }

    /**
     * The launch-wide part of a 1.20.1 translation's key (the per-jar part is its dependency file): everything {@link #modSetDigests} hashes
     * except the bytes of every jar and the native jar list. Jars that change other jars' classes as they are read (coremods, access
     * transformers) still count with their bytes.
     */
    private static byte[] baseDigest1201(List<LegacyJar> legacy, List<LibraryBridges.Bridge> bridges,
            org.kylepitcock.legacyconnector.loader.transform.CrossVersionPackages crossVersion, Map<LegacyVersion, Set<String>> bundledElsewhere,
            String crossFit) throws IOException {
        MessageDigest md = SplitPackageResolver.sha256();
        md.update("deps1|".getBytes(StandardCharsets.UTF_8));
        md.update(bridges.toString().getBytes(StandardCharsets.UTF_8));
        md.update(side().getBytes(StandardCharsets.UTF_8));
        for (LegacyJar jar : legacy) {
            boolean changesOthers = jar.coreModClass != null && !jar.coreModClass.isBlank() || jar.accessTransformer != null && !jar.accessTransformer.isBlank();
            if (!changesOthers) continue;
            md.update(fileDigest(jar.existing()));
            md.update(jar.droppedClasses.toString().getBytes(StandardCharsets.UTF_8));
        }
        md.update((crossVersion.fingerprint() + "|fmlIds=" + new java.util.TreeMap<>(LegacyModDecl.fmlIds()) + "|" + SideBySide.current().fingerprint()
                + "|fallbackLibs=" + org.kylepitcock.legacyconnector.loader.transform.Mc1201Tables.fallbackRootsKey()).getBytes(StandardCharsets.UTF_8));
        md.update(Integer.toString(bundledElsewhere.getOrDefault(LegacyVersion.V1_20_1, Set.of()).hashCode()).getBytes(StandardCharsets.UTF_8));
        md.update(("|crossVersion=" + !"false".equalsIgnoreCase(LoaderFlags.CROSS_VERSION.get()) + "|" + crossFit).getBytes(StandardCharsets.UTF_8));
        // which part of the key moved, when translations are not reused between launches
        LOG.info("Legacy Connector: 1.20.1 translation key parts: crossVersion {} fmlIds {} sideBySide {} fallbackLibs {} bundledElsewhere {} crossFit {} loader {} runtime {} index {}",
                shortHash(crossVersion.fingerprint()), shortHash(String.valueOf(new java.util.TreeMap<>(LegacyModDecl.fmlIds()))), shortHash(SideBySide.current().fingerprint()),
                shortHash(org.kylepitcock.legacyconnector.loader.transform.Mc1201Tables.fallbackRootsKey()),
                shortHash(String.valueOf(bundledElsewhere.getOrDefault(LegacyVersion.V1_20_1, Set.of()).hashCode())), shortHash(crossFit),
                LOADER_DIGEST == null ? "-" : hex(LOADER_DIGEST).substring(0, 8), runtimeDigest == null ? "-" : hex(runtimeDigest).substring(0, 8),
                indexDigest == null ? "-" : hex(indexDigest).substring(0, 8));
        return md.digest();
    }

    private static String shortHash(String s) {
        return hex(SplitPackageResolver.sha256().digest(String.valueOf(s).getBytes(StandardCharsets.UTF_8))).substring(0, 8);
    }

    /**
     * The {@code peer} answers of 1.20.1 dependency files: for a class name, the stamps (file digest and dropped classes) of the jars of the set
     * whose classes carry that name in the peer map, read from the jars' file lists (no class is parsed), built once per launch.
     */
    private static final class PeerAnswers {
        private final LegacyJarTransformer transformer;
        private final List<LegacyJar> legacy;
        private final List<LibraryBridges.Bridge> bridges;
        private final LegacyVersion version;
        private volatile Map<String, String> index;

        PeerAnswers(LegacyJarTransformer transformer, List<LegacyJar> legacy, List<LibraryBridges.Bridge> bridges, LegacyVersion version) {
            this.transformer = transformer;
            this.legacy = legacy;
            this.bridges = bridges;
            this.version = version;
        }

        String answer(String name) {
            String a = index().get(name);
            return a == null ? "-" : a;
        }

        private Map<String, String> index() {
            Map<String, String> i = index;
            if (i != null) return i;
            synchronized (this) {
                if (index != null) return index;
                Map<String, java.util.TreeSet<String>> by = new HashMap<>();
                // the jars scanPeers reads, in the same way
                for (LegacyJar jar : legacy) {
                    if (jar.version != version || skipReason(jar) != null || LibraryBridges.replacing(jar, bridges) != null || LibraryBridges.obsoleteReason(jar) != null) continue;
                    try {
                        String stamp = hex(fileDigest(jar.existing())).substring(0, 16) + (jar.droppedClasses.isEmpty() ? "" : "/" + Integer.toHexString(jar.droppedClasses.toString().hashCode()));
                        for (String n : transformer.peerNames1201(jar)) by.computeIfAbsent(n, k -> new java.util.TreeSet<>()).add(stamp);
                    } catch (IOException | RuntimeException e) {
                        // an unreadable jar answers nothing: a translation that used it is not reused
                        by.computeIfAbsent("(unreadable " + jar.fileName() + ")", k -> new java.util.TreeSet<>()).add("?");
                    }
                }
                Map<String, String> out = new HashMap<>();
                by.forEach((k, v) -> out.put(k, String.join(",", v)));
                return index = out;
            }
        }
    }

    /**
     * The data generation classes that run-time code of the 1.20.1 mod set builds, with their supertypes ({@code RuntimeProviders1201}), from every
     * legacy 1.20.1 jar's facts. A jar's facts are read from its code once and kept under {@code cache/runtime-providers/}, keyed by the jar's digest and
     * the loader build; built on the first question of a launch.
     */
    private static final class RuntimeProviderIndex {
        private final LegacyJarTransformer transformer;
        private final List<LegacyJar> legacy;
        private final List<LibraryBridges.Bridge> bridges;
        private final Path dir;
        private volatile org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.Index kept;

        RuntimeProviderIndex(LegacyJarTransformer transformer, List<LegacyJar> legacy, List<LibraryBridges.Bridge> bridges, Path dir) {
            this.transformer = transformer;
            this.legacy = legacy;
            this.bridges = bridges;
            this.dir = dir;
        }

        org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.Index kept() {
            var k = kept;
            if (k != null) return k;
            synchronized (this) {
                if (kept != null) return kept;
                String build = Integer.toHexString(loaderBuildId().hashCode());
                List<List<String>> all = new ArrayList<>();
                Set<Path> used = new HashSet<>();
                for (LegacyJar jar : legacy) {
                    if (jar.version != LegacyVersion.V1_20_1 || skipReason(jar) != null || LibraryBridges.replacing(jar, bridges) != null || LibraryBridges.obsoleteReason(jar) != null) continue;
                    try {
                        Path f = dir.resolve(hex(fileDigest(jar.existing())).substring(0, 24) + "-" + build + ".txt");
                        used.add(f);
                        List<String> facts;
                        if (Files.isRegularFile(f)) {
                            facts = Files.readAllLines(f, java.nio.charset.StandardCharsets.UTF_8);
                        } else {
                            TranslationPool.heartbeat();
                            facts = transformer.runtimeProviderFacts1201(jar);
                            Files.createDirectories(dir);
                            Path tmp = Files.createTempFile(dir, "facts", ".tmp");
                            Files.write(tmp, facts, java.nio.charset.StandardCharsets.UTF_8);
                            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                        }
                        all.add(facts);
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("Legacy Connector: could not read the run-time data generation facts of {}", jar.fileName(), e);
                    }
                }
                try (Stream<Path> files = Files.isDirectory(dir) ? Files.list(dir) : Stream.empty()) {
                    for (Path p : files.toList()) if (!used.contains(p)) Files.deleteIfExists(p);
                } catch (IOException e) {
                    LOG.debug("Legacy Connector: could not prune {}", dir, e);
                }
                Set<String> out = org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.closure(all);
                if (!out.isEmpty()) LOG.info("Legacy Connector: {} data generation class(es) are built at run time (with their super classes) and keep their code", out.size());
                return kept = new org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.Index(out,
                        org.kylepitcock.legacyconnector.loader.transform.RuntimeProviders1201.candidates(all));
            }
        }
    }

    private static byte[] indexDigest;
    /** The cached audit of each translated jar (see {@code AuditSidecar}); {@link #writeReport} puts them into {@code logs/legacyconnector-audit.json}. */
    private static final Map<LegacyJar, com.google.gson.JsonObject> AUDIT_SIDECARS = new java.util.concurrent.ConcurrentHashMap<>();
    /** The translation-time audits (each reads one translated jar; at most half the cores, beside the translation pool). */
    private static final java.util.concurrent.ExecutorService AUDIT_POOL = java.util.concurrent.Executors.newFixedThreadPool(
            Math.max(1, Runtime.getRuntime().availableProcessors() / 2), r -> {
                Thread t = new Thread(r, "legacyconnector-audit");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            });
    private static byte[] runtimeDigest;
    /** Digest of the loader's own jar: any change to the translator re-translates, without manual version bumps. */
    private static final byte[] LOADER_DIGEST = loaderDigest();

    /** The loader build id (the translation cache key's loader part), or empty when the build carries none. */
    static String loaderBuildId() {
        return new String(LOADER_DIGEST, java.nio.charset.StandardCharsets.UTF_8).trim();
    }

    private static byte[] loaderDigest() {
        try (InputStream in = LegacyModLocator.class.getClassLoader().getResourceAsStream("legacyconnector/loader-build-id.txt")) {
            if (in != null) return in.readAllBytes();
        } catch (IOException e) {
            LOG.debug("Legacy Connector: cannot read loader build id", e);
        }
        LOG.warn("Legacy Connector: loader build id missing; translation caches may be stale after updates");
        return new byte[0];
    }

    private static Path extractRuntime(Path cacheDir) throws IOException {
        EmbeddedJar runtime = EmbeddedJar.find(EMBEDDED_RUNTIME);
        if (runtime == null) {
            // development: the runtime mod is on the classpath already, loaded from its build folders; the key holds what translation
            // reads of it (RuntimeReads), not every file, so a rebuilt runtime keeps the translations it does not affect
            runtimeDigest = devRuntimeReadsDigest(cacheDir);
            return null;
        }
        byte[] whole = runtime.sha256();
        String hash = HexFormat.of().formatHex(whole).substring(0, 16);
        Path target = cacheDir.resolve("legacyconnector-runtime-" + hash + ".jar");
        if (!Files.exists(target)) runtime.extract(target);
        // like a development run: the key holds what translation reads of the runtime (RuntimeReads), not the whole jar, so a new
        // build whose shim index and coremod-visible classes are unchanged keeps every translation (each build used to re-translate all)
        embeddedRuntime = true;
        embeddedRuntimeJar = target;
        embeddedRuntimeWhole = whole;
        runtimeDigest = embeddedRuntimeReadsDigest(cacheDir, target, whole);
        return target;
    }

    /** Whether the runtime is the jar embedded in the loader (a game launch), not development build folders. */
    private static volatile boolean embeddedRuntime;
    private static volatile Path embeddedRuntimeJar;
    private static volatile byte[] embeddedRuntimeWhole;

    /**
     * Cache key for the embedded runtime: as {@link #devRuntimeReadsDigest}, the content (or absence) of the entries earlier translations read
     * ({@code RuntimeReads}), here from the runtime jar; the shim index is keyed on its own. Without a record yet, the whole jar ({@code whole}).
     */
    static byte[] embeddedRuntimeReadsDigest(Path cacheDir, Path runtimeJar, byte[] whole) {
        Path list = cacheDir.resolve(RUNTIME_READS);
        if (!Files.isRegularFile(list)) return whole;
        long started = System.nanoTime();
        MessageDigest md = SplitPackageResolver.sha256();
        md.update("runtime-reads".getBytes(StandardCharsets.UTF_8));
        int n = 0;
        try (ZipFile zip = new ZipFile(runtimeJar.toFile())) {
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).sorted().toList()) {
                boolean probe = line.startsWith("?");
                var e = zip.getEntry(probe ? line.substring(1) : line);
                md.update(line.getBytes(StandardCharsets.UTF_8));
                if (e == null || e.isDirectory()) md.update((byte) 0);
                else if (probe) md.update((byte) 1);
                else try (InputStream in = zip.getInputStream(e)) { md.update(in.readAllBytes()); }
                n++;
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: cannot read {}; the whole runtime counts", list, e);
            return whole;
        }
        LOG.info("Legacy Connector: runtime keyed on the {} class files legacy coremods read ({} ms)", n, (System.nanoTime() - started) / 1_000_000);
        return md.digest();
    }

    /** The runtime entries earlier translations read ({@code RuntimeReads}), one per line, kept in the cache folder. */
    private static final String RUNTIME_READS = "runtime-reads.txt";

    /**
     * Development cache key for the runtime: the shim index is keyed on its own, and translation reads nothing else of the runtime but
     * the class files legacy coremods load from it ({@code RuntimeReads}). Their content (or absence) is hashed, as recorded by earlier
     * launches. Without a runtime classes folder for coremods, or without a record yet, every runtime file counts, as before.
     */
    static byte[] devRuntimeReadsDigest(Path cacheDir) {
        String root = LoaderFlags.RUNTIME_CLASSES.get();
        Path list = cacheDir.resolve(RUNTIME_READS);
        if (root == null || !Files.isRegularFile(list)) return devRuntimeDigest();
        long started = System.nanoTime();
        MessageDigest md = SplitPackageResolver.sha256();
        md.update("runtime-reads".getBytes(StandardCharsets.UTF_8));
        Path dir = Path.of(root);
        int n = 0;
        try {
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).sorted().toList()) {
                boolean probe = line.startsWith("?");
                Path f = dir.resolve(probe ? line.substring(1) : line);
                md.update(line.getBytes(StandardCharsets.UTF_8));
                if (!Files.isRegularFile(f)) md.update((byte) 0);
                else if (probe) md.update((byte) 1);
                else md.update(Files.readAllBytes(f));
                n++;
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: cannot read {}; every runtime file counts", list, e);
            return devRuntimeDigest();
        }
        LOG.info("Legacy Connector: development runtime keyed on the {} class files legacy coremods read ({} ms)", n, (System.nanoTime() - started) / 1_000_000);
        return md.digest();
    }

    /** Whether a jar was translated in this launch: only then are the runtime reads of this mod set known (cache hits read nothing). */
    private static volatile boolean translatedThisLaunch;

    /**
     * Adds this launch's {@code RuntimeReads} to the record (a union: entries of other mod sets stay). A changed record changes the runtime
     * part of every cache key (the first record of a cache replaces the whole-runtime key), so the translations of this launch, made with
     * this very runtime, are carried over to their keys under the new record: without that, the next launch re-translated every jar.
     */
    private static void saveRuntimeReads(Path cacheDir, List<LegacyJar> legacy, Map<LegacyVersion, byte[]> modSet, Set<Path> keep) {
        if (writeRuntimeReads(cacheDir)) carryOverToNewRuntimeKey(cacheDir, legacy, modSet, keep);
    }

    private static void carryOverToNewRuntimeKey(Path cacheDir, List<LegacyJar> legacy, Map<LegacyVersion, byte[]> modSet, Set<Path> keep) {
        byte[] old = runtimeDigest;
        byte[] next = embeddedRuntime ? embeddedRuntimeReadsDigest(cacheDir, embeddedRuntimeJar, embeddedRuntimeWhole) : devRuntimeReadsDigest(cacheDir);
        if (next == null || java.util.Arrays.equals(old, next)) return;
        Map<Path, Path> moves = new java.util.LinkedHashMap<>();
        try {
            for (LegacyJar jar : legacy) {
                try {
                    runtimeDigest = old;
                    Path from = cacheDir.resolve(cacheName(jar, modSet.get(jar.version)));
                    if (!Files.isRegularFile(from) || !Files.isRegularFile(from.resolveSibling(from.getFileName() + ".synth.txt"))) continue;
                    runtimeDigest = next;
                    Path to = cacheDir.resolve(cacheName(jar, modSet.get(jar.version)));
                    Map<String, Path> a = sharedParts(from), b = sharedParts(to);
                    for (String part : a.keySet()) if (Files.isRegularFile(a.get(part))) moves.put(a.get(part), b.get(part));
                } catch (IOException | RuntimeException e) {
                    LOG.debug("Legacy Connector: cannot carry {} over to the new runtime key", jar.fileName(), e);
                }
            }
            for (var e : SYNTH_DEMAND.entrySet()) {
                if (!Files.isRegularFile(e.getKey())) continue;
                runtimeDigest = next;
                moves.put(e.getKey(), synthJarPath(cacheDir, (LegacyVersion) e.getValue()[0], (byte[]) e.getValue()[1]));
            }
        } finally {
            runtimeDigest = old; // the rest of this launch keeps the files it already uses
        }
        int carried = 0;
        for (var m : moves.entrySet()) {
            Path from = m.getKey(), to = m.getValue();
            if (from.equals(to)) continue;
            try {
                if (!Files.exists(to)) {
                    // a hard link: the translation is in use by this launch (Windows refuses to move an open jar) and costs no space twice
                    try {
                        Files.createLink(to, from);
                    } catch (IOException | UnsupportedOperationException e) {
                        Files.copy(from, to);
                    }
                }
                keep.add(to);
                carried++;
            } catch (IOException e) {
                LOG.debug("Legacy Connector: cannot carry {} over to {}", from, to, e);
            }
        }
        LOG.info("Legacy Connector: the record of runtime class files changed; {} cached file(s) carried over to the new key", carried);
    }

    /** Writes the union of the record and this launch's reads; true when the record changed (or was created). */
    private static boolean writeRuntimeReads(Path cacheDir) {
        if ((LoaderFlags.RUNTIME_CLASSES.get() == null && !embeddedRuntime) || !translatedThisLaunch) return false;
        var reads = org.kylepitcock.legacyconnector.loader.transform.RuntimeReads.entries();
        Path list = cacheDir.resolve(RUNTIME_READS);
        try {
            java.util.TreeSet<String> all = new java.util.TreeSet<>(reads);
            boolean existed = Files.isRegularFile(list);
            if (existed) for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) if (!line.isBlank()) all.add(line);
            if (existed && all.size() == Files.readAllLines(list, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).count()) return false;
            Files.write(list, all, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            LOG.debug("Legacy Connector: cannot write {}", list, e);
            return false;
        }
    }

    /**
     * In a development run the runtime comes from folders ({@code fml.modFolders=legacyconnector%%<dir>;...}), not from an embedded jar:
     * the content of those folders stands in for the jar's digest, so a rebuilt runtime re-translates without clearing the cache by hand.
     * Null when there are no such folders (the key then holds only the loader build and the shim index, as before).
     */
    static byte[] devRuntimeDigest() {
        String folders = System.getProperty("fml.modFolders");
        if (folders == null || folders.isBlank()) return null;
        MessageDigest md = SplitPackageResolver.sha256();
        boolean any = false;
        long started = System.nanoTime();
        for (String entry : folders.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
            int sep = entry.indexOf("%%");
            if (sep < 0 || !entry.substring(0, sep).equals("legacyconnector")) continue;
            Path dir = Path.of(entry.substring(sep + 2));
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.walk(dir)) {
                for (Path f : (Iterable<Path>) files.filter(Files::isRegularFile).sorted()::iterator) {
                    md.update(dir.relativize(f).toString().replace('\\', '/').getBytes(StandardCharsets.UTF_8));
                    md.update(Files.readAllBytes(f));
                }
                any = true;
            } catch (IOException | RuntimeException e) {
                LOG.debug("Legacy Connector: cannot hash runtime folder {}", dir, e);
            }
        }
        if (!any) return null;
        LOG.info("Legacy Connector: development runtime hashed for the translation cache in {} ms", (System.nanoTime() - started) / 1_000_000);
        return md.digest();
    }

    /** Inspections of the mod archives started in parallel by {@link #prefetchInspections}; each is taken once. */
    private static final java.util.concurrent.ConcurrentHashMap<Path, java.util.concurrent.Future<LegacyJar>> PREFETCHED = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Starts {@link LegacyJarInspector#inspect} of every mod archive on all cores. Reading the archives one at a time (class headers,
     * annotations, a pack of a few hundred jars) kept the launcher busy for seconds before anything else could happen; the loop over
     * the folders still decides everything in its own order and only takes the finished result.
     */
    private static void prefetchInspections(List<Path> dirs, ILaunchContext context) {
        PREFETCHED.clear();
        List<Path> archives = new ArrayList<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(f -> isModArchive(f) && !context.isLocated(f)).forEach(archives::add);
            } catch (IOException | RuntimeException e) {
                // listed again by the loop, which reports it
            }
        }
        if (archives.size() < 4) return;
        int threads = Math.max(1, Math.min(archives.size(), Runtime.getRuntime().availableProcessors() - 1));
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "Legacy Connector jar inspection");
            t.setDaemon(true);
            return t;
        });
        for (Path archive : archives) PREFETCHED.put(archive, pool.submit(() -> LegacyJarInspector.inspect(archive)));
        pool.shutdown();
    }

    /** The prefetched inspection of an archive, or a fresh one (another path, or the prefetch failed: the error is the plain call's). */
    private static LegacyJar inspectPrefetched(Path path) throws IOException {
        java.util.concurrent.Future<LegacyJar> pending = PREFETCHED.remove(path);
        if (pending != null) {
            try {
                return pending.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (java.util.concurrent.ExecutionException e) {
                // inspected again below, so the error surfaces exactly as before
            }
        }
        return LegacyJarInspector.inspect(path);
    }

    private static final String CROSS_FILLS = org.kylepitcock.legacyconnector.loader.transform.CrossFillTable.RESOURCE;

    /** A resource of the runtime: from its jar, or in a development run from the {@code fml.modFolders} folders or the class path. Null when absent. */
    private static InputStream runtimeResource(Path runtimeJar, String name) {
        try {
            if (runtimeJar != null) {
                try (ZipFile zip = new ZipFile(runtimeJar.toFile())) {
                    ZipEntry e = zip.getEntry(name);
                    if (e != null) try (InputStream in = zip.getInputStream(e)) {
                        return new java.io.ByteArrayInputStream(in.readAllBytes());
                    }
                }
            }
            for (String entry : System.getProperty("fml.modFolders", "").split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
                int sep = entry.indexOf("%%");
                if (sep < 0) continue;
                Path file = Path.of(entry.substring(sep + 2)).resolve(name);
                if (Files.isRegularFile(file)) return Files.newInputStream(file);
            }
        } catch (IOException e) {
            LOG.warn("Legacy Connector: cannot read {} of the runtime", name, e);
        }
        return LegacyModLocator.class.getClassLoader().getResourceAsStream(name);
    }

    private static ShimIndex loadShimIndex(Path runtimeJar) throws IOException {
        byte[] data = null;
        String override = LoaderFlags.SHIM_INDEX.get();
        if (override != null && Files.exists(Path.of(override))) {
            data = Files.readAllBytes(Path.of(override));
        } else if (runtimeJar != null) {
            try (ZipFile zip = new ZipFile(runtimeJar.toFile())) {
                ZipEntry e = zip.getEntry(ShimIndex.RESOURCE);
                if (e != null) try (InputStream in = zip.getInputStream(e)) {
                    data = in.readAllBytes();
                }
            }
        }
        if (data == null) {
            try (InputStream in = LegacyModLocator.class.getClassLoader().getResourceAsStream(ShimIndex.RESOURCE)) {
                if (in != null) data = in.readAllBytes();
            }
        }
        if (data == null) {
            LOG.warn("Legacy Connector: no shim index found; link checking and duplicate-class removal are disabled");
            return ShimIndex.empty();
        }
        indexDigest = SplitPackageResolver.sha256().digest(data);
        return ShimIndex.read(new java.io.ByteArrayInputStream(data));
    }

    /** Jars with a mod whose required dependency is missing, and the plain-words messages (first lines of their report entry). */
    private static final Map<LegacyJar, List<String>> MISSING_DEPENDENCIES = new java.util.LinkedHashMap<>();

    private static void writeReport(Path gameDir, Map<LegacyJar, String> outcomes, SplitPackageResolver.Outcome split) {
        Path report = gameDir.resolve("logs").resolve("legacyconnector-report.txt");
        try {
            Files.createDirectories(report.getParent());
            try (Writer w = Files.newBufferedWriter(report, StandardCharsets.UTF_8)) {
                w.write("Legacy Connector " + Provenance.translatorVersion() + " legacy mod report - " + LocalDateTime.now() + "\n");
                w.write("=".repeat(78) + "\n\n");
                for (var e : outcomes.entrySet()) {
                    LegacyJar jar = e.getKey();
                    w.write(jar.fileName() + "  [" + jar.version.id() + ", " + jar.versionEvidence + "]\n");
                    for (String missing : MISSING_DEPENDENCIES.getOrDefault(jar, List.of())) w.write("  MISSING DEPENDENCY: " + missing + "\n");
                    for (LegacyModDecl mod : jar.mods) {
                        w.write("  mod " + mod.legacyId + " -> " + mod.modernId() + "  (" + mod.name + " " + mod.version + ")\n");
                    }
                    if (jar.coreModClass != null) {
                        w.write("  WARNING: ships a coremod (" + jar.coreModClass + "): its plugin runs and its bytecode transformers are applied to mod\n"
                                + "           classes. Hooks it puts into Minecraft's own classes are replayed only at the places the layer offers (see the\n"
                                + "           coremod hook line in the log); features behind other patches of Minecraft code are missing.\n");
                    }
                    if (jar.mixinConfigs != null) {
                        w.write("  " + LegacyModReportNotes.mixinStatus(jar.version, jar.mixinConfigs) + "\n");
                    }
                    if (jar.accessTransformer != null) w.write("  NOTE: legacy access transformer " + jar.accessTransformer + " applied to the other mods' classes it names (shim members are public).\n");
                    for (String n : jar.notes) w.write("  note: " + n + "\n");
                    String outcome = e.getValue();
                    w.write(outcome.startsWith("  ") ? outcome : "  " + outcome + "\n");
                    w.write("\n");
                }
                if (!unreadableNotes.isEmpty()) {
                    w.write("Archives that could not be read (skipped):" + System.lineSeparator());
                    for (String n : unreadableNotes) w.write("  " + n + System.lineSeparator());
                    w.write(System.lineSeparator());
                }
                if (!notSupportedNotes.isEmpty()) {
                    w.write("Mods of a Minecraft version that is not supported yet:" + System.lineSeparator());
                    for (String n : notSupportedNotes) w.write("  " + n + System.lineSeparator());
                    w.write(System.lineSeparator());
                }
                if (!LegacyJarInspector.pinnedNativeNotes().isEmpty()) {
                    w.write("NeoForge mods for another Minecraft version (left to the game):" + System.lineSeparator());
                    for (String n : LegacyJarInspector.pinnedNativeNotes()) w.write("  " + n + System.lineSeparator());
                    w.write(System.lineSeparator());
                }
                if (!liteNotes.isEmpty()) {
                    w.write("Files that are not Forge mods:" + System.lineSeparator());
                    for (String n : liteNotes) w.write("  " + n + System.lineSeparator());
                    w.write(System.lineSeparator());
                }
                if (!libraryNotes.isEmpty()) {
                    w.write("Bundled libraries (Scala, trove, ...):\n");
                    for (String n : libraryNotes) w.write("  " + n + "\n");
                    w.write("\n");
                }
                if (!split.sharedPackages().isEmpty()) {
                    w.write("Packages shared by several jars (moved to " + split.sharedLibrary().getFileName() + "):\n");
                    for (String p : split.sharedPackages()) w.write("  " + p.replace('/', '.') + "\n");
                }
            }
            writeAuditJson(report.resolveSibling("legacyconnector-audit.json"));
            LOG.info("Legacy Connector: wrote compatibility report to {}", report);
        } catch (IOException e) {
            LOG.warn("Legacy Connector: could not write report", e);
        }
    }

    /** The full machine-readable audit of every translated jar, for the bug report bundle and tools/compat/audit_report.py. */
    private static void writeAuditJson(Path file) {
        try {
            if (AUDIT_SIDECARS.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            com.google.gson.JsonArray all = new com.google.gson.JsonArray();
            AUDIT_SIDECARS.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey(java.util.Comparator.comparing(LegacyJar::fileName)))
                    .forEach(e -> {
                        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
                        o.addProperty("jar", e.getKey().fileName());
                        o.addProperty("mc", e.getKey().version.id());
                        o.add("mods", modsJson(e.getKey()));
                        o.add("audit", e.getValue().getAsJsonObject("audit"));
                        all.add(o);
                    });
            Files.writeString(file, new com.google.gson.Gson().toJson(all), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not write the audit file", e);
        }
    }

    private static com.google.gson.JsonArray modsJson(LegacyJar jar) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (LegacyModDecl m : jar.mods) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("id", m.legacyId);
            o.addProperty("name", m.name);
            o.addProperty("version", m.version);
            a.add(o);
        }
        return a;
    }

    @Override
    public String toString() {
        return "Legacy Connector legacy mod locator";
    }
}
