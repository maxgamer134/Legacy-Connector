package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Recognises Forge-era FML language providers. A class of its own, without FML types: the offline gap report ({@code tools/Gap1201}) asks it too, and
 * {@link LegacyModLocator} cannot load there (it implements an FML interface the report's class path does not hold).
 */
public final class ForgeLanguageProviders {
    private ForgeLanguageProviders() {}

    /**
     * A jar of the Forge era that is, or nests under {@code META-INF/jarjar/}, an FML language provider ({@code FMLModType: LANGPROVIDER}: Forge's Kotlin for
     * Forge 4.x, Scala providers). NeoForge 1.21.1's FML has no such type and stops the launch on it. A jar with {@code neoforge.mods.toml} is not taken,
     * and neither is an ordinary mod that only carries a provider of a language 1.21.1 has ({@link #carriedLanguages}): its translation leaves the nested
     * provider out.
     */
    public static boolean isProvider(Path archive) {
        Scan s = scan(archive);
        if (s == null || s.neoForge()) return false;
        if (s.ordinaryMod() && languagesOf(s.providers()) != null) return false;
        return s.ownProvider() || s.nestedProvider();
    }

    /**
     * The languages of the providers a jar carries in its nested jars, by the language's name in {@code mods.toml}; empty without one. Null when one of them
     * is no language that has a NeoForge 1.21.1 build (the Fabric loader for Forge is such a provider: a mod carrying it is a platform of its own).
     */
    static Set<String> carriedLanguages(Path archive) {
        Scan s = scan(archive);
        return s == null ? null : languagesOf(s.providers());
    }

    private static Set<String> languagesOf(Set<String> providers) {
        Set<String> languages = new java.util.TreeSet<>();
        for (String cls : providers) {
            if (cls.startsWith("thedarkcolour.kotlinforforge.")) languages.add("kotlinforforge");
            else if (cls.toLowerCase(java.util.Locale.ROOT).contains("scala")) languages.add(Forge1201Holdbacks.SCALA_PROVIDER);
            else return null;
        }
        return languages;
    }

    /**
     * What one reading of a jar told: it has a {@code neoforge.mods.toml} (nothing else is read then), its own manifest says LANGPROVIDER, it is a mod of the
     * Java loader, a nested jar says LANGPROVIDER, and the loader classes it and its nested jars declare.
     */
    private record Scan(boolean neoForge, boolean ownProvider, boolean ordinaryMod, boolean nestedProvider, Set<String> providers) {}

    private record Key(Path jar, long size, long modified) {}

    private static final java.util.Map<Key, Scan> SCANS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Jars read so far (for the test that each is read once). */
    static final java.util.concurrent.atomic.AtomicInteger READS = new java.util.concurrent.atomic.AtomicInteger();

    /** The jar's scan, read once per start; null when it cannot be read. */
    private static Scan scan(Path archive) {
        try {
            var attributes = java.nio.file.Files.readAttributes(archive, java.nio.file.attribute.BasicFileAttributes.class);
            Key key = new Key(archive.toAbsolutePath(), attributes.size(), attributes.lastModifiedTime().toMillis());
            Scan known = SCANS.get(key);
            if (known == null) SCANS.put(key, known = read(archive));
            return known;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Looks the entries up in the jar's central directory and unpacks only the ones asked about and the nested jars. */
    private static Scan read(Path archive) throws IOException {
        READS.incrementAndGet();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) return new Scan(true, false, false, false, Set.of());
            ArchiveBudget budget = ArchiveBudget.inMemory(), classBudget = ArchiveBudget.inMemory();
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF"), toml = zip.getEntry("META-INF/mods.toml"), service = zip.getEntry(SERVICE);
            boolean ownProvider = false, ordinary = false, nestedProvider = false;
            Set<String> providers = new HashSet<>();
            if (manifest != null) try (InputStream in = zip.getInputStream(manifest)) {
                ownProvider = langProviderManifest(budget.read(in));
            }
            if (toml != null && !ownProvider) try (InputStream in = zip.getInputStream(toml)) {
                String loader = ModsToml.value(new String(budget.read(in), java.nio.charset.StandardCharsets.UTF_8), "modLoader");
                ordinary = loader != null && (loader.strip().equalsIgnoreCase("javafml") || loader.strip().equalsIgnoreCase("lowcodefml"));
            }
            if (service != null) try (InputStream in = zip.getInputStream(service)) {
                serviceClasses(budget.read(in), providers);
            }
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                if (!org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(e.getName())) continue;
                byte[] nested;
                try (InputStream in = zip.getInputStream(e)) {
                    nested = budget.read(in);
                }
                nestedProvider |= nestedLanguageProvider(nested, 1, budget);
                providerClasses(new java.io.ByteArrayInputStream(nested), providers, 1, classBudget);
            }
            return new Scan(false, ownProvider, ordinary, nestedProvider, Set.copyOf(providers));
        }
    }

    static boolean nestedLanguageProvider(byte[] data, int depth, ArchiveBudget budget) {
        if (depth > 3) return false;
        try (java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data))) {
            for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
                String n = e.getName();
                if (n.equals("META-INF/MANIFEST.MF") && langProviderManifest(budget.read(zin))) return true;
                if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(n) && nestedLanguageProvider(budget.read(zin), depth + 1, budget)) return true;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }

    private static final String SERVICE = "META-INF/services/net.minecraftforge.forgespi.language.IModLanguageProvider";

    /**
     * Whether the NeoForge 1.21.1 build of {@code provider} is installed; {@code installed} is {@link Forge1201Holdbacks#languageTokens}. Both builds keep
     * their loader class in one package. Scorge has no such build: its mods run on the Scala provider.
     */
    static boolean nativeBuildInstalled(Path provider, Set<String> installed) {
        Scan s = scan(provider);
        if (s == null) return false;
        for (String cls : s.providers()) {
            int dot = cls.lastIndexOf('.');
            String language = cls.contains(".scorge.") ? Forge1201Holdbacks.SCALA_PROVIDER : dot < 0 ? cls : cls.substring(0, dot);
            if (Forge1201Holdbacks.provided(language, installed)) return true;
        }
        return false;
    }

    /** The loader classes a jar and the jars in it declare. */
    private static void providerClasses(InputStream jar, Set<String> out, int depth, ArchiveBudget budget) throws IOException {
        if (depth > 3) return;
        java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(jar);
        for (ZipEntry e = zin.getNextEntry(); e != null; e = zin.getNextEntry()) {
            if (e.getName().equals(SERVICE)) {
                serviceClasses(budget.read(zin), out);
            } else if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(e.getName())) {
                providerClasses(new java.io.ByteArrayInputStream(budget.read(zin)), out, depth + 1, budget);
            }
        }
    }

    private static void serviceClasses(byte[] service, Set<String> out) {
        for (String line : new String(service, java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
            String cls = line.replaceAll("#.*", "").strip();
            if (!cls.isEmpty()) out.add(cls);
        }
    }

    private static boolean langProviderManifest(byte[] manifest) throws IOException {
        String type = new java.util.jar.Manifest(new java.io.ByteArrayInputStream(manifest)).getMainAttributes().getValue("FMLModType");
        return type != null && type.strip().equalsIgnoreCase("LANGPROVIDER");
    }
}
