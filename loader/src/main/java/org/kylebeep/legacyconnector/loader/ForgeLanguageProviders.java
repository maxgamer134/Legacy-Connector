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
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) return false;
            if (ordinaryMod(zip) && carriedLanguages(archive) != null) return false;
            ArchiveBudget budget = ArchiveBudget.inMemory();
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (n.equals("META-INF/MANIFEST.MF")) {
                    try (InputStream in = zip.getInputStream(e)) {
                        if (langProviderManifest(budget.read(in))) return true;
                    }
                } else if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(n)) {
                    try (InputStream in = zip.getInputStream(e)) {
                        if (nestedLanguageProvider(budget.read(in), 1, budget)) return true;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }

    /** Whether the jar is itself a mod of the Java loader. */
    private static boolean ordinaryMod(ZipFile zip) throws IOException {
        ZipEntry toml = zip.getEntry("META-INF/mods.toml"), manifest = zip.getEntry("META-INF/MANIFEST.MF");
        if (toml == null) return false;
        ArchiveBudget budget = ArchiveBudget.inMemory();
        if (manifest != null) try (InputStream in = zip.getInputStream(manifest)) {
            if (langProviderManifest(budget.read(in))) return false;
        }
        try (InputStream in = zip.getInputStream(toml)) {
            String loader = ModsToml.value(new String(budget.read(in), java.nio.charset.StandardCharsets.UTF_8), "modLoader");
            return loader != null && (loader.strip().equalsIgnoreCase("javafml") || loader.strip().equalsIgnoreCase("lowcodefml"));
        }
    }

    /**
     * The languages of the providers a jar carries in its nested jars, by the language's name in {@code mods.toml}; empty without one. Null when one of them
     * is no language that has a NeoForge 1.21.1 build (the Fabric loader for Forge is such a provider: a mod carrying it is a platform of its own).
     */
    static Set<String> carriedLanguages(Path archive) {
        Set<String> classes = new HashSet<>();
        try (InputStream in = java.nio.file.Files.newInputStream(archive)) {
            providerClasses(in, classes, 0, ArchiveBudget.inMemory());
        } catch (IOException | RuntimeException e) {
            return null;
        }
        Set<String> languages = new java.util.TreeSet<>();
        for (String cls : classes) {
            if (cls.startsWith("thedarkcolour.kotlinforforge.")) languages.add("kotlinforforge");
            else if (cls.toLowerCase(java.util.Locale.ROOT).contains("scala")) languages.add(Forge1201Holdbacks.SCALA_PROVIDER);
            else return null;
        }
        return languages;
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
        Set<String> classes = new HashSet<>();
        try (InputStream in = java.nio.file.Files.newInputStream(provider)) {
            providerClasses(in, classes, 0, ArchiveBudget.inMemory());
        } catch (IOException | RuntimeException e) {
            return false;
        }
        for (String cls : classes) {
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
                for (String line : new String(budget.read(zin), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                    String cls = line.replaceAll("#.*", "").strip();
                    if (!cls.isEmpty()) out.add(cls);
                }
            } else if (org.kylebeep.legacyconnector.loader.transform.NestedCopies1201.nestedJarPath(e.getName())) {
                providerClasses(new java.io.ByteArrayInputStream(budget.read(zin)), out, depth + 1, budget);
            }
        }
    }

    private static boolean langProviderManifest(byte[] manifest) throws IOException {
        String type = new java.util.jar.Manifest(new java.io.ByteArrayInputStream(manifest)).getMainAttributes().getValue("FMLModType");
        return type != null && type.strip().equalsIgnoreCase("LANGPROVIDER");
    }
}
