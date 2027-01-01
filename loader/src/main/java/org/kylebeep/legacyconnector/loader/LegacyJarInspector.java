package org.kylebeep.legacyconnector.loader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Decides whether a jar is a legacy Forge mod and, if so, which {@link LegacyVersion} family it targets.
 *
 * <p>Detection never trusts a single signal: mcmod.info is optional and often wrong, so the inspector
 * also reads the {@code @Mod} annotation and counts which FML package the bytecode links against.</p>
 */
public final class LegacyJarInspector {
    static final String MOD_1_7 = "Lcpw/mods/fml/common/Mod;";
    static final String MOD_1_12 = "Lnet/minecraftforge/fml/common/Mod;";

    private LegacyJarInspector() {}

    private static final java.util.Set<Path> DERIVATIVES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** True once if the last {@link #inspect} of this path found a translated jar (it carries a provenance watermark). */
    /** True when a zip in mods/ holds class files (a mod distributed as a zip, as most 1.5.2 ones were) rather than only resources. */
    public static boolean zipHasClasses(Path path) {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (entries.nextElement().getName().endsWith(".class")) return true;
            }
        } catch (IOException | RuntimeException e) {
            // not a readable zip: leave it to whoever else looks at it
        }
        return false;
    }

    static boolean takeDerivative(Path path) {
        return DERIVATIVES.remove(path);
    }

    /** Classes a ModLoader mod's class chain ends in: BaseMod, ModLoaderMP's BaseModMp (an SMP mod) and Forge 3.x's NetworkMod (which extends BaseMod). */
    private static final java.util.Set<String> MODLOADER_BASES = java.util.Set.of("BaseMod", "net/minecraft/src/BaseMod", "BaseModMp", "net/minecraft/src/BaseModMp",
            "forge/NetworkMod", "net/minecraft/src/forge/NetworkMod");

    /**
     * The line of 1.4 to 1.6 the folder stands for ({@code NeighbourNames.lineOfFolder}), or null when the jar is plainly of an older game: written in the letters of 1.0 to 1.3.2 or Beta,
     * or on the Forge API from before 1.3 (older builds of this layer sorted such jars into {@code mods/1.4.7/}).
     */
    private static String folderLine(ZipFile zip, String folder) {
        String line = org.kylebeep.legacyconnector.loader.transform.NeighbourNames.lineOfFolder(zip, folder);
        if (line == null || Mc125Jars.usesPre13Forge(zip)) return null;
        double[] shares = NotchFingerprint.scores(zip);
        if (shares == null) return line; // too few names to speak against the folder
        double here = shares[line.equals("1.4.7") ? 0 : line.equals("1.5.2") ? 1 : 2];
        if (here >= 0.85) return line;
        double older = Math.max(Math.max(Mc125Jars.score(zip), Mc132Jars.score(zip)), BetaJars.betaShare(zip));
        for (McEarlyJars.Era e : McEarlyJars.Era.values()) older = Math.max(older, McEarlyJars.measure(e, zip)[0]);
        return org.kylebeep.legacyconnector.loader.transform.NeighbourNames.plainlyElsewhere(here, older) ? null : line;
    }

    /** Whether a {@code mod_*} class of the default package (or {@code net/minecraft/src}) leaves the jar towards a class in a package that is neither Java's, the game's nor the loader's. */
    static boolean extendsAnotherModsClass(String modClass, java.util.Map<String, String> supers) {
        if (modClass.indexOf('/') >= 0 && !modClass.startsWith("net/minecraft/src/")) return false;
        String c = modClass;
        for (int hop = 0; hop < 12 && supers.containsKey(c); hop++) c = supers.get(c);
        return c != null && !supers.containsKey(c) && c.indexOf('/') > 0 && !c.startsWith("java/") && !c.startsWith("javax/") && !c.startsWith("net/minecraft/")
                && !c.startsWith("cpw/mods/fml/") && !c.startsWith("net/minecraftforge/") && !c.startsWith("forge/") && !c.startsWith("org/lwjgl/");
    }

    /**
     * Returns null if the jar is not a legacy Forge mod (e.g. it is a modern NeoForge/Forge/Fabric mod).
     */
    /** FML's version file next to its loader class: a Forge or FML release jar, not a mod built against it. */
    static boolean legacyPlatformJar(ZipFile zip) {
        return zip.getEntry("fmlversion.properties") != null
                && (zip.getEntry("cpw/mods/fml/common/Loader.class") != null || zip.getEntry("net/minecraftforge/fml/common/Loader.class") != null);
    }

    /**
     * A jar nested in a Forge 1.20.1 jar. One whose {@code mods.toml} names no Minecraft version, no Forge version and no data pack format
     * ({@code loaderVersion = "*"}, no dependencies: Dynamic Crosshair's API) says nothing about its version by itself, but it was built with the jar
     * around it. Left as it was, FML took it for a library below the game's layer, and its first use of a Minecraft class failed with an
     * IllegalAccessError. A jar that names an {@code FMLModType} of its own (MixinSquared) keeps it.
     */
    public static LegacyJar inspectNested(Path path) throws IOException {
        LegacyJar jar = inspect(path);
        if (jar != null) return jar;
        try (ZipFile zip = new ZipFile(path.toFile())) {
            if (ConnectorPlaceholder.is(zip)) return null;
            ZipEntry toml = zip.getEntry("META-INF/mods.toml");
            if (toml == null || zip.getEntry("META-INF/neoforge.mods.toml") != null) return null;
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifest != null) {
                try (InputStream in = zip.getInputStream(manifest)) {
                    if (new java.util.jar.Manifest(in).getMainAttributes().getValue("FMLModType") != null) return null;
                }
            }
            String text;
            try (InputStream in = zip.getInputStream(toml)) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            String mc = dependencyRange(text, "minecraft");
            if (mc != null && !mc.contains("${") && !namesNoVersion(mc) || forgeMajor(text) >= 0 || dependencyRange(text, "neoforge") != null) return null;
            if (!namesForge(zip)) return null;
            return inspectForge1201(zip, path, "META-INF/mods.toml", "nested in a Forge 1.20.1 jar; its mods.toml names no version and its classes name Forge classes");
        }
    }

    private static boolean namesForge(ZipFile zip) throws IOException {
        for (var entries = zip.entries(); entries.hasMoreElements(); ) {
            ZipEntry entry = entries.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                if (new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains("net/minecraftforge/")) return true;
            }
        }
        return false;
    }

    public static LegacyJar inspect(Path path) throws IOException {
        LegacyJar jar = inspectContent(path);
        String overruled = jar == null ? null : overruledFolder(path, jar);
        if (overruled != null) jar.notes.add(overruled);
        return jar;
    }

    /**
     * The report's line for a jar that is read as another line's than its version folder says: the folder decides the line and the letters the release within it, but a jar that is plainly
     * something else goes by what it is. Null when the folder agrees or is no version folder.
     */
    static String overruledFolder(Path path, LegacyJar jar) {
        String folder = path.getParent() == null || path.getParent().getFileName() == null ? null : path.getParent().getFileName().toString();
        if (folder == null || jar.version == null || !VersionFolders.ALL.contains(folder)) return null;
        String release = jar.neighbour != null ? jar.neighbour : jar.sourceVersion != null ? jar.sourceVersion.id() : jar.version.id();
        if (lineOf(folder).equals(lineOf(release))) return null;
        return "It lies in mods/" + folder + "/, but it is a Minecraft " + release + " mod and is read as one: it belongs in mods/" + release + "/";
    }

    /** The supported version a version folder or release is read as (1.7.2 and 1.7.10 are one line). */
    private static String lineOf(String release) {
        String base = org.kylebeep.legacyconnector.loader.transform.NeighbourNames.baseOf(release);
        if (base != null) return base;
        if (Mc125Jars.isFolder(release)) return Mc125Jars.FOLDER;
        return release.equals(Mc132Jars.NEIGHBOUR) ? Mc132Jars.FOLDER : release.equals("1.7.2") ? "1.7.10" : release;
    }

    private static LegacyJar inspectContent(Path path) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            // Legacy Connector itself, whatever the file is called (a second copy of the jar in mods/ is not a legacy mod:
            // translating it puts the loader's packages in two modules and the game does not start).
            if (zip.getEntry("org/kylebeep/legacyconnector/loader/LegacyModLocator.class") != null) return null;
            // A legacy Forge or FML distribution itself (the universal or server jar a 1.2.5-1.12.2 pack ships): it is the platform the layer
            // stands in for, not a mod. Hosting it puts a second copy of FML's loader classes next to the shim's.
            if (legacyPlatformJar(zip)) return null;
            // A translated jar out of someone's cache (see Provenance): reported to the locator, which refuses it.
            if (zip.getEntry(Provenance.RESOURCE) != null) {
                DERIVATIVES.add(path);
                return null;
            }
            // A NeoForge library: it registers NeoForge's own FML services (a language loader, a mod file locator or reader), which no Forge-era jar
            // can carry (they are NeoForge 20.2+ interfaces). It is loaded as it is, never translated (The Impossible Library ships its NeoForge 1.21
            // code beside its 1.12 and 1.16 code).
            if (neoForgeSpiServices(zip)) return null;
            // a Fabric mod whose mods.toml only asks for Sinytra Connector: the Fabric lane's, or Connector's own
            if (ConnectorPlaceholder.is(zip)) return null;
            // A ModLauncher transformation service with no mod metadata (Forge 1.17 to 1.20.1 ran it from mods/): a 1.20.1 game library whose service
            // the runtime runs before the game reads its options (LegacyServices1201)
            List<String> services = org.kylebeep.legacyconnector.loader.transform.LegacyServices1201.services(zip);
            if (!services.isEmpty()) {
                LegacyJar jar = new LegacyJar(path);
                readManifest(zip, jar);
                jar.version = LegacyVersion.V1_20_1;
                jar.versionEvidence = "ModLauncher transformation service without mod metadata (Forge 1.17 to 1.20.1 loaded it from mods/): " + String.join(", ", services);
                jar.transformationServices.addAll(services);
                jar.serviceId = serviceId(zip);
                return jar;
            }
            // A Forge 1.20.1 mod speaks mods.toml: it is ours (in-place remap), unlike a NeoForge or later Forge mod.
            // (multi-loader jars also carry fabric.mod.json / quilt.mod.json: those stay, and nothing here loads the jar by them)
            // (not when mods.toml is a template left in a 1.7.x jar: mcmod.info, no minecraft dependency, cpw.mods.fml code and no net.minecraftforge.fml code)
            boolean templateToml = strayTemplateModsToml(zip) || mismatchedEarlyModsToml(zip, path) || staleForgeModsToml(zip, path) || universalLegacyJar(zip);
            // A 1.20.x jar that ships neoforge.mods.toml too (Terralith: both files, the same text, Minecraft pinned to [1.20,1.21)) is no NeoForge 1.21.1 mod:
            // NeoForge would reject it or ignore its data. Decided by the Minecraft range the neoforge file declares.
            if (!templateToml && zip.getEntry("META-INF/neoforge.mods.toml") != null) {
                // A Forge jar of a multi-loader build that also packs the NeoForge metadata TEMPLATE, its ${...} placeholders never filled (Neruina 2.1.2
                // for 1.18.2: loaderVersion = "${loader_version}", minecraft "${minecraft_dependency}"): NeoForge cannot read that file, so the Forge one is
                // the jar's metadata; unless a class has a NeoForge entry point (then the jar does carry NeoForge code).
                if (zip.getEntry("META-INF/mods.toml") != null && unfilledNeoForgeToml(zip) && !hasNeoForgeEntry(zip)) {
                    LegacyJar forge = inspectForge1201(zip, path);
                    if (forge != null) {
                        forge.versionEvidence = "neoforge.mods.toml is an unfilled template (${...}); " + forge.versionEvidence;
                        return forge;
                    }
                }
                LegacyJar pinned = inspectPinnedNeoForgeToml(zip, path);
                if (pinned != null) return pinned;
            }
            if (zip.getEntry("META-INF/neoforge.mods.toml") == null && zip.getEntry("META-INF/mods.toml") != null && !templateToml) {
                LegacyJar forge = inspectForge1201(zip, path);
                if (forge != null) return forge;
            }
            // A 1.12.2 library jar built from a 1.15 template keeps a stray mods.toml next to its FML coremod plugin (Obfuscate 0.4.2 for 1.12.2).
            boolean strayModsToml = (zip.getEntry("META-INF/neoforge.mods.toml") == null && zip.getEntry("fabric.mod.json") == null
                    && zip.getEntry("META-INF/MANIFEST.MF") != null && legacyCorePlugin(zip)) || templateToml;
            // A pre-1.13 jar with a decoy mods.toml (made so that a modern Forge stops with a message; it pins minecraft to [1.4.7] and ships an mcmod.info).
            strayModsToml |= decoyModsToml(zip);
            // Anything that already speaks a modern metadata format is not ours to touch.
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null
                    || (zip.getEntry("META-INF/mods.toml") != null && !strayModsToml)
                    || zip.getEntry("fabric.mod.json") != null
                    || zip.getEntry("quilt.mod.json") != null) {
                return null;
            }

            LegacyJar jar = new LegacyJar(path);
            readManifest(zip, jar);

            Map<String, JsonObject> infoById = readMcModInfo(zip, jar);
            int refs17 = 0, refs112 = 0;
            Markers markers = new Markers();
            List<LegacyModDecl> found = new ArrayList<>();
            List<String> modLoaderMods = new ArrayList<>();
            Map<String, String> supers = new java.util.HashMap<>();
            List<String> modClassCandidates = new ArrayList<>();
            String mc125Evidence = null;
            McEarlyJars.Found mcEarly = null;

            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().endsWith(".class")) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(entry)) {
                    bytes = in.readAllBytes();
                }
                ClassReader reader;
                String pool;
                try {
                    reader = new ClassReader(bytes);
                    pool = constantPoolText(reader); // a damaged class may only fail here
                } catch (RuntimeException e) {
                    jar.notes.add("Unreadable class file " + entry.getName());
                    continue;
                }
                // Cheap family evidence: which FML package names appear in the constant pool.
                if (pool.contains("cpw/mods/fml/")) refs17++;
                if (pool.contains("net/minecraftforge/fml/")) refs112++;
                markers.scan(pool, entry.getName());
                // ModLoader (1.4.x): a mod is a class extending BaseMod (net.minecraft.src.BaseMod, or the bare name in a reobfuscated jar)
                String superName = reader.getSuperName();
                // (ModLoader only loads classes named mod_*; the others of a jar, such as MCreator's per-element mcreator_*, are helpers the mod_ class constructs)
                // (also through classes of the jar and the API bases that extend BaseMod: BaseModMp, Forge's NetworkMod, a mod's own SdkBaseModMp / Ic2 platform class)
                supers.put(reader.getClassName(), superName);
                if (reader.getClassName().substring(reader.getClassName().lastIndexOf('/') + 1).startsWith("mod_") && reader.getClassName().indexOf('$') < 0) {
                    modClassCandidates.add(reader.getClassName());
                }

                if (pool.contains(MOD_1_7) || pool.contains(MOD_1_12)) {
                    LegacyModDecl decl = readModAnnotation(reader);
                    if (decl != null) found.add(decl);
                }
                if (pool.contains("cpw/mods/fml/common/SidedProxy") || pool.contains("net/minecraftforge/fml/common/SidedProxy")) {
                    collectSidedProxies(reader, jar);
                }
                if (entry.getName().endsWith("package-info.class")
                        && (pool.contains("Lcpw/mods/fml/common/API;") || pool.contains("Lnet/minecraftforge/fml/common/API;"))) {
                    collectApi(reader, jar, entry.getName());
                }
            }

            for (String cand : modClassCandidates) {
                String c = cand;
                for (int hop = 0; hop < 12 && c != null; hop++) {
                    if (MODLOADER_BASES.contains(c)) {
                        modLoaderMods.add(cand);
                        break;
                    }
                    c = supers.get(c);
                }
            }
            // ModLoader takes every mod_* class next to the game's own whose chain ends in BaseMod, also through a base class of another mod's jar (a module extending its core's
            // base). That jar is not read here, so such a chain counts when nothing else in this one says what the mod is.
            if (modLoaderMods.isEmpty() && found.isEmpty()) {
                for (String cand : modClassCandidates) if (extendsAnotherModsClass(cand, supers)) modLoaderMods.add(cand);
            }
            // mods/1.4.7/, 1.5.2/, 1.6.4/ and the releases next to them (mods/1.6.2/): the folder decides the line, unless the jar is plainly something else; a neighbour's folder also
            // names the release, else the letters choose it within the line
            String folderName = path.getParent() == null || path.getParent().getFileName() == null ? null : path.getParent().getFileName().toString();
            String folderLine = folderName == null || refs112 > 0 || markers.v17 > 0 || refs17 == 0 && found.isEmpty() && modLoaderMods.isEmpty() && jar.coreModClass == null ? null : folderLine(zip, folderName);
            String folderRelease = folderLine == null ? null : org.kylebeep.legacyconnector.loader.transform.NeighbourNames.ofFolder(zip, folderName);
            // Minecraft 1.3.2 (obfuscation of its own, fingerprinted by its join table): asked before the 1.2.5 and 1.4.7 paths, which would take or reject such a jar
            String mc132Evidence = null;
            boolean coreMod = jar.coreModClass != null && !jar.coreModClass.isBlank();
            if (folderLine == null && (refs17 > 0 || !modLoaderMods.isEmpty() || !found.isEmpty()) && refs112 == 0) {
                mc132Evidence = Mc132Jars.evidence(zip, jar, found, path, infoById, () -> NotchFingerprint.scores(zip));
            }
            if (mc132Evidence != null) {
                String apiDist = found.isEmpty() && !coreMod ? Mc125Jars.apiDistribution(zip) : null;
                if (apiDist != null) {
                    Mc125Jars.recordApiDistribution(path, apiDist + " for Minecraft 1.3.2");
                    return null;
                }
                if (found.isEmpty() && modLoaderMods.isEmpty() && !coreMod) return null;
                if (!Mc132Jars.enabled()) {
                    Mc125Jars.record132(path, mc132Evidence);
                    return null;
                }
            }
            // 1.2.5 mods that touch FML's optional classes (IC2, Forestry, PortalGun, LogisticsPipes) have cpw/mods/fml references but no @Mod: ModLoader mods of 1.2.5 all the same
            boolean bare = found.isEmpty() && refs17 == 0 && refs112 == 0 && infoById.isEmpty() && jar.coreModClass == null;
            boolean fml125Candidate = !bare && found.isEmpty() && refs112 == 0 && jar.coreModClass == null && !modLoaderMods.isEmpty();
            if (folderLine == null && mc132Evidence == null && (bare || fml125Candidate)) {
                // no FML at all: a Beta 1.7.3 ModLoader / Forge 1.0 mod (in mods/b1.7.3/, or linking to b1.7.3's names), else a 1.4.7
                // ModLoader mod (BaseMod subclasses: decided below) or not a legacy mod; mods/1.4.7/ never holds b1.7.3 jars
                Path folder = path.getParent() == null ? null : path.getParent().getFileName();
                // Minecraft 1.2.5 (names of its own obfuscation): recognised and reported as not supported yet, never hosted as 1.4.7 or Beta
                // Minecraft 1.1 and 1.0 (ModLoader era, same route as 1.2.5 with a table of their own): asked first, their obfuscation resembles 1.2.5's only a little
                McEarlyJars.Era folderEra = folder == null ? null : McEarlyJars.ofFolder(folder.toString());
                McEarlyJars.Found early = null;
                // the folder decides, unless the jar's own names say plainly that it is another release's (a Beta 1.7.3 zip sorted into mods/1.0/)
                if (folderEra != null && McEarlyJars.misfiled(zip, folderEra.version)) {
                    folderEra = null; // the report says so (overruledFolder)
                }
                if (folderEra != null) {
                    early = new McEarlyJars.Found(folderEra, "in mods/" + folderEra.folder, McEarlyJars.sideOf(folderEra, zip));
                } else if (!modLoaderMods.isEmpty() || bare) {
                    if (folder == null || !folder.toString().equals(BetaJars.FOLDER)) early = McEarlyJars.detect(zip, () -> NotchFingerprint.scores(zip), folder != null && Mc125Jars.isFolder(folder.toString()));
                }
                if (early != null) {
                    McEarlyJars.Era era = early.era();
                    if (Mc125Jars.isMcpNamedServerBuild(zip)) {
                        McEarlyJars.record(path, era, "CraftBukkit/MCPC build (game classes named by MCP names in net/minecraft/server); use the client or server build of the mod");
                        return null;
                    }
                    String apiDist = Mc125Jars.apiDistribution(zip);
                    if (apiDist != null) {
                        Mc125Jars.recordApiDistribution(path, apiDist + " for Minecraft " + era.folder);
                        return null;
                    }
                    if (!era.enabled()) {
                        McEarlyJars.record(path, era, early.evidence());
                        return null;
                    }
                    if (!org.kylebeep.legacyconnector.loader.transform.Notch125To147.available(era.version)) {
                        McEarlyJars.record(path, era, early.evidence() + "; this build has no " + era.folder + " name table");
                        return null;
                    }
                    mcEarly = early;
                    Mc125Jars.markHosting();
                    jar.notchSide = early.side();
                }
                String ev125 = null;
                if (early != null) {
                    // decided above
                } else if (folder != null && Mc125Jars.isFolder(folder.toString()) && !McEarlyJars.misfiled(zip, LegacyVersion.V1_2_5)) {
                    ev125 = "in mods/" + folder;
                } else if (folder == null || !folder.toString().equals(BetaJars.FOLDER)) {
                    // by content, also in mods/1.4.7/ (an older build sorted 1.2.5 jars into that folder: the folder says nothing about the Minecraft version)
                    ev125 = Mc125Jars.detect(zip, () -> NotchFingerprint.scores(zip));
                }
                if (early == null && ev125 == null && !modLoaderMods.isEmpty() && !(folder != null && folder.toString().equals(BetaJars.FOLDER))) {
                    McEarlyJars.Found nearEarly = McEarlyJars.detectNear(zip, () -> NotchFingerprint.scores(zip));
                    if (nearEarly != null) {
                        McEarlyJars.record(path, nearEarly.era(), nearEarly.evidence());
                        return null;
                    }
                }
                if (mcEarly == null && ev125 == null && Mc125Jars.enabled() && !modLoaderMods.isEmpty() && !(folder != null && folder.toString().equals(BetaJars.FOLDER))) {
                    String near = Mc125Jars.detectNear(zip, () -> NotchFingerprint.scores(zip));
                    if (near != null) {
                        Mc125Jars.record(path, near);
                        return null;
                    }
                }
                if (mcEarly == null && (ev125 != null || (Mc125Jars.enabled() && !modLoaderMods.isEmpty())) && Mc125Jars.isMcpNamedServerBuild(zip)) {
                    // a CraftBukkit / MCPC build of a 1.2.x mod: MCP names, neither 1.2.5's obfuscation nor a version this layer has names for
                    Mc125Jars.record(path, "CraftBukkit/MCPC build (game classes named by MCP names in net/minecraft/server); use the client or server build of the mod");
                    return null;
                }
                if (ev125 != null) {
                    String apiDist = Mc125Jars.apiDistribution(zip);
                    if (apiDist != null) {
                        Mc125Jars.recordApiDistribution(path, apiDist + " for Minecraft 1.2.5");
                        return null;
                    }
                    if (!Mc125Jars.enabled()) {
                        Mc125Jars.record(path, ev125);
                        return null;
                    }
                    if (!org.kylebeep.legacyconnector.loader.transform.Notch125To147.available()) {
                        Mc125Jars.record(path, ev125 + "; this build has no 1.2.5 name table");
                        return null;
                    }
                    // opted in: hosted through the 1.4.7 chain after Notch125To147 (decided with the version below)
                    mc125Evidence = ev125;
                    Mc125Jars.markHosting();
                    jar.notchSide = Mc125Jars.sideOf(zip);
                    jar.neighbour = Mc125Jars.neighbour(zip, folder == null ? null : folder.toString());
                }
                if (bare && mc125Evidence == null && mcEarly == null && (folder == null || !folder.toString().equals("1.4.7"))) {
                    LegacyJar beta = BetaJars.inspect(zip, path, jar);
                    if (beta != null) return beta;
                }
                if (modLoaderMods.isEmpty()) return null;
            }
            // ModLoader-only jars have no @Mod: each BaseMod subclass is a mod (id = its class name, as ModLoader showed it)
            boolean annotated = !found.isEmpty();
            if (!annotated) for (String cls : modLoaderMods) found.add(modLoaderMod(cls));

            // Scala objects carry @Mod on both the mirror class Foo and the module class Foo$; one mod each.
            java.util.Map<String, LegacyModDecl> unique = new java.util.LinkedHashMap<>();
            for (LegacyModDecl decl : found) {
                LegacyModDecl prev = unique.get(decl.legacyId);
                if (prev == null || prev.mainClass.endsWith("$") && !decl.mainClass.endsWith("$")) unique.put(decl.legacyId, decl);
            }
            for (LegacyModDecl decl : unique.values()) {
                if (decl.mainClass.endsWith("$")) decl.mainClass = decl.mainClass.substring(0, decl.mainClass.length() - 1);
                JsonObject info = infoById.get(decl.legacyId);
                if (info != null) applyMcModInfo(decl, info);
                if (decl.name == null) decl.name = decl.legacyId;
                if (decl.version == null || decl.version.isBlank() || decl.version.contains("${")) decl.version = "0.0.0-legacy";
                jar.mods.add(decl);
            }

            if (unique.isEmpty() && jar.coreModClass != null && !jar.coreModClass.isBlank()) jar.containerModIds.addAll(infoById.keySet());
            if (jar.coreModClass != null && !jar.coreModClass.isBlank()) addCoreModContainerIds(zip, jar);
            if (unique.isEmpty() && jar.coreModClass != null && !jar.coreModClass.isBlank()) CoreModContainers.read(zip, jar);
            if (mc132Evidence != null) {
                // Minecraft 1.3.2: hosted as 1.4.7 once Notch125To147 has renamed it with the 1.3.2 table
                jar.version = LegacyVersion.V1_4_7;
                jar.sourceVersion = LegacyVersion.V1_3_2;
                jar.neighbour = Mc132Jars.neighbour(zip, path.getParent() == null || path.getParent().getFileName() == null ? null : path.getParent().getFileName().toString());
                String release = jar.neighbour == null ? "1.3.2" : jar.neighbour;
                jar.versionEvidence = "Minecraft " + release + ", " + mc132Evidence + " (hosted as 1.4.7 after the " + release + " to 1.4.7 name rewrite)";
                if (annotated) addModLoaderMods(jar, modLoaderMods, infoById);
                return jar.mods.isEmpty() && !coreMod ? null : jar;
            }
            if (mc125Evidence != null) {
                // Minecraft 1.2.5 (opt-in): hosted as 1.4.7 once Notch125To147 has renamed it
                jar.version = LegacyVersion.V1_4_7;
                jar.sourceVersion = LegacyVersion.V1_2_5;
                String release = jar.neighbour == null ? "1.2.5" : jar.neighbour;
                jar.versionEvidence = "Minecraft " + release + ", " + mc125Evidence + " (hosted as 1.4.7 after the " + release + " to 1.4.7 name rewrite; " + (jar.notchSide == 's' ? "server" : "client") + " names)";
                return jar.mods.isEmpty() ? null : jar;
            }
            if (mcEarly != null) {
                // Minecraft 1.1 / 1.0: hosted as 1.4.7 once Notch125To147 has renamed it with the table of its release
                jar.version = LegacyVersion.V1_4_7;
                jar.sourceVersion = mcEarly.era().version;
                jar.versionEvidence = "Minecraft " + mcEarly.era().folder + ", " + mcEarly.evidence() + " (hosted as 1.4.7 after the " + mcEarly.era().folder + " to 1.4.7 name rewrite; " + (jar.notchSide == 's' ? "server" : "client") + " names)";
                return jar.mods.isEmpty() ? null : jar;
            }
            jar.version = chooseVersion(zip, jar, infoById, refs17, refs112, markers, !modLoaderMods.isEmpty());
            if (folderLine != null) {
                LegacyVersion line = folderLine.equals("1.4.7") ? LegacyVersion.V1_4_7 : folderLine.equals("1.5.2") ? LegacyVersion.V1_5_2 : LegacyVersion.V1_6_4;
                if (jar.version != line || folderRelease != null || jar.otherVersionReason != null) jar.versionEvidence = "in mods/" + folderName;
                jar.version = line;
                jar.otherVersionReason = null;
            } else if ("1.7.10".equals(folderName) && refs17 > 0 && refs112 == 0 && jar.version != null && jar.version != LegacyVersion.V1_7_10 && !markers.old()) {
                // a declaration or a file name of an older version, but nothing in the code that 1.7.10 lacks
                double[] shares = markers.fingerprint(zip);
                if (shares == null || java.util.Arrays.stream(shares).max().orElse(0) < 0.6) {
                    jar.version = LegacyVersion.V1_7_10;
                    jar.versionEvidence = "in mods/1.7.10";
                }
            }
            if (annotated && (jar.version == LegacyVersion.V1_4_7 || jar.version == LegacyVersion.V1_5_2 || jar.version == LegacyVersion.V1_6_4)) {
                addModLoaderMods(jar, modLoaderMods, infoById);
            }
            if (jar.version == LegacyVersion.V1_4_7 || jar.version == LegacyVersion.V1_5_2 || jar.version == LegacyVersion.V1_6_4) {
                jar.neighbour = folderRelease != null ? org.kylebeep.legacyconnector.loader.transform.NeighbourNames.available(folderRelease) ? folderRelease : null
                        : org.kylebeep.legacyconnector.loader.transform.NeighbourNames.pick(zip, jar.version.id(), declaredVersions(jar, infoById));
                if (jar.neighbour != null) jar.versionEvidence = "Minecraft " + jar.neighbour + " names (read as " + jar.version.id() + " after a name rewrite; " + jar.versionEvidence + ")";
            }
            if (jar.version == LegacyVersion.V1_12_2) {
                // a Minecraft 1.9.x jar says so (mods/1.9.4/ or a declared 1.9 version, Mc194Jars); the folder beats a declared newer version
                String evidence194 = Mc194Jars.evidence(zip, jar, infoById);
                // the versions a jar accepts span several: the one its mcmod.info or its folder names is the one it was built for
                var builtFor = evidence194 != null ? null : BuiltFor1122.find(zip, jar, infoById);
                if (builtFor != null && builtFor.version() == LegacyVersion.V1_9_4) evidence194 = builtFor.evidence();
                // a jar that declares nothing: the SRG ids it uses tell 1.9.4 and 1.10.2 apart from the later versions
                var byIds = evidence194 != null || builtFor != null ? null : SrgIdVersion1122.find(zip, jar, infoById);
                if (byIds != null && byIds.version() == LegacyVersion.V1_9_4) evidence194 = byIds.evidence();
                // a Minecraft 1.10.2 jar: hosted as 1.12.2, with the 1.11.2 and 1.10.2 tables on top (Mc1102Jars; asked before 1.11.2, whose class evidence matches 1.10.2 jars too)
                String evidence1102 = evidence194 != null ? null : builtFor != null ? builtFor.version() == LegacyVersion.V1_10_2 ? builtFor.evidence() : null : byIds != null ? byIds.evidence() : Mc1102Jars.evidence(zip, jar, infoById);
                // a Minecraft 1.11.2 jar: hosted as 1.12.2, with the 1.11.2 tables on top (Mc1112Jars)
                String evidence1112 = evidence194 != null || evidence1102 != null ? null : builtFor != null ? builtFor.version() == LegacyVersion.V1_11_2 ? builtFor.evidence() : null : Mc1112Jars.evidence(zip, jar, infoById);
                if (evidence194 != null) {
                    jar.sourceVersion = LegacyVersion.V1_9_4;
                    jar.versionEvidence = "Minecraft 1.9.4, " + evidence194 + " (hosted as 1.12.2 with the 1.9.4 to 1.12.2 name and signature tables)";
                } else if (evidence1102 != null) {
                    jar.sourceVersion = LegacyVersion.V1_10_2;
                    jar.versionEvidence = "Minecraft 1.10.2, " + evidence1102 + " (hosted as 1.12.2 with the 1.11.2 and 1.10.2 name, signature and ItemStack tables)";
                } else if (evidence1112 != null) {
                    jar.sourceVersion = LegacyVersion.V1_11_2;
                    jar.versionEvidence = "Minecraft 1.11.2, " + evidence1112 + " (hosted as 1.12.2 with the 1.11.2 name and signature tables)";
                } else if (builtFor != null) {
                    jar.sourceVersion = LegacyVersion.V1_8_9;
                    jar.versionEvidence = "Minecraft 1.8.9, " + builtFor.evidence() + " (hosted as 1.12.2 through the 1.8.9 to 1.12.2 forward tables)";
                }
            }
            if (jar.version == LegacyVersion.V1_12_2 && jar.sourceVersion == null) {
                // a Minecraft 1.8.x jar: hosted as 1.12.2 through the chain of forward tables 1.8.9 to 1.12.2 (Mc189Jars)
                String evidence189 = Mc189Jars.evidence(zip, jar, infoById);
                if (evidence189 != null) {
                    jar.sourceVersion = LegacyVersion.V1_8_9;
                    jar.versionEvidence = "Minecraft 1.8.9, " + evidence189 + " (hosted as 1.12.2 through the 1.8.9 to 1.12.2 forward tables)";
                }
            }
            if (jar.version == LegacyVersion.V1_7_10 && refs17 > 0) {
                // Minecraft 1.7.2 is a 1.7.10 jar that says so: same shim, the source version is only recorded (Mc172Jars)
                String ev172 = Mc172Jars.evidence(jar, infoById, path);
                if (ev172 != null) {
                    jar.sourceVersion = LegacyVersion.V1_7_2;
                    jar.versionEvidence = "Minecraft 1.7.2, " + ev172 + " (hosted as 1.7.10; " + jar.versionEvidence + ")";
                }
            }
            return jar.version == null ? null : jar;
        }
    }

    private static LegacyModDecl modLoaderMod(String cls) {
        LegacyModDecl decl = new LegacyModDecl();
        decl.mainClass = cls;
        decl.legacyId = cls.substring(cls.lastIndexOf('/') + 1);
        decl.modLoader = true;
        return decl;
    }

    /**
     * The ModLoader mods of a jar that has {@code @Mod} classes as well. Up to 1.6.4 FML looked at every class by itself and loaded both kinds, so a mod could
     * keep its items, mobs and world generation in {@code mod_*} classes beside its {@code @Mod} class. A class that is both is loaded once.
     */
    private static void addModLoaderMods(LegacyJar jar, List<String> classes, Map<String, JsonObject> infos) {
        LegacyModDecl first = jar.mods.get(0);
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (LegacyModDecl mod : jar.mods) {
            taken.add(mod.mainClass);
            taken.add(mod.modernId());
        }
        for (String cls : classes) {
            LegacyModDecl decl = modLoaderMod(cls);
            decl.beside = first;
            if (taken.contains(cls) || !taken.add(decl.modernId())) continue;
            JsonObject info = infos.get(decl.legacyId);
            if (info != null) applyMcModInfo(decl, info);
            if (decl.name == null) decl.name = decl.legacyId;
            if (decl.version == null || decl.version.isBlank() || decl.version.contains("${")) decl.version = "0.0.0-legacy";
            jar.mods.add(decl);
        }
    }

    /**
     * A coremod jar may ship a {@code DummyModContainer} that FML registers as a mod of its own (OpenModsLib's {@code OpenModsCore}); other
     * mods then depend on it with {@code required-after}. Its id is the string stored into {@code ModMetadata.modId} by the container's
     * constructor, and counts as installed since the container lives in this jar.
     */
    static void addCoreModContainerIds(ZipFile zip, LegacyJar jar) {
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName().endsWith(".class") || e.getName().indexOf('$') >= 0) continue;
                byte[] bytes;
                try (InputStream in = zip.getInputStream(e)) {
                    bytes = in.readAllBytes();
                }
                ClassReader cr = new ClassReader(bytes);
                String sup = cr.getSuperName();
                if (sup == null || !sup.endsWith("/DummyModContainer")) continue;
                cr.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        if (name.equals("getModId") && desc.equals("()Ljava/lang/String;")) {
                            // an override returning a constant (Thaumic Energistics' ThECore)
                            return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9) {
                                String lastString;

                                @Override
                                public void visitLdcInsn(Object value) {
                                    lastString = value instanceof String str ? str : null;
                                }

                                @Override
                                public void visitInsn(int opcode) {
                                    if (opcode == Opcodes.ARETURN && lastString != null && !jar.containerModIds.contains(lastString)) jar.containerModIds.add(lastString);
                                }
                            };
                        }
                        if (!name.equals("<init>")) return null;
                        return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9) {
                            String lastString;

                            @Override
                            public void visitLdcInsn(Object value) {
                                lastString = value instanceof String str ? str : null;
                            }

                            @Override
                            public void visitFieldInsn(int opcode, String owner, String fname, String fdesc) {
                                if (opcode == Opcodes.PUTFIELD && fname.equals("modId") && lastString != null && !jar.containerModIds.contains(lastString)) {
                                    jar.containerModIds.add(lastString);
                                }
                                lastString = null;
                            }

                            /** {@code MetadataCollection.from(...).getMetadataForId("<id>", null)}: CodeChickenCore's container takes its id from a ".info" file this way. */
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mname, String mdesc, boolean itf) {
                                if (mname.equals("getMetadataForId") && lastString != null && !jar.containerModIds.contains(lastString)) {
                                    jar.containerModIds.add(lastString);
                                }
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
        } catch (IOException | RuntimeException ignored) {
            // best effort: the dependency check only loses an id
        }
    }

    private static final java.util.regex.Pattern TOML_STRING = java.util.regex.Pattern.compile("^\\s*([A-Za-z]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");

    /**
     * A Forge 1.20.1 jar: {@code mods.toml} with {@code modLoader} {@code javafml}, {@code lowcodefml}, {@code kotlinforforge} or {@code kotori_scala} (the
     * Kotlin and Scala language providers have NeoForge 1.21.1 builds that keep these loader names; {@code scorge}, the Scala loader of Forge 1.16, is hosted by
     * the Java loader, ScorgeEntries1201) that depends on {@code minecraft} 1.20 / 1.20.1 and not
     * on NeoForge. Returns null for everything else (Forge mods of other versions, NeoForge 1.20.1 mods).
     */
    static LegacyJar inspectForge1201(ZipFile zip, Path path) throws IOException {
        return inspectForge1201(zip, path, "META-INF/mods.toml");
    }

    /** Native jars (neoforge.mods.toml) whose Minecraft range excludes 1.21.1 and that were left alone: listed in the report (the game rejects them). */
    private static final java.util.List<String> PINNED_NATIVE = new java.util.concurrent.CopyOnWriteArrayList<>();

    static java.util.List<String> pinnedNativeNotes() {
        return PINNED_NATIVE;
    }

    /** True when a Minecraft range contains a version of the Forge 1.16 to 1.19 lines (the ones a mods.toml jar of this layer can be). */
    static boolean pinsForge116To119(String mc) {
        for (int[] v : new int[][] {{1, 16, 5}, {1, 16, 1}, {1, 17, 1}, {1, 18, 2}, {1, 19, 2}, {1, 19, 4}}) if (rangeContains(mc, v)) return true;
        return false;
    }

    /**
     * A jar with {@code neoforge.mods.toml} whose {@code minecraft} dependency excludes 1.21.1 but names 1.20.x. With a {@code mods.toml} next to it, or without
     * any code (a data pack), it is a 1.20.1 jar for this layer; a NeoForge 1.20.2+ jar with code is left to the game and reported. A range that accepts
     * 1.21.1, or none, is a native mod.
     */
    /** Whether the jar's neoforge.mods.toml is a build template: its loader version or Minecraft range is still a {@code ${...}} placeholder. */
    static boolean unfilledNeoForgeToml(ZipFile zip) throws IOException {
        String neo;
        try (InputStream in = zip.getInputStream(zip.getEntry("META-INF/neoforge.mods.toml"))) {
            neo = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?s)'''.*?'''|\"\"\".*?\"\"\"", "\"\"");
        }
        var loader = java.util.regex.Pattern.compile("(?m)^\\s*loaderVersion\\s*=\\s*[\"']([^\"']*)[\"']").matcher(neo);
        String mc = dependencyRange(neo, "minecraft");
        return (loader.find() && loader.group(1).contains("${")) || (mc != null && mc.contains("${"));
    }

    /** Whether a class of the jar (outside META-INF) carries NeoForge's {@code @Mod} entry annotation. */
    private static boolean hasNeoForgeEntry(ZipFile zip) throws IOException {
        for (var en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
            try (InputStream in = zip.getInputStream(e)) {
                if (new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains("Lnet/neoforged/fml/common/Mod;")) return true;
            }
        }
        return false;
    }

    private static LegacyJar inspectPinnedNeoForgeToml(ZipFile zip, Path path) throws IOException {
        String neo;
        try (InputStream in = zip.getInputStream(zip.getEntry("META-INF/neoforge.mods.toml"))) {
            neo = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?s)'''.*?'''|\"\"\".*?\"\"\"", "\"\"");
        }
        String mc = dependencyRange(neo, "minecraft");
        // no Minecraft pin at all (a multi-loader jar whose NeoForge file is a template): decided by the code like the 1.21.1 case, see below
        if (mc == null || mc.isBlank()) {
            if (DataPackJars.nativePack(zip)) return null;
            boolean forgeFile = zip.getEntry("META-INF/mods.toml") != null;
            // a data pack a converter wrapped for every loader: the pack format says which version its files are for. As a native mod the game would not
            // read its folders (recipes/, loot_tables/: 1.21 renamed them)
            // (a dependency on NeoForge 21 is a native mod's, whatever its pack format says)
            String neoForge = dependencyRange(neo, "neoforge");
            boolean native21 = neoForge != null && neoForge.strip().matches("[\\[(]?\\s*2[1-9]\\b.*");
            if (!native21 && !DataPackJars.forHost(zip) && DataPackJars.version(zip) != null) {
                LegacyJar jar = inspectForge1201(zip, path, forgeFile ? "META-INF/mods.toml" : "META-INF/neoforge.mods.toml");
                if (jar != null) {
                    jar.versionEvidence = "neoforge.mods.toml names no Minecraft version; " + jar.versionEvidence;
                    return jar;
                }
            }
            return forgeFile ? inspectMislabelledForgeJar(zip, path, "(no minecraft pin)") : null;
        }
        if (rangeContains(mc, new int[] {1, 21, 1})) return inspectMislabelledForgeJar(zip, path, mc);
        if (!rangeContains(mc, new int[] {1, 20, 1}) && !rangeContains(mc, new int[] {1, 20})) {
            // a Forge 1.16 to 1.19 jar that ships its mods.toml a second time as neoforge.mods.toml (same text, an old Minecraft pin): NeoForge rejects
            // the copy, the Forge file is the jar's real metadata
            // (or a Forge jar beside the metadata of another build, for 1.20.6: no class has a NeoForge entry point, so the code is the Forge one)
            if (zip.getEntry("META-INF/mods.toml") != null && (pinsForge116To119(mc) || !hasNeoForgeEntry(zip))) {
                LegacyJar jar = inspectForge1201(zip, path);
                if (jar != null) {
                    jar.versionEvidence = (pinsForge116To119(mc) ? "neoforge.mods.toml copies mods.toml (minecraft " + mc.strip() + "); " : "neoforge.mods.toml is for minecraft " + mc.strip() + ", the code is Forge's; ") + jar.versionEvidence;
                    return jar;
                }
            }
            return null;
        }
        boolean forgeToml = zip.getEntry("META-INF/mods.toml") != null;
        boolean hasCode = false;
        for (var en = zip.entries(); en.hasMoreElements(); ) {
            String n = en.nextElement().getName();
            if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                hasCode = true;
                break;
            }
        }
        if (forgeToml || !hasCode) {
            LegacyJar jar = inspectForge1201(zip, path, forgeToml ? "META-INF/mods.toml" : "META-INF/neoforge.mods.toml");
            if (jar != null) {
                jar.versionEvidence = "neoforge.mods.toml pins minecraft " + mc + (forgeToml ? " (mods.toml present too)" : " (data pack)") + "; " + jar.versionEvidence;
                return jar;
            }
        }
        PINNED_NATIVE.add(path.getFileName() + ": neoforge.mods.toml pins minecraft " + mc + ", which excludes 1.21.1; NeoForge rejects or ignores it");
        return null;
    }

    private static final java.util.regex.Pattern SRG_MEMBER = java.util.regex.Pattern.compile("[mf]_\\d{4,}_");

    /**
     * A Forge 1.20.1 build that also carries a {@code neoforge.mods.toml} accepting 1.21.1 (Berezka API's Forge jar ships its NeoForge sibling's file): the
     * game loads it as a NeoForge mod and its SRG-named mixins and calls find nothing. Taken only on all three signs: {@code mods.toml} asks for 1.20.1
     * and not 1.21.1, classes name Minecraft members by SRG names, and the {@code @Mod} entry class is Forge's only (a jar built for both loaders has one
     * for each). When the neoforge file pins no Minecraft version at all, SRG names are not required (a jar compiled with Mojang names through a refmap has none):
     * the Forge entry class without any NeoForge entry class, plus references to {@code net.minecraftforge} (which 1.21.1 does not have), decide, and
     * {@code mods.toml} may not name another Minecraft version than 1.20.x.
     */
    private static LegacyJar inspectMislabelledForgeJar(ZipFile zip, Path path, String neoRange) throws IOException {
        var entry = zip.getEntry("META-INF/mods.toml");
        if (entry == null) return null;
        String forge;
        try (InputStream in = zip.getInputStream(entry)) {
            forge = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?s)'''.*?'''|\"\"\".*?\"\"\"", "\"\"");
        }
        String mc = dependencyRange(forge, "minecraft");
        boolean unpinned = neoRange.startsWith("(no minecraft pin)");
        if (mc == null ? !unpinned : (!rangeContains(mc, new int[] {1, 20, 1}) || rangeContains(mc, new int[] {1, 21, 1}))) return null;
        if (unpinned && lowerBoundMajor(dependencyRange(forge, "forge")) >= 48) return null; // Forge for 1.20.2 and later: not ours
        boolean srg = false, forgeEntry = false, forgeApi = false;
        for (var en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF/")) continue;
            String bytes;
            try (InputStream in = zip.getInputStream(e)) {
                bytes = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            }
            // a NeoForge entry class means the jar has code for that loader (NeoForge annotations on a few helper classes do not)
            if (bytes.contains("Lnet/neoforged/fml/common/Mod;")) return null;
            forgeEntry |= bytes.contains("Lnet/minecraftforge/fml/common/Mod;");
            srg |= bytes.contains("net/minecraft/") && SRG_MEMBER.matcher(bytes).find();
            forgeApi |= bytes.contains("net/minecraftforge/");
        }
        if (!forgeEntry || !(srg || (unpinned && forgeApi))) return null;
        LegacyJar jar = inspectForge1201(zip, path, "META-INF/mods.toml", unpinned ? "Forge entry class without a NeoForge one, no Minecraft pin in either toml" : null);
        if (jar != null && unpinned) {
            jar.versionEvidence = "Forge build (mods.toml" + (mc != null ? " depends on minecraft " + mc : "") + "; its neoforge.mods.toml pins no Minecraft version and no class has a NeoForge entry point); " + jar.versionEvidence;
        } else if (jar != null) {
            jar.versionEvidence = "Forge build with SRG names (mods.toml depends on minecraft " + mc + "); its neoforge.mods.toml claiming " + neoRange
                    + " does not match the code; " + jar.versionEvidence;
        }
        return jar;
    }

    static LegacyJar inspectForge1201(ZipFile zip, Path path, String tomlEntry) throws IOException {
        return inspectForge1201(zip, path, tomlEntry, null);
    }

    /** {@code fallbackEvidence}: what the caller already established when the toml itself names no version (null: then the jar is not taken). */
    static LegacyJar inspectForge1201(ZipFile zip, Path path, String tomlEntry, String fallbackEvidence) throws IOException {
        String text;
        try (InputStream in = zip.getInputStream(zip.getEntry(tomlEntry))) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        // multi-line strings (descriptions) can contain anything, including lines that look like tables or keys
        text = text.replaceAll("(?s)'''.*?'''|\"\"\".*?\"\"\"", "\"\"");
        String loader = null;
        String table = "";
        List<LegacyModDecl> mods = new ArrayList<>();
        LegacyModDecl current = null;
        for (String raw : text.split("\\R")) {
            String line = raw.strip();
            if (line.startsWith("#") || line.isEmpty()) continue;
            if (line.startsWith("[")) {
                table = line;
                current = null;
                if (line.startsWith("[[mods]]")) {
                    current = new LegacyModDecl();
                    mods.add(current);
                }
                continue;
            }
            var m = TOML_STRING.matcher(line);
            if (!m.find()) continue;
            String key = m.group(1), value = m.group(2) != null ? m.group(2) : m.group(3);
            if (table.isEmpty() && key.equals("modLoader")) loader = value;
            if (current != null) {
                switch (key) {
                    case "modId" -> current.legacyId = value;
                    case "displayName" -> current.name = value;
                    case "version" -> current.version = value;
                    case "description" -> current.description = value;
                    case "displayURL" -> current.url = value;
                    case "logoFile" -> current.logoFile = value;
                    case "credits" -> current.credits = value;
                    case "authors" -> current.authors.add(value);
                    default -> { }
                }
            }
        }
        if (mods.isEmpty()) {
            // inline form: mods = [ { modId = "x", version = "1", displayName = "X" } ]
            var inline = java.util.regex.Pattern.compile("\\{[^{}]*?modId\\s*=\\s*[\"']([^\"']+)[\"']([^{}]*)\\}").matcher(text);
            while (inline.find()) {
                LegacyModDecl d = new LegacyModDecl();
                d.legacyId = inline.group(1);
                var v = java.util.regex.Pattern.compile("version\\s*=\\s*[\"']([^\"']*)[\"']").matcher(inline.group(0));
                if (v.find()) d.version = v.group(1);
                var n = java.util.regex.Pattern.compile("displayName\\s*=\\s*[\"']([^\"']*)[\"']").matcher(inline.group(0));
                if (n.find()) d.name = n.group(1);
                mods.add(d);
            }
        }
        // Forge 1.20.1 dependency tables are separate TOML tables; preserve them for NeoForge mod dependency validation and ordering.
        // Some released mods (including AlienEvo) use a placeholder owner such as "examplemod" for a single-mod jar.
        readForge1201Dependencies(text, mods);
        if (loader == null || !java.util.Set.of("javafml", "lowcodefml", "kotlinforforge", "kotori_scala", "scorge").contains(loader) || mods.isEmpty() || mods.stream().anyMatch(d -> d.legacyId == null)) return null;
        // Minecraft 1.18.2 (Forge 38 to 40) and 1.19.2 (Forge 43): hosted by the same in-place chain, with forward stages B (1.18.2 to 1.19.2) and C
        // (1.19.2 to 1.20.1) in front (Mc1182Jars, Mc1192Jars). 1.18.2 first: a wide-range 1.18.2 jar also carries 1.19.2's class markers.
        // 1.17.1 (Forge 37, forward stage A2 in front of B) before both: its jars also carry the 1.18.2 markers of API 1.19 removed
        // 1.16.5 (Forge 36, MCP names; forward stage A1 in front of A2) first of all: asked before 1.17.1, whose markers it does not carry
        // 1.15.2 (Forge 29 to 31, MCP names; forward stage A0 in front of A1) before all of them: its MCP names look like 1.16.5's to Mc1165Jars
        // 1.13.2 (Forge 25, MCP names; forward stage Y0 in front of Z0) before all of them: its names look like 1.14.4's to Mc1144Jars
        // 1.14.4 (Forge 26 to 28, MCP names; forward stage Z0 in front of A0) before all of them: Mc1165Jars takes every MCP-named jar of an open range
        String evidence1132 = Mc1132Jars.evidence(zip, path, dependencyRange(text, "minecraft"), forgeMajor(text));
        // [1.13.2] left over in a jar made of 1.14's class names: the classes decide, as without a range
        String range = evidence1132 == null && Mc1132Jars.staleRange(zip, dependencyRange(text, "minecraft")) ? null : dependencyRange(text, "minecraft");
        String evidence1144 = evidence1132 != null ? null : Mc1144Jars.evidence(zip, path, range, forgeMajor(text));
        String evidence1152 = evidence1132 != null || evidence1144 != null ? null : Mc1152Jars.evidence(zip, path, range, forgeMajor(text));
        String evidence1161 = evidence1132 != null || evidence1144 != null || evidence1152 != null ? null : Mc1161Jars.evidence(zip, path, range, forgeMajor(text));
        String evidence1165 = evidence1132 != null || evidence1144 != null || evidence1152 != null || evidence1161 != null ? null : Mc1165Jars.evidence(zip, path, range, forgeMajor(text));
        String evidence1171 = evidence1132 != null || evidence1144 != null || evidence1152 != null || evidence1161 != null || evidence1165 != null ? null : Mc1171Jars.evidence(zip, path, dependencyRange(text, "minecraft"), forgeMajor(text));
        String evidence1182 = evidence1132 != null || evidence1144 != null || evidence1152 != null || evidence1161 != null || evidence1165 != null || evidence1171 != null ? null : Mc1182Jars.evidence(zip, path, dependencyRange(text, "minecraft"), forgeMajor(text));
        // 1.19.3 and 1.19.4 (Forge 44 and 45): stages of their own in front of 1.20.1 (ForwardStage.E_1193, E_1194), with 1.19.2's handling
        String release = evidence1132 != null || evidence1144 != null || evidence1152 != null || evidence1161 != null || evidence1165 != null || evidence1171 != null || evidence1182 != null
                ? null : Mc1192Jars.laterRelease(dependencyRange(text, "minecraft"), forgeMajor(text));
        // a Forge bound without a minecraft range is only a lower bound: many 1.20.1 jars still ask for [44,) or [45,), left over from their template
        if (release != null && SrgIdVersion.namesNoRange(dependencyRange(text, "minecraft")) && SrgIdVersion.builtFor120(zip, path, release)) release = null;
        String evidence1192 = release != null || evidence1132 != null || evidence1144 != null || evidence1152 != null || evidence1161 != null || evidence1165 != null || evidence1171 != null || evidence1182 != null ? null : Mc1192Jars.evidence(zip, path, dependencyRange(text, "minecraft"), forgeMajor(text));
        // last word: the SRG ids in the classes, which the version the jar was compiled against has all of (SrgIdVersion)
        String evidence1201 = null;
        if (release == null && evidence1132 == null && evidence1144 == null && evidence1152 == null && evidence1161 == null) {
            LegacyVersion chosen = evidence1165 != null ? LegacyVersion.V1_16_5 : evidence1171 != null ? LegacyVersion.V1_17_1
                    : evidence1182 != null ? LegacyVersion.V1_18_2 : evidence1192 != null ? LegacyVersion.V1_19_2 : LegacyVersion.V1_20_1;
            SrgIdVersion.Found better = SrgIdVersion.better(zip, path, chosen, dependencyRange(text, "minecraft"), forgeMajor(text));
            if (better != null) {
                evidence1165 = null;
                evidence1171 = better.version() == LegacyVersion.V1_17_1 ? better.evidence() : null;
                evidence1182 = better.version() == LegacyVersion.V1_18_2 ? better.evidence() : null;
                evidence1192 = better.version() == LegacyVersion.V1_19_2 ? better.evidence() : null;
                evidence1201 = better.version() == LegacyVersion.V1_20_1 ? better.evidence() : null;
            }
        }
        // a jar of 1.19.3 or 1.19.4 whose range also holds 1.19.2 or 1.20.1 ([1.19.3,), [1.19,)): its names or its file name say which release it is
        String releaseEvidence = release != null ? "mods.toml names that release" : null;
        if (release == null && evidence1132 == null && evidence1144 == null && evidence1152 == null && evidence1165 == null && evidence1171 == null && evidence1182 == null) {
            release = SrgIdVersion.laterRelease(zip, path, evidence1192 != null ? LegacyVersion.V1_19_2 : LegacyVersion.V1_20_1, dependencyRange(text, "minecraft"), forgeMajor(text));
            if (release != null) {
                releaseEvidence = "its SRG ids, classes and file name fit that release";
                evidence1192 = evidence1201 = null;
            }
        }
        // a data pack in a jar has no code to go by: its pack format names the version its files are written for. It also corrects a loaderVersion with no
        // dependency beside it, which is only a lower bound there (converters write [40,) into every jar)
        LegacyVersion packed = dependencyRange(text, "minecraft") != null ? null : DataPackJars.version(zip);
        if (packed != null && dependencyRange(text, "forge") == null && (evidence1171 != null && packed != LegacyVersion.V1_17_1 || evidence1182 != null || evidence1192 != null)) {
            List<LegacyVersion> newer = evidence1192 != null ? List.of(LegacyVersion.V1_20_1) : evidence1182 != null ? List.of(LegacyVersion.V1_19_2, LegacyVersion.V1_20_1)
                    : List.of(LegacyVersion.V1_18_2, LegacyVersion.V1_19_2, LegacyVersion.V1_20_1);
            if (newer.contains(packed)) evidence1171 = evidence1182 = evidence1192 = null;
        }
        LegacyVersion dataPack = evidence1132 != null || evidence1144 != null || evidence1152 != null || evidence1161 != null || evidence1165 != null || evidence1171 != null || evidence1182 != null || evidence1192 != null ? null : packed;
        String evidence = dataPack != null ? "Minecraft " + dataPack.id() + ", a data pack without code whose pack.mcmeta has that version's format" + (dataPack == LegacyVersion.V1_20_1 ? "" : " (hosted through the 1.20.1 chain)")
                : evidence1132 != null ? "Minecraft 1.13.2, " + evidence1132 + " (hosted through the 1.20.1 chain after forward stages Y0, Z0, A0, A1, A2, B and C)"
                : evidence1144 != null ? "Minecraft 1.14.4, " + evidence1144 + " (hosted through the 1.20.1 chain after forward stages Z0, A0, A1, A2, B and C)"
                : evidence1152 != null ? "Minecraft 1.15.2, " + evidence1152 + " (hosted through the 1.20.1 chain after forward stages A0, A1, A2, B and C)"
                : evidence1161 != null ? "Minecraft 1.16.1, " + evidence1161 + " (hosted through the 1.20.1 chain after forward stages A01, A1, A2, B and C)"
                : evidence1165 != null ? "Minecraft 1.16.5, " + evidence1165 + " (hosted through the 1.20.1 chain after forward stages A1, A2, B and C)"
                : evidence1171 != null ? "Minecraft 1.17.1, " + evidence1171 + " (hosted through the 1.20.1 chain after forward stages A2, B and C)"
                : evidence1182 != null ? "Minecraft 1.18.2, " + evidence1182 + " (hosted through the 1.20.1 chain after forward stages B and C)"
                : evidence1192 != null ? "Minecraft 1.19.2, " + evidence1192 + " (hosted through the 1.20.1 chain after forward stage C)"
                : evidence1201 != null ? "Minecraft 1.20.1, " + evidence1201
                : release != null ? "Minecraft " + release + ", " + releaseEvidence + " (hosted through the 1.20.1 chain after its own forward stage)"
                : forge1201Evidence(zip, text, loader);
        if (evidence == null) evidence = fallbackEvidence;
        if (evidence == null) return null;
        LegacyJar jar = new LegacyJar(path);
        readManifest(zip, jar);
        jar.coreModClass = null; // a Forge 1.20.1 jar has no FML coremod plugin
        for (LegacyModDecl d : mods) {
            if (d.name == null) d.name = d.legacyId;
            if (d.version == null || d.version.isBlank()) d.version = "0.0.0-legacy";
            d.mainClass = "";
            jar.mods.add(d);
        }
        jar.version = LegacyVersion.V1_20_1;
        if (dataPack != null && dataPack != LegacyVersion.V1_20_1) jar.sourceVersion = dataPack;
        if (evidence1192 != null) jar.sourceVersion = LegacyVersion.V1_19_2;
        if (release != null && jar.sourceVersion == null) jar.sourceVersion = LegacyVersion.V1_19_2;
        if (release != null && jar.sourceVersion == LegacyVersion.V1_19_2) jar.release = release;
        if (evidence1182 != null) jar.sourceVersion = LegacyVersion.V1_18_2;
        if (evidence1182 != null) {
            jar.sourceVersionDetail = Mc1182Jars.sourceVersionDetail(dependencyRange(text, "minecraft"));
            if (jar.sourceVersionDetail == null) jar.sourceVersionDetail = "1.18.2";
            jar.release = Mc1182Jars.release(zip, path, dependencyRange(text, "minecraft"));
        }
        if (evidence1171 != null) jar.sourceVersion = LegacyVersion.V1_17_1;
        if (evidence1165 != null) jar.sourceVersion = LegacyVersion.V1_16_5;
        if (evidence1161 != null) jar.sourceVersion = LegacyVersion.V1_16_1;
        if (evidence1152 != null) jar.sourceVersion = LegacyVersion.V1_15_2;
        if (evidence1144 != null) jar.sourceVersion = LegacyVersion.V1_14_4;
        if (evidence1132 != null) jar.sourceVersion = LegacyVersion.V1_13_2;
        jar.versionEvidence = evidence;
        return jar;
    }

    /**
     * Preserve Forge 1.20.1 {@code [[dependencies.<modid>]]} declarations for NeoForge mod dependency validation and ordering.
     * A few single-mod jars copied the Forge template's {@code examplemod} table owner without changing it to
     * their actual mod id. In that unambiguous case, associate the dependency tables with the sole declared mod.
     */
    private static void readForge1201Dependencies(String text, List<LegacyModDecl> mods) {
        if (mods.isEmpty()) return;
        java.util.regex.Pattern table = java.util.regex.Pattern.compile(
                "(?ms)^\\s*\\[\\[dependencies\\.([^\\]]+)\\]\\]\\s*(.*?)(?=^\\s*\\[|\\z)");
        java.util.regex.Pattern mandatoryPattern = java.util.regex.Pattern.compile(
                "(?i)^\\s*mandatory\\s*=\\s*(true|false)\\s*(?:#.*)?$");
        Map<String, LegacyModDecl> byId = new HashMap<>();
        for (LegacyModDecl mod : mods) byId.put(mod.legacyId, mod);
        var blocks = table.matcher(text);
        while (blocks.find()) {
            String owner = blocks.group(1).trim();
            String modId = null;
            String ordering = "NONE";
            String versionRange = null;
            String side = "BOTH";
            boolean mandatory = false;
            for (String raw : blocks.group(2).split("\\R")) {
                var string = TOML_STRING.matcher(raw);
                if (string.find()) {
                    String key = string.group(1);
                    String value = string.group(2) != null ? string.group(2) : string.group(3);
                    switch (key) {
                        case "modId" -> modId = value;
                        case "ordering" -> ordering = value;
                        case "versionRange" -> versionRange = value;
                        case "side" -> side = value;
                        default -> { }
                    }
                } else {
                    var bool = mandatoryPattern.matcher(raw);
                    if (bool.find()) mandatory = Boolean.parseBoolean(bool.group(1));
                }
            }
            if (modId == null || modId.isBlank()) continue;
            LegacyModDecl declaration = byId.get(owner);
            if (declaration == null && mods.size() == 1) declaration = mods.get(0);
            if (declaration == null) continue; // ambiguous owner in a multi-mod jar: do not guess
            String order = switch (ordering.toUpperCase(java.util.Locale.ROOT)) {
                case "AFTER" -> "after";
                case "BEFORE" -> "before";
                default -> "none";
            };
            // the side it is asked for on, in the word 1.12.2's dependency strings have for it
            String where = switch (side.trim().toUpperCase(java.util.Locale.ROOT)) {
                case "CLIENT" -> "-client";
                case "SERVER" -> "-server";
                default -> "";
            };
            String dependency = (mandatory ? "required-" : "") + order + where + ":" + modId;
            if (versionRange != null && !versionRange.isBlank() && !versionRange.equals("*")) dependency += "@" + versionRange;
            declaration.dependencies = declaration.dependencies == null || declaration.dependencies.isBlank()
                    ? dependency : declaration.dependencies + ";" + dependency;
        }
    }

    private static final java.util.regex.Pattern RANGE = java.util.regex.Pattern.compile("([\\[(])\\s*([^,\\])\\s]*)\\s*(?:(,)\\s*([^,\\])\\s]*)\\s*)?([\\])])");

    /** Maven version range ({@code [1.20,1.21)}, {@code [1.20.1]}, {@code (,1.21)}, several joined by commas) contains {@code version}. */
    /** A {@code versionRange} that names no version: {@code "*"}, empty, or text that is neither a Maven range nor a bare version. */
    static boolean namesNoVersion(String spec) {
        String s = spec.strip();
        return !RANGE.matcher(s).find() && !s.matches("\\d+(\\.\\d+)*");
    }

    static boolean rangeContains(String spec, int[] version) {
        var m = RANGE.matcher(spec);
        boolean any = false;
        while (m.find()) {
            any = true;
            String lo = m.group(2), hi = m.group(3) == null ? lo : m.group(4);
            boolean loIncl = m.group(1).equals("["), hiIncl = m.group(5).equals("]");
            // one version without a comma is that version (Maven writes it [v]; Extreme Sound Muffler 1.19.2 wrote "[1.19.2)", which Forge accepted): a
            // bracket of the wrong kind made the range empty, and the jar was not seen as a 1.19.2 jar
            if (m.group(3) == null && !lo.isEmpty()) loIncl = hiIncl = true;
            boolean ok = true;
            if (!lo.isEmpty()) {
                int c = compareVersions(version, lo);
                ok = loIncl ? c >= 0 : c > 0;
            }
            if (ok && !hi.isEmpty()) {
                int c = compareVersions(version, hi);
                ok = hiIncl ? c <= 0 : c < 0;
            }
            if (ok) return true;
        }
        // a bare version ("1.20.1") is a soft requirement in Maven's syntax, which Forge accepted for any version: accept it when it is 1.20.x, and a bare
        // comma list without brackets ("1.19,1.20.1,", a malformed range Forge also accepted) when it names 1.20 or 1.20.1
        if (any) return false;
        for (String v : spec.split(",")) if (v.strip().matches("1\\.20(\\.[01])?")) return true;
        return false;
    }

    private static int compareVersions(int[] version, String other) {
        String[] parts = other.split("[.\\-]");
        for (int i = 0; i < Math.max(version.length, parts.length); i++) {
            int a = i < version.length ? version[i] : 0;
            int b = 0;
            if (i < parts.length) {
                try {
                    b = Integer.parseInt(parts[i].replaceAll("\\D.*$", ""));
                } catch (NumberFormatException e) {
                    b = 0;
                }
            }
            if (a != b) return Integer.compare(a, b);
        }
        return 0;
    }

    /** The version range a {@code [[dependencies.X]]} table gives for {@code modId}, or null. */
    static String dependencyRange(String text, String modId) {
        var sections = java.util.regex.Pattern.compile("(?ms)^\\s*\\[\\[([^]]+)]]\\s*(.*?)(?=^\\s*\\[|\\z)").matcher(text);
        while (sections.find()) {
            if (!sections.group(1).startsWith("dependencies.")) continue;
            String block = sections.group(2);
            if (!java.util.regex.Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']" + java.util.regex.Pattern.quote(modId) + "[\"']\\h*(?:#.*)?$").matcher(block).find()) continue;
            var r = java.util.regex.Pattern.compile("(?m)^\\s*versionRange\\s*=\\s*[\"']([^\"']*)[\"']\\h*(?:#.*)?$").matcher(block);
            return r.find() ? r.group(1) : "";
        }
        return null;
    }

    /** The lower bound of the {@code forge} dependency range, else of {@code loaderVersion}; -1 when neither names one. */
    private static int forgeMajor(String text) {
        int forge = lowerBoundMajor(dependencyRange(text, "forge"));
        if (forge >= 0) return forge;
        var l = java.util.regex.Pattern.compile("(?m)^\\s*loaderVersion\\s*=\\s*[\"']([^\"']*)[\"']").matcher(text);
        return l.find() ? lowerBoundMajor(l.group(1)) : -1;
    }

    private static int lowerBoundMajor(String range) {
        var m = java.util.regex.Pattern.compile("[\\[(]\\s*(\\d+)").matcher(range == null ? "" : range);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /**
     * Why this {@code mods.toml} jar is for Minecraft 1.20.1, or null if it is not. In order: the declared {@code minecraft} range; the Forge version it
     * needs (46 is 1.20, 47 is 1.20.1, 48 and up are later versions); the data pack format (15 is 1.20 and 1.20.1). Many mods declare none of the first two,
     * and a range still written as a build placeholder ({@code ${minecraft_version_range}}) counts as none.
     */
    private static String forge1201Evidence(ZipFile zip, String text, String loader) throws IOException {
        String mc = dependencyRange(text, "minecraft");
        // a range left as the build's placeholder (${minecraft_version_range}: the jar was built without expanding it) declares nothing
        if (mc != null && mc.contains("${")) mc = null;
        // "*", an empty range, a build placeholder or no Maven range at all ("1.19,1.20.1,"): it names no version, so the Forge range and the jar decide.
        // A mods.toml that depends on neoforge instead (NeoForge 20.2 to 20.4, Minecraft 1.20.2+) is not taken on that basis.
        if (mc != null && namesNoVersion(mc)) {
            if (dependencyRange(text, "neoforge") != null) return null;
            mc = null;
        }
        // 1.20.0 alone ([1.20], [1.20,1.20.1)) is taken too: the same data pack format and, but for a handful of members, the same API
        if (mc != null) return rangeContains(mc, new int[] {1, 20, 1}) || rangeContains(mc, new int[] {1, 20}) ? "mods.toml depends on minecraft " + mc : null;
        int forge = lowerBoundMajor(dependencyRange(text, "forge"));
        if (forge < 0) {
            var l = java.util.regex.Pattern.compile("(?m)^\\s*loaderVersion\\s*=\\s*[\"']([^\"']*)[\"']").matcher(text);
            forge = l.find() ? lowerBoundMajor(l.group(1)) : -1;
        }
        if (forge == 46 || forge == 47) return "mods.toml needs Forge " + forge + " (Minecraft 1.20.1)";
        if (forge >= 48) return null;
        boolean hasCode = false;
        for (var en = zip.entries(); en.hasMoreElements(); ) {
            String n = en.nextElement().getName();
            if (n.endsWith(".class") && !n.startsWith("META-INF/")) {
                hasCode = true;
                break;
            }
        }
        if (!hasCode) return "data-only mod (mods.toml, no code)";
        ZipEntry pack = zip.getEntry("pack.mcmeta");
        if (pack != null) {
            try (InputStream in = zip.getInputStream(pack)) {
                var f = java.util.regex.Pattern.compile("\"pack_format\"\\s*:\\s*(\\d+)").matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                if (f.find() && f.group(1).equals("15")) return "pack.mcmeta pack_format 15 (Minecraft 1.20.1)";
            }
        }
        // Forge 41 to 45 (1.19.x) or no Forge range at all: nothing in the jar says which version it is. A mods.toml jar on NeoForge 1.21.1 cannot load
        // as it is, so it is attempted as 1.20.1 (SRG names are mostly shared with 1.19.4/1.20) and the result is reported.
        if (forge >= 0) return "mods.toml needs Forge " + forge + "+, Minecraft version not declared (assumed 1.20.1)";
        return null;
    }

    /**
     * What tells Forge 1.6.4 code from 1.7.x code, both of which link against {@code cpw.mods.fml}: names that exist in only one of the two
     * (counted per class, with the first example kept for the report).
     */
    static final class Markers {
        // 1.6.4 only: Icon (1.7: IIcon), the IconRegister, the 1.6 packet and event APIs, the Forge classes 1.7 moved, the SRG ids of Block.blocksList / Item.itemsList
        private static final String[] V164 = {"net/minecraft/util/Icon", "net/minecraft/client/renderer/texture/IconRegister",
                "net/minecraft/network/packet/Packet250CustomPayload", "net/minecraft/network/packet/Packet",
                "cpw/mods/fml/common/Mod$PreInit", "cpw/mods/fml/common/Mod$Init", "cpw/mods/fml/common/Mod$PostInit",
                "cpw/mods/fml/common/Mod$ServerStarting", "cpw/mods/fml/common/Mod$ServerStopping",
                "cpw/mods/fml/common/network/NetworkMod", "cpw/mods/fml/common/network/IPacketHandler",
                "cpw/mods/fml/common/network/PacketDispatcher", "cpw/mods/fml/common/registry/TickRegistry", "cpw/mods/fml/common/ITickHandler",
                "net/minecraftforge/event/ForgeSubscribe", "net/minecraftforge/event/Event", "net/minecraftforge/common/Configuration",
                "net/minecraftforge/common/ForgeDirection", "net/minecraftforge/liquids/", "net/minecraft/item/EnumToolMaterial",
                "net/minecraft/block/StepSound", "net/minecraft/util/EnumMovingObjectType", "net/minecraft/world/EnumGameType",
                "field_71973_m", "field_77698_e"};
        // 1.7.x only: IIcon, Blocks/Items, the 1.7 event, packet (SimpleNetworkWrapper) and tick APIs
        private static final String[] V17 = {"net/minecraft/util/IIcon", "net/minecraft/client/renderer/texture/IIconRegister",
                "net/minecraft/init/Blocks", "net/minecraft/init/Items", "cpw/mods/fml/common/eventhandler/",
                "cpw/mods/fml/common/network/simpleimpl/", "cpw/mods/fml/common/gameevent/", "net/minecraftforge/common/util/",
                "net/minecraftforge/common/config/", "net/minecraft/util/ChatComponentText", "net/minecraft/block/Block$SoundType"};

        // 1.5.2 only (absent from 1.6.4; legacy/*/hierarchy.txt diff): the string-path texture API, the Forge classes 1.6 moved
        private static final String[] V152 = {"net/minecraft/client/renderer/RenderEngine", "net/minecraft/client/renderer/texture/TextureStitched",
                "net/minecraft/client/renderer/texture/Texture", "net/minecraft/client/texturepacks/", "net/minecraftforge/common/ISidedInventory",
                "net/minecraftforge/common/IThrowableEntity", "net/minecraftforge/common/IArmorTextureProvider", "net/minecraft/block/BlockCloth",
                "net/minecraftforge/client/event/TextureLoadEvent", "cpw/mods/fml/client/ITextureFX"};
        // 1.6 and later only (absent from 1.5.2): EntityLivingBase, attributes, the resource system, @EventHandler, the 1.6 blocks
        private static final String[] V16 = {"net/minecraft/entity/EntityLivingBase", "net/minecraft/entity/ai/attributes/", "net/minecraft/util/ResourceLocation",
                "net/minecraft/client/resources/", "cpw/mods/fml/common/Mod$EventHandler", "net/minecraft/client/renderer/texture/TextureManager",
                "net/minecraft/client/renderer/texture/TextureAtlasSprite", "net/minecraft/client/renderer/entity/RendererLivingEntity",
                "net/minecraft/client/entity/AbstractClientPlayer", "net/minecraft/entity/passive/EntityHorse", "net/minecraft/block/BlockColored",
                "net/minecraft/block/BlockRotatedPillar", "cpw/mods/fml/common/Optional"};

        // 1.4.7 only (absent from 1.5.2; legacy/*/hierarchy.txt diff): FML's texture-FX helpers, the dispenser hooks, the 1.4 minecart registry and special-spawn event
        private static final String[] V147 = {"cpw/mods/fml/client/FMLTextureFX", "cpw/mods/fml/client/SpriteHelper", "cpw/mods/fml/common/IDispenseHandler",
                "cpw/mods/fml/common/IDispenserHandler", "net/minecraftforge/common/MinecartRegistry",
                "net/minecraftforge/event/entity/living/LivingSpecialSpawnEvent"};
        // 1.5.2 and later only (absent from 1.4.7): Forge classes added in 1.5. (Packaged vanilla names do not tell: the last 1.4.7 builds of Forge, 6.6.2.5xx, already
        // compiled mods against MCP 7 package names, so 1.4.7 jars mix notch names with a few net/minecraft/world/World.)
        private static final String[] V152_ONLY = {"net/minecraftforge/common/BiomeDictionary", "net/minecraftforge/common/IExtendedEntityProperties",
                "net/minecraftforge/common/FakePlayer", "net/minecraftforge/client/event/TextureStitchEvent", "net/minecraftforge/client/event/RenderGameOverlayEvent",
                "net/minecraftforge/client/event/RenderLivingEvent", "net/minecraftforge/client/event/RenderPlayerEvent", "net/minecraftforge/client/model/",
                "net/minecraftforge/common/network/", "cpw/mods/fml/relauncher/IClassNameTransformer"};
        /** Classes the ModLoader emulation keeps in net.minecraft.src (default package in a reobfuscated jar); every other net/minecraft/src name is flat vanilla. */
        private static final java.util.Set<String> ML_NAMES = java.util.Set.of("BaseMod", "ModLoader", "MLProp", "ModTextureStatic", "ModTextureAnimation",
                "TradeEntry", "EntityRendererProxy", "FMLRenderAccessLibrary");

        int v164, v17, v152, v16, v147, v152only, flat;

        /** Uses something 1.7.10 does not have. */
        boolean old() {
            return v164 > 0 || v152 > 0 || v16 > 0 || v147 > 0 || v152only > 0 || flat > 0;
        }

        String example164, example17, example152, example16, example147, example152only, exampleFlat;
        private double[] fingerprint;
        private boolean fingerprintRead;

        /** {@link NotchFingerprint#scores} of the jar, read once (it reads every class of the jar). */
        double[] fingerprint(ZipFile zip) {
            if (!fingerprintRead) {
                fingerprint = NotchFingerprint.scores(zip);
                fingerprintRead = true;
            }
            return fingerprint;
        }

        /** True when {@code pool} references a vanilla class by its flat MCP 6.x name {@code net/minecraft/src/<Name>} (1.4.7). */
        private static String flatVanilla(String pool) {
            int from = 0;
            for (int i; (i = pool.indexOf("net/minecraft/src/", from)) >= 0; from = i + 1) {
                int start = i + "net/minecraft/src/".length();
                int end = start;
                while (end < pool.length() && Character.isJavaIdentifierPart(pool.charAt(end))) end++;
                String name = pool.substring(start, end);
                if (!name.isEmpty() && !ML_NAMES.contains(name)) return name;
            }
            return null;
        }

        /** True when {@code pool} (one name per line) holds {@code name} as a whole class or field name (or a package prefix when it ends with '/'). */
        private static boolean has(String pool, String name) {
            int from = 0;
            for (int i; (i = pool.indexOf(name, from)) >= 0; from = i + 1) {
                if (name.endsWith("/")) return true;
                int end = i + name.length();
                // class names sit inside descriptors ("(Lnet/minecraft/util/Icon;)V"); a bare member name needs a boundary before it too
                boolean before = name.indexOf('/') >= 0 || i == 0 || !Character.isJavaIdentifierPart(pool.charAt(i - 1));
                boolean after = end >= pool.length() || !Character.isJavaIdentifierPart(pool.charAt(end));
                if (before && after) return true;
            }
            return false;
        }

        void scan(String pool, String entry) {
            if (entry.startsWith("META-INF/")) return;
            for (String m : V164) {
                if (has(pool, m)) {
                    v164++;
                    if (example164 == null) example164 = m.replaceAll("^.*/", "");
                    break;
                }
            }
            for (String m : V152) {
                if (has(pool, m)) {
                    v152++;
                    if (example152 == null) example152 = m.replaceAll("/$", "").replaceAll("^.*/", "");
                    break;
                }
            }
            for (String m : V16) {
                if (has(pool, m)) {
                    v16++;
                    if (example16 == null) example16 = m.replaceAll("/$", "").replaceAll("^.*/", "");
                    break;
                }
            }
            for (String m : V17) {
                if (has(pool, m)) {
                    v17++;
                    if (example17 == null) example17 = m.replaceAll("^.*/", "");
                    break;
                }
            }
            for (String m : V147) {
                if (has(pool, m)) {
                    v147++;
                    if (example147 == null) example147 = m.replaceAll("^.*/", "");
                    break;
                }
            }
            for (String m : V152_ONLY) {
                if (has(pool, m)) {
                    v152only++;
                    if (example152only == null) example152only = m.replaceAll("/$", "").replaceAll("^.*/", "");
                    break;
                }
            }
            String flatName = flatVanilla(pool);
            if (flatName != null) {
                flat++;
                if (exampleFlat == null) exampleFlat = flatName;
            }
        }
    }

    /** True when a mod of the jar declares {@code acceptedMinecraftVersions} (or mcmod.info {@code mcversion}) of {@code version}. */
    private static boolean declaresVersion(LegacyJar jar, Map<String, JsonObject> infos, LegacyVersion version) {
        for (LegacyModDecl decl : jar.mods) {
            if (LegacyVersion.fromMinecraftVersion(decl.acceptedMinecraftVersions) == version) return true;
        }
        for (JsonObject info : infos.values()) {
            if (info.has("mcversion") && LegacyVersion.fromMinecraftVersion(info.get("mcversion").getAsString()) == version) return true;
        }
        return false;
    }

    /** Everything the jar says about its Minecraft version, as written. */
    private static java.util.List<String> declaredVersions(LegacyJar jar, Map<String, JsonObject> infos) {
        java.util.List<String> all = new java.util.ArrayList<>();
        for (LegacyModDecl decl : jar.mods) if (decl.acceptedMinecraftVersions != null) all.add(decl.acceptedMinecraftVersions);
        for (JsonObject info : infos.values()) if (info.has("mcversion") && info.get("mcversion").isJsonPrimitive()) all.add(info.get("mcversion").getAsString());
        return all;
    }

    /** The family of a jar that links against {@code cpw.mods.fml}: 1.5.2, 1.6.4 or 1.7.x (1.7.10 shim). */
    private static LegacyVersion chooseCpw(ZipFile zip, LegacyJar jar, Map<String, JsonObject> infos, int refs17, Markers markers) {
        // the obfuscated names of the jar's own references outweigh a marker class and the file name: most markers of 1.6.4 (@PreInit, Icon) exist in 1.5.x too.
        // 1.4.7 was asked before (choose147); a jar with 1.7 API is not read for it, as there
        if (markers.v17 == 0) {
            double[] score = markers.fingerprint(zip);
            int clear = clearMatch(score);
            if (clear > 0) {
                jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), obfuscated names match Minecraft " + (clear == 1 ? "1.5.2" : "1.6.4") + " ("
                        + Math.round(score[clear] * 100) + "% of the member references; 1.4.7 " + Math.round(score[0] * 100) + "%, "
                        + (clear == 1 ? "1.6.4 " : "1.5.2 ") + Math.round(score[3 - clear] * 100) + "%)";
                return clear == 1 ? LegacyVersion.V1_5_2 : LegacyVersion.V1_6_4;
            }
        }
        if (markers.v164 > 0 && markers.v17 == 0 && markers.v152 > 0 && markers.v16 == 0) {
            jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes) and uses 1.5.2-only API (" + markers.v152 + " classes, e.g. " + markers.example152 + ")";
            return LegacyVersion.V1_5_2;
        }
        if (markers.v164 > 0 && markers.v17 == 0) {
            // the 1.6.4 markers (Icon, @PreInit, ForgeSubscribe...) exist in 1.5.2 as well: with neither side's own API present, the declared version decides
            // (a jar that also carries 1.6 API, like Immibis Core's texture switch, still is a 1.5.2 jar when it declares 1.5.2 and uses 1.5.2-only API)
            if ((markers.v16 == 0 || markers.v152 > 0) && declaresVersion(jar, infos, LegacyVersion.V1_5_2)) {
                jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), 1.5.2 declared";
                return LegacyVersion.V1_5_2;
            }
            // nothing declared: a file name naming 1.5.2 (and no 1.6-only API) is the last hint
            if (markers.v16 == 0 && jar.fileName().matches("(?i).*(1\\.5\\.2|mc15x).*")) {
                jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), file name says 1.5.2";
                return LegacyVersion.V1_5_2;
            }
            jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes) and uses 1.6.4-only API (" + markers.v164 + " classes, e.g. " + markers.example164 + ")";
            return LegacyVersion.V1_6_4;
        }
        if (markers.v164 == 0 && markers.v17 == 0) {
            // nothing in the code tells them apart: the declared Minecraft version does
            if (declaresVersion(jar, infos, LegacyVersion.V1_5_2)) {
                jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), 1.5.2 declared";
                return LegacyVersion.V1_5_2;
            }
            if (markers.v16 == 0 && jar.fileName().matches("(?i).*(1\\.5\\.2|mc15x).*")) {
                jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), file name says 1.5.2";
                return LegacyVersion.V1_5_2;
            }
            for (LegacyModDecl decl : jar.mods) {
                if (LegacyVersion.fromMinecraftVersion(decl.acceptedMinecraftVersions) == LegacyVersion.V1_6_4) {
                    jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), @Mod(acceptedMinecraftVersions=" + decl.acceptedMinecraftVersions + ")";
                    return LegacyVersion.V1_6_4;
                }
            }
            for (JsonObject info : infos.values()) {
                if (info.has("mcversion") && LegacyVersion.fromMinecraftVersion(info.get("mcversion").getAsString()) == LegacyVersion.V1_6_4) {
                    jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), mcmod.info mcversion=" + info.get("mcversion").getAsString();
                    return LegacyVersion.V1_6_4;
                }
            }
            // a jar that names Minecraft by obfuscated (notch) names cannot be 1.7.x: the obfuscation that fits is the version (Advanced Survival declares nothing)
            double[] fp = markers.fingerprint(zip);
            if (fp != null && fp[2] >= 0.6 && fp[2] > fp[1] + 0.15) {
                jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), obfuscated names match Minecraft 1.6.4 (" + Math.round(fp[2] * 100) + "% of the member references)";
                return LegacyVersion.V1_6_4;
            }
        }
        jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes)"
                + (markers.v17 > 0 ? ", 1.7-only API (" + markers.v17 + " classes, e.g. " + markers.example17 + ")" : "");
        return LegacyVersion.V1_7_10;
    }

    /**
     * Forge 1.4.7: told from 1.5.2 and later by what it does not have. 1.4.x mods name Minecraft by obfuscated (notch) names, or by the flat
     * {@code net/minecraft/src/<Name>} of MCP 6.x; none of the packaged vanilla names, 1.5 Forge classes or 1.6/1.7 markers appear. Positive evidence, in order:
     * flat names, a 1.4.7-only FML/Forge class, the notch fingerprint (member references that resolve against the 1.4.7 table but not the 1.5.2/1.6.4 ones),
     * the declared Minecraft version. Returns null when the jar is not 1.4.7 (or nothing says so), leaving the other versions' detection untouched.
     */
    static final String OTHER_VERSION_REASON = "built for another Minecraft version: its obfuscated names match none of the releases from 1.4 to 1.6.4 this build has names for";

    /** True when a jar with enough obfuscated member references (the scores exist) fits none of the three supported obfuscations (every one under 0.5; real matches score 0.66 and up). */
    static boolean otherVersionScores(double[] score) {
        return score != null && score[0] < 0.5 && score[1] < 0.5 && score[2] < 0.5;
    }

    /** The index in {@link NotchFingerprint#scores} of the version the references clearly match (60 % or more, 15 points ahead of both others), or -1. */
    static int clearMatch(double[] score) {
        if (score == null) return -1;
        for (int v = 0; v < score.length; v++) {
            boolean clear = score[v] >= 0.6;
            for (int o = 0; o < score.length; o++) clear &= o == v || score[v] > score[o] + 0.15;
            if (clear) return v;
        }
        return -1;
    }

    private static LegacyVersion choose147(ZipFile zip, LegacyJar jar, Map<String, JsonObject> infos, int refs17, Markers markers, boolean modLoader) {
        if (markers.v17 > 0) return null;
        // the notch fingerprint is the strongest evidence, so it comes first and overrides the 1.5.2/1.6 markers (1.4.7 jars use @PreInit, ISidedInventory...)
        boolean candidate = refs17 > 0 || modLoader;
        double[] score = candidate ? markers.fingerprint(zip) : null;
        if (clearMatch(score) == 0) {
            jar.versionEvidence = "obfuscated names match Minecraft 1.4.7 (" + Math.round(score[0] * 100) + "% of the member references; 1.5.2 " + Math.round(score[1] * 100)
                    + "%, 1.6.4 " + Math.round(score[2] * 100) + "%)";
            return LegacyVersion.V1_4_7;
        }
        // an older or newer version's obfuscation clearly fits better (a 1.5.2 ModLoader mod can name flat net/minecraft/src classes as well)
        if (score != null && (score[1] >= 0.6 || score[2] >= 0.6) && Math.max(score[1], score[2]) > score[0] + 0.15) return null;
        if (markers.v16 > 0 || markers.v152only > 0) return null;
        if (markers.flat > 0) {
            jar.versionEvidence = "names Minecraft classes by their flat MCP 6.x names (net/minecraft/src/" + markers.exampleFlat + ")";
            return LegacyVersion.V1_4_7;
        }
        if (markers.v147 > 0) {
            jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes) and uses 1.4.7-only API (" + markers.v147 + " classes, e.g. " + markers.example147 + ")";
            return LegacyVersion.V1_4_7;
        }
        if (!candidate) return null;
        if (declaresVersion(jar, infos, LegacyVersion.V1_4_7)) {
            jar.versionEvidence = "1.4.x declared" + (modLoader ? " (ModLoader mod)" : "");
            return LegacyVersion.V1_4_7;
        }
        // tiny jars give the fingerprint too little to count: their file name (BiblioCraft-1.4.7.zip, PonySocks147.jar, ...MC1.4...) is the last hint
        String fileName = jar.path.getFileName().toString().toLowerCase();
        if (java.util.regex.Pattern.compile("(^|[^0-9.])1\\.4\\.[67]([^0-9]|$)|mc1\\.4|[a-z]147([^0-9]|$)").matcher(fileName).find()) {
            jar.versionEvidence = "links against cpw.mods.fml (" + refs17 + " classes), file name names Minecraft 1.4";
            return LegacyVersion.V1_4_7;
        }
        // a ModLoader mod that says a later version: its few references cannot show it (chooseVersion takes the declaration)
        if (modLoader && refs17 == 0 && !declaresVersion(jar, infos, LegacyVersion.V1_5_2) && !declaresVersion(jar, infos, LegacyVersion.V1_6_4)) {
            // BaseMod exists up to 1.5.2; without any other evidence a bare ModLoader mod is taken for the oldest supported version
            // ... unless its obfuscated names fit none of the supported versions (a snapshot's, or a neighbour's in a build without its table): then it is reported, not guessed. Only here: Minecraft 1.2.5 and Beta jars were
            // decided before this point (they never reach it), and a jar with any other evidence (declared version, markers, file name) keeps its version.
            for (LegacyVersion later : new LegacyVersion[] {LegacyVersion.V1_5_2, LegacyVersion.V1_6_4}) {
                // ... or its class hierarchy cannot be 1.4's
                if (!org.kylebeep.legacyconnector.loader.transform.NeighbourNames.ruledOut(zip, "1.4.7")) break;
                if (org.kylebeep.legacyconnector.loader.transform.NeighbourNames.ruledOut(zip, later.id())) continue;
                jar.versionEvidence = "ModLoader mod (extends BaseMod); its classes cannot implement what they do under the names of 1.4.7: taken for " + later.id();
                return later;
            }
            if (jar.sourceVersion == null && otherVersionScores(score)) jar.otherVersionReason = OTHER_VERSION_REASON;
            jar.versionEvidence = "ModLoader mod (extends BaseMod), no version evidence: taken for 1.4.7";
            return LegacyVersion.V1_4_7;
        }
        return null;
    }

    /**
     * Which version's obfuscation a notch-named jar was built against: the share of its member references (to default-package owners the jar does not define)
     * that resolve in the notch table of 1.4.7, 1.5.2 and 1.6.4 respectively ({@code legacy/<id>/notch.txt}, same owner, name and descriptor). The obfuscation
     * is re-randomized with every Minecraft release, so only the right version matches more than a few percent.
     */
    static final class NotchFingerprint {
        private NotchFingerprint() {}

        /**
         * {1.4.7, 1.5.2, 1.6.4} match ratios, or null when the jar has too few member references into obfuscated classes to say. A release's ratio is the best of its line
         * (1.6.4 stands for 1.6.1 to 1.6.4 as well): when the supported ones do not explain the jar, the ones next to them are asked.
         */
        static double[] scores(ZipFile zip) {
            java.util.Set<String> own = new java.util.HashSet<>();
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class")) own.add(n.substring(0, n.length() - 6));
            }
            org.kylebeep.legacyconnector.loader.mapping.NotchNames[] tables = {
                    org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.4.7"),
                    org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.5.2"),
                    org.kylebeep.legacyconnector.loader.mapping.NotchNames.get("1.6.4")};
            int[] hits = new int[3];
            int[] total = {0};
            en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry entry = en.nextElement();
                if (entry.isDirectory() || !entry.getName().endsWith(".class")) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                            return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitMethodInsn(int opcode, String owner, String mname, String mdesc, boolean itf) {
                                    count(owner, mname, mdesc, false);
                                }

                                @Override
                                public void visitFieldInsn(int opcode, String owner, String fname, String fdesc) {
                                    count(owner, fname, fdesc, true);
                                }

                                private void count(String owner, String mname, String mdesc, boolean field) {
                                    // only members whose name is itself obfuscated tell the versions apart ("a", "b"... or "func_" free names of 1-3 letters)
                                    if (owner.indexOf('/') >= 0 || own.contains(owner) || mname.length() > 3 || mname.startsWith("<")) return;
                                    total[0]++;
                                    for (int v = 0; v < 3; v++) {
                                        String r = field ? tables[v].field(owner, mname, null) : tables[v].method(owner, mname, mdesc, null);
                                        if (r != null) hits[v]++;
                                    }
                                }
                            };
                        }
                    }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                } catch (IOException | RuntimeException e) {
                    // an unreadable class does not count
                }
            }
            if (total[0] < 15) return null;
            double[] shares = {hits[0] / (double) total[0], hits[1] / (double) total[0], hits[2] / (double) total[0]};
            if (Math.max(shares[0], Math.max(shares[1], shares[2])) < 0.85) {
                String[] lines = {"1.4.7", "1.5.2", "1.6.4"};
                for (int v = 0; v < 3; v++) shares[v] = Math.max(shares[v], org.kylebeep.legacyconnector.loader.transform.NeighbourNames.bestShare(zip, lines[v]));
            }
            return shares;
        }
    }

    private static LegacyVersion chooseVersion(ZipFile zip, LegacyJar jar, Map<String, JsonObject> infos, int refs17, int refs112, Markers markers, boolean modLoader) {
        // 0. Forge 1.4.7 / ModLoader: decided on what it lacks (see choose147); leaves the other versions as they were
        if (refs112 == 0) {
            LegacyVersion v147 = choose147(zip, jar, infos, refs17, markers, modLoader);
            if (v147 != null) return v147;
        }
        // 1. The package the code actually links against is the most reliable signal.
        if (refs17 > 0 && refs112 == 0) return chooseCpw(zip, jar, infos, refs17, markers);
        if (refs112 > 0 && refs17 == 0) {
            jar.versionEvidence = "links against net.minecraftforge.fml (" + refs112 + " classes)";
            return LegacyVersion.V1_12_2;
        }
        // 2. Declared versions.
        for (LegacyModDecl decl : jar.mods) {
            LegacyVersion v = LegacyVersion.fromMinecraftVersion(decl.acceptedMinecraftVersions);
            if (v != null) {
                jar.versionEvidence = "@Mod(acceptedMinecraftVersions=" + decl.acceptedMinecraftVersions + ")";
                return v;
            }
        }
        for (JsonObject info : infos.values()) {
            if (info.has("mcversion")) {
                LegacyVersion v = LegacyVersion.fromMinecraftVersion(info.get("mcversion").getAsString());
                if (v != null) {
                    jar.versionEvidence = "mcmod.info mcversion=" + info.get("mcversion").getAsString();
                    return v;
                }
            }
        }
        if (refs17 > 0 || refs112 > 0) {
            if (refs17 == refs112 && org.kylebeep.legacyconnector.loader.transform.compat.SerializationIsBadFamily1122.matches(jar)) {
                jar.versionEvidence = "audited dual-FML core plugin in the 1.12.2 folder";
                return LegacyVersion.V1_12_2;
            }
            jar.versionEvidence = "mixed FML references, majority wins";
            return refs17 >= refs112 ? LegacyVersion.V1_7_10 : LegacyVersion.V1_12_2;
        }
        if (modLoader && refs17 == 0 && refs112 == 0) {
            // a bare ModLoader mod (BaseMod subclass, no FML, no mcmod.info) that choose147 rejected because another version's notch names fit better
            double[] fp = markers.fingerprint(zip);
            if (fp != null && fp[1] >= 0.6 && fp[1] > fp[2] + 0.15) {
                jar.versionEvidence = "ModLoader mod, obfuscated names match Minecraft 1.5.2 (" + Math.round(fp[1] * 100) + "% of the member references)";
                return LegacyVersion.V1_5_2;
            }
            if (fp != null && fp[2] >= 0.6 && fp[2] > fp[1] + 0.15) {
                jar.versionEvidence = "ModLoader mod, obfuscated names match Minecraft 1.6.4 (" + Math.round(fp[2] * 100) + "% of the member references)";
                return LegacyVersion.V1_6_4;
            }
        }
        return null;
    }

    private static final java.util.regex.Pattern DECOY_MC_RANGE = java.util.regex.Pattern.compile(
            "modId\\s*=\\s*[\"']minecraft[\"'][^\\[]*?versionRange\\s*=\\s*[\"']\\[1\\.([0-9]|1[0-2])(\\.[0-9]+)?\\][\"']", java.util.regex.Pattern.DOTALL);

    /** A mods.toml that only exists to stop modern loaders: it pins {@code minecraft} to one pre-1.13 version and the jar also carries an {@code mcmod.info}. */
    static boolean decoyModsToml(ZipFile zip) throws IOException {
        ZipEntry toml = zip.getEntry("META-INF/mods.toml");
        if (toml == null || zip.getEntry("mcmod.info") == null || zip.getEntry("META-INF/neoforge.mods.toml") != null || zip.getEntry("fabric.mod.json") != null) return false;
        try (InputStream in = zip.getInputStream(toml)) {
            return DECOY_MC_RANGE.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8)).find();
        }
    }

    /** The lower bound of {@code loaderVersion} in a mods.toml ("[28,)" is 28), or -1. Forge 1.20.1 is loader 47. */
    static int loaderLowerBound(String toml) {
        var m = java.util.regex.Pattern.compile("(?m)^\\s*loaderVersion\\s*=\\s*[\"']\\s*[\\[(]\\s*(\\d+)").matcher(toml);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /**
     * A 1.12.2 jar carrying a mods.toml written for an older Forge (a 1.14-1.19 template or a dual build: loader 28, 33; Mouse Tweaks,
     * Mixin Compatibility, Botania Needs It): the toml cannot be a Forge 1.20.1 one (loaderVersion below 47, its minecraft range, if any,
     * is not one made for 1.20) and the code is a 1.12 mod ({@code @Mod(modid = ...)}, no 1.13+ lifecycle API). Read as 1.20.1, its 1.12 {@code @Mod}
     * became a NeoForge one without a value and the game did not start. Nothing else in the jar may speak against the 1.12 reading: the toml
     * names one mod, any minecraft dependency is that mod's own, a 1.12 {@code @Mod} has that id and accepts 1.12.2, and the mod's
     * mcmod.info entry, if there is one, is for 1.12.2.
     */
    /**
     * One jar for several Minecraft versions (a mod's single Forge build: an mcmod.info and an FML core plugin for 1.8-1.12, a mods.toml for
     * Forge 25+ with no Minecraft range). Its mods.toml was written for the Forge of 1.13-1.16, not for 1.20.1, so the jar is the legacy mod it also is:
     * read as a 1.20.1 mod it kept its stand-ins for vanilla classes in net.minecraft packages (which split the game's module) and its modern
     * Forge JS coremods. A Minecraft range that includes 1.20.1, or a Forge range from 1.20's (47) up, keeps it a 1.20.1 mod.
     */
    static boolean universalLegacyJar(ZipFile zip) throws IOException {
        ZipEntry toml = zip.getEntry("META-INF/mods.toml");
        if (toml == null || zip.getEntry("mcmod.info") == null || zip.getEntry("META-INF/neoforge.mods.toml") != null
                || zip.getEntry("fabric.mod.json") != null || zip.getEntry("quilt.mod.json") != null) return false;
        String text;
        try (InputStream in = zip.getInputStream(toml)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int loader = loaderLowerBound(text);
        if (loader < 0 || loader >= 47) return false;
        String mc = dependencyRange(text, "minecraft");
        // a jar that pins a Minecraft version says which version it is for (decided by the other checks); this one names none
        if (mc != null) return false;
        String forge = dependencyRange(text, "forge");
        if (forge != null && lowerBoundMajor(forge) >= 47) return false;
        if (legacyCorePlugin(zip)) return true;
        for (var entries = zip.entries(); entries.hasMoreElements(); ) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory() || !entry.getName().endsWith(".class")) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                ClassReader reader = new ClassReader(in.readAllBytes());
                if (!constantPoolText(reader).contains(MOD_1_12)) continue;
                boolean[] modid = {false};
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                        if (!descriptor.equals(MOD_1_12)) return null;
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override public void visit(String name, Object value) {
                                if ("modid".equals(name)) modid[0] = true;
                            }
                        };
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (modid[0]) return true;
            } catch (RuntimeException e) {
                // an unreadable class decides nothing
            }
        }
        return false;
    }

    static boolean staleForgeModsToml(ZipFile zip) throws IOException {
        return staleForgeModsToml(zip, null);
    }

    static boolean staleForgeModsToml(ZipFile zip, Path path) throws IOException {
        ZipEntry toml = zip.getEntry("META-INF/mods.toml");
        if (toml == null || zip.getEntry("META-INF/neoforge.mods.toml") != null || zip.getEntry("fabric.mod.json") != null
                || zip.getEntry("quilt.mod.json") != null) return false;
        String text;
        try (InputStream in = zip.getInputStream(toml)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        int loader = loaderLowerBound(text);
        if (loader < 0 || loader >= 47) return false;
        String tomlId = null;
        var idPattern = java.util.regex.Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']");
        int minecraftDeps = 0;
        boolean otherOwner = false, removedApi = false;
        for (String block : text.split("(?m)^\\s*\\[\\[")) {
            if (block.startsWith("mods]]")) {
                var id = idPattern.matcher(block);
                if (!id.find() || tomlId != null) return false; // no id, or several mods: not one 1.12 mod's leftover
                tomlId = id.group(1);
            } else if (block.startsWith("dependencies.")) {
                int end = block.indexOf("]]");
                if (end < 0) return false;
                var id = idPattern.matcher(block);
                if (!id.find() || !"minecraft".equals(id.group(1))) continue;
                // there must be one minecraft dependency, of the one mod; under another id (a renamed mod whose template was not: "geckolib" beside the mod
                // "geckolib3" of the 1.12.2 build) only with code that no Forge from 1.13 on can run
                if (++minecraftDeps > 1 || tomlId == null) return false;
                otherOwner = !tomlId.equals(block.substring("dependencies.".length(), end));
            }
        }
        if (tomlId == null) return false;
        String mc = dependencyRange(text, "minecraft");
        // a range made for 1.20 ([1.20,1.21)) speaks for a 1.20.1 toml; an open one from an older template ([1.14.4,)) does not
        if (mc != null && rangeContains(mc, new int[] {1, 20, 1}) && !rangeContains(mc, new int[] {1, 19, 2})) return false;
        boolean legacyMod = false;
        for (var entries = zip.entries(); entries.hasMoreElements(); ) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory() || !entry.getName().endsWith(".class")) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                ClassReader reader = new ClassReader(in.readAllBytes());
                String pool = constantPoolText(reader);
                if (pool.contains("net/minecraftforge/fml/javafmlmod/") || pool.contains("net/minecraftforge/fml/event/lifecycle/")
                        || pool.contains("net/minecraftforge/fml/ModLoadingContext")) return false;
                removedApi |= pool.contains("net/minecraftforge/fml/common/event/FML") || pool.contains("net/minecraftforge/fml/relauncher/")
                        || pool.contains("net/minecraftforge/fml/common/registry/");
                if (!pool.contains(MOD_1_12)) continue;
                boolean[] keys = {false, false}; // modid, value
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                        if (!descriptor.equals(MOD_1_12)) return null;
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override public void visit(String name, Object value) {
                                if ("modid".equals(name)) keys[0] = true;
                                if ("value".equals(name)) keys[1] = true;
                            }
                        };
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (keys[1]) return false; // a 1.13+ @Mod("id")
                if (!keys[0]) continue;
                LegacyModDecl decl = readModAnnotation(reader);
                if (decl == null || !tomlId.equals(decl.legacyId)) continue;
                // a range the 1.12 @Mod declares must accept 1.12.2
                if (decl.acceptedMinecraftVersions != null && !decl.acceptedMinecraftVersions.isBlank() && !unfilledPlaceholder(decl.acceptedMinecraftVersions)
                        && !decl.acceptedMinecraftVersions.equals("1.12.2") && !rangeContains(decl.acceptedMinecraftVersions, new int[] {1, 12, 2})) return false;
                legacyMod = true;
            } catch (RuntimeException e) {
                return false;
            }
        }
        if (!legacyMod || otherOwner && !removedApi) return false;
        // the mod's mcmod.info entry, if any, must be for 1.12.2
        if (zip.getEntry("mcmod.info") != null) {
            Map<String, JsonObject> info = readMcModInfo(zip, new LegacyJar(path != null ? path : Path.of(zip.getName())));
            JsonObject item = info.get(tomlId);
            String version = item == null ? null : str(item, "mcversion", null);
            if (version != null && !version.isBlank() && !unfilledPlaceholder(version) && !version.startsWith("1.12")) return false;
        }
        return true;
    }

    /**
     * A build-template value the mod's build never filled in ({@code "${mcversion}"}): it names no version, so it counts as absent (MixinCompat
     * 0.8 ships {@code "mcversion": "${mcversion}"} beside Forge's example mods.toml; read as a version it made the jar a modern mod).
     */
    static boolean unfilledPlaceholder(String value) {
        return value.contains("${");
    }

    /** A pre-1.13 FML mod may include an early template TOML even though its actual entrypoint and mcmod.info
     * identify the same 1.12.2 mod. Require corroborating legacy evidence before disregarding the TOML. */
    static boolean mismatchedEarlyModsToml(ZipFile zip, Path path) throws IOException {
        ZipEntry toml = zip.getEntry("META-INF/mods.toml");
        if (toml == null || zip.getEntry("mcmod.info") == null || zip.getEntry("META-INF/neoforge.mods.toml") != null
                || zip.getEntry("fabric.mod.json") != null || zip.getEntry("quilt.mod.json") != null) return false;
        String metadata;
        try (InputStream in = zip.getInputStream(toml)) {
            metadata = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String tomlId = null;
        String minecraftRange = null;
        String dependencyOwner = null;
        var idPattern = java.util.regex.Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']");
        for (String block : metadata.split("(?m)^\\s*\\[\\[")) {
            if (block.startsWith("mods]]")) {
                var id = idPattern.matcher(block);
                if (!id.find() || tomlId != null) return false; // ambiguous multi-mod metadata
                tomlId = id.group(1);
            } else if (block.startsWith("dependencies.")) {
                var end = block.indexOf("]]");
                if (end < 0) return false;
                var id = idPattern.matcher(block);
                if (!id.find() || !"minecraft".equals(id.group(1))) continue;
                if (minecraftRange != null) return false;
                var version = java.util.regex.Pattern.compile("(?m)^\\s*versionRange\\s*=\\s*[\"']([^\"']*)[\"']").matcher(block);
                if (!version.find()) return false;
                minecraftRange = version.group(1);
                dependencyOwner = block.substring("dependencies.".length(), end);
            }
        }
        // Old jars sometimes ship an early template with no Minecraft dependency at all.
        // A declared modern range remains authoritative; only an absent range or the known
        // 1.13 template can be overridden by the corroborating 1.12 evidence below.
        if (tomlId == null || (minecraftRange != null && (!tomlId.equals(dependencyOwner)
                || !minecraftRange.matches("\\[1\\.13(?:\\.\\d+)?\\]")))) return false;
        Map<String, JsonObject> info = readMcModInfo(zip, new LegacyJar(path));
        boolean foundLegacy = false;
        for (var entries = zip.entries(); entries.hasMoreElements();) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory() || !entry.getName().endsWith(".class")) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                ClassReader reader = new ClassReader(in.readAllBytes());
                String pool = constantPoolText(reader);
                // A genuinely modern entrypoint or lifecycle API may coexist with a 1.12 entrypoint.
                // Such a dual-version jar belongs to the TOML loader, never to the legacy lane.
                if (pool.contains("net/minecraftforge/fml/javafmlmod/")
                        || pool.contains("net/minecraftforge/fml/event/lifecycle/")
                        || pool.contains("net/minecraftforge/fml/ModLoadingContext")) return false;
                if (!pool.contains(MOD_1_12)) continue;
                boolean[] modernMod = {false};
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                        if (!descriptor.equals(MOD_1_12)) return null;
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override public void visit(String name, Object value) {
                                if ("value".equals(name) && value instanceof String s && !s.isBlank()) modernMod[0] = true;
                            }
                        };
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (modernMod[0]) return false;
                if (minecraftRange == null && !pool.contains("net/minecraftforge/fml/common/event/FML")) continue;
                LegacyModDecl decl = readModAnnotation(reader);
                if (decl == null || decl.legacyId == null || decl.acceptedMinecraftVersions == null
                        || !(decl.acceptedMinecraftVersions.equals("1.12.2")
                                || rangeContains(decl.acceptedMinecraftVersions, new int[] {1, 12, 2}))) continue;
                if (!tomlId.equals(decl.legacyId)) continue;
                JsonObject item = info.get(decl.legacyId);
                if (item == null || !"1.12.2".equals(str(item, "mcversion", null))) continue;
                foundLegacy = true;
            } catch (RuntimeException ignored) {
                // Do not classify a jar we cannot inspect safely.
                return false;
            }
        }
        return foundLegacy;
    }

    /**
     * A 1.7.x jar built from a 1.14+ template keeps the example {@code mods.toml} next to its {@code mcmod.info} (Overloaded Armor Bar 1.7.10): no
     * {@code minecraft} dependency in it, FML code of the 1.7 package and none of the 1.12+ one. Such a jar is a legacy mod, not a Forge 1.20.1 one.
     */
    static boolean strayTemplateModsToml(ZipFile zip) throws IOException {
        ZipEntry toml = zip.getEntry("META-INF/mods.toml");
        if (toml == null || zip.getEntry("mcmod.info") == null || zip.getEntry("META-INF/neoforge.mods.toml") != null || zip.getEntry("fabric.mod.json") != null) return false;
        try (InputStream in = zip.getInputStream(toml)) {
            if (dependencyRange(new String(in.readAllBytes(), StandardCharsets.UTF_8), "minecraft") != null) return false;
        }
        boolean fml17 = false;
        byte[] a = "cpw/mods/fml/".getBytes(StandardCharsets.ISO_8859_1), b = "net/minecraftforge/fml/".getBytes(StandardCharsets.ISO_8859_1);
        for (var en = zip.entries(); en.hasMoreElements(); ) {
            ZipEntry e = en.nextElement();
            if (e.isDirectory() || !e.getName().endsWith(".class")) continue;
            String text;
            try (InputStream in = zip.getInputStream(e)) {
                text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            }
            if (text.contains(new String(b, StandardCharsets.ISO_8859_1))) return false;
            if (text.contains(new String(a, StandardCharsets.ISO_8859_1))) fml17 = true;
        }
        return fml17;
    }

    private static boolean legacyCorePlugin(ZipFile zip) throws IOException {
        ZipEntry manifest = zip.getEntry(JarFile.MANIFEST_NAME);
        if (manifest == null) return false;
        try (InputStream in = zip.getInputStream(manifest)) {
            return new Manifest(in).getMainAttributes().getValue("FMLCorePlugin") != null;
        }
    }

    /** NeoForge's own FML service files: a jar that registers one is a NeoForge library (see {@link #inspect}). */
    static final List<String> NEOFORGE_SPI_SERVICES = List.of(
            "META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader",
            "META-INF/services/net.neoforged.neoforgespi.locating.IModFileCandidateLocator",
            "META-INF/services/net.neoforged.neoforgespi.locating.IModFileReader");

    static boolean neoForgeSpiServices(ZipFile zip) {
        for (String s : NEOFORGE_SPI_SERVICES) if (zip.getEntry(s) != null) return true;
        return false;
    }

    /** {@code Automatic-Module-Name}, else {@code Implementation-Title}, lower case: the id a service jar without mod metadata goes by. */
    private static String serviceId(ZipFile zip) {
        ZipEntry entry = zip.getEntry(JarFile.MANIFEST_NAME);
        if (entry == null) return null;
        try (InputStream in = zip.getInputStream(entry)) {
            Attributes attrs = new Manifest(in).getMainAttributes();
            String id = attrs.getValue("Automatic-Module-Name");
            if (id == null || id.isBlank()) id = attrs.getValue("Implementation-Title");
            return id == null || id.isBlank() ? null : id.strip().toLowerCase(java.util.Locale.ROOT);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** As FML read it: 0 when it is missing or no number. */
    static int tweakOrder(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void readManifest(ZipFile zip, LegacyJar jar) throws IOException {
        ZipEntry entry = zip.getEntry(JarFile.MANIFEST_NAME);
        if (entry == null) return;
        try (InputStream in = zip.getInputStream(entry)) {
            Attributes attrs = new Manifest(in).getMainAttributes();
            jar.coreModClass = attrs.getValue("FMLCorePlugin");
            jar.coreModContainsMod = "true".equalsIgnoreCase(attrs.getValue("FMLCorePluginContainsFMLMod"));
            jar.tweakClass = attrs.getValue("TweakClass");
            jar.tweakOrder = tweakOrder(attrs.getValue("TweakOrder"));
            jar.mixinConfigs = attrs.getValue("MixinConfigs");
            jar.accessTransformer = attrs.getValue("FMLAT");
        } catch (IOException | RuntimeException e) {
            jar.notes.add("Malformed manifest: " + e.getMessage());
        }
    }

    /** mcmod.info is either a bare array (v1) or {@code {"modListVersion":2,"modList":[...]}}. */
    private static Map<String, JsonObject> readMcModInfo(ZipFile zip, LegacyJar jar) {
        Map<String, JsonObject> out = new HashMap<>();
        ZipEntry entry = zip.getEntry("mcmod.info");
        if (entry == null) return out;
        try (InputStream in = zip.getInputStream(entry)) {
            String text = OldText.decode(in.readAllBytes());
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setLenient(true); // plenty of legacy files have trailing commas or comments
            JsonElement root = JsonParser.parseReader(reader);
            JsonArray list = root.isJsonArray() ? root.getAsJsonArray()
                    : root.getAsJsonObject().getAsJsonArray("modList");
            if (list == null && root.isJsonObject()) list = root.getAsJsonObject().getAsJsonArray("modlist"); // TreeCapitator, ...
            if (list == null) return out;
            for (JsonElement e : list) {
                if (e.isJsonObject() && e.getAsJsonObject().has("modid")) {
                    out.put(e.getAsJsonObject().get("modid").getAsString(), e.getAsJsonObject());
                }
            }
        } catch (Exception e) {
            jar.notes.add("Could not parse mcmod.info: " + e.getMessage());
        }
        return out;
    }

    static void applyMcModInfo(LegacyModDecl decl, JsonObject info) {
        decl.name = str(info, "name", decl.name);
        if (decl.version == null || decl.version.isBlank() || decl.version.contains("${")) decl.version = str(info, "version", decl.version);
        decl.description = str(info, "description", decl.description);
        decl.url = str(info, "url", decl.url);
        decl.logoFile = str(info, "logoFile", decl.logoFile);
        decl.credits = str(info, "credits", decl.credits);
        JsonElement authors = info.has("authorList") ? info.get("authorList") : info.get("authors");
        if (authors != null && authors.isJsonArray()) {
            for (JsonElement a : authors.getAsJsonArray()) decl.authors.add(a.getAsString());
        }
        if (decl.acceptedMinecraftVersions == null) decl.acceptedMinecraftVersions = str(info, "mcversion", null);
        // FML orders by the mcmod.info lists when the mod asks for it (useDependencyInformation).
        // FMLModContainer.bindMetadata: they replace the annotation's then, unless that says useMetadata = false.
        if (!decl.overridesMetadata && info.has("useDependencyInformation") && info.get("useDependencyInformation").isJsonPrimitive()
                && info.get("useDependencyInformation").getAsBoolean()) {
            StringBuilder extra = new StringBuilder();
            for (String key : new String[] {"requiredMods", "dependencies", "dependants"}) {
                JsonElement list = info.get(key);
                if (list == null || !list.isJsonArray()) continue;
                for (JsonElement id : list.getAsJsonArray()) {
                    if (!id.isJsonPrimitive()) continue;
                    extra.append(key.equals("dependants") ? ";before:" : key.equals("requiredMods") ? ";required-after:" : ";after:").append(id.getAsString());
                }
            }
            decl.dependencies = extra.toString();
        }
    }

    private static String str(JsonObject o, String key, String fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && !e.getAsString().isBlank() ? e.getAsString() : fallback;
    }

    /** Fields annotated @SidedProxy, wherever they are in the jar: the runtime injects them for the jar's mods. */
    private static void collectSidedProxies(ClassReader reader, LegacyJar jar) {
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            String className;

            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                className = name;
            }

            @Override
            public org.objectweb.asm.FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                return new org.objectweb.asm.FieldVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                        // FML 2.x's ModLoader-era mods (Minecraft 1.2.x) wrote the annotation as the default-package class SidedProxy of net.minecraft.src
                        if (descriptor.equals("Lcpw/mods/fml/common/SidedProxy;")
                                || descriptor.equals("Lnet/minecraftforge/fml/common/SidedProxy;")
                                || descriptor.equals("LSidedProxy;")
                                || descriptor.equals("Lnet/minecraft/src/SidedProxy;")) {
                            jar.sidedProxies.add(new String[] {className.replace('/', '.'), name});
                        }
                        return null;
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private static void collectApi(ClassReader reader, LegacyJar jar, String entryName) {
        String pkg = entryName.substring(0, entryName.length() - "/package-info.class".length()).replace('/', '.');
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!descriptor.equals("Lcpw/mods/fml/common/API;") && !descriptor.equals("Lnet/minecraftforge/fml/common/API;")) return null;
                String[] found = new String[4];
                found[3] = pkg;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        switch (name) {
                            case "provides" -> found[0] = String.valueOf(value);
                            case "apiVersion" -> found[1] = String.valueOf(value);
                            case "owner" -> found[2] = String.valueOf(value);
                            default -> { }
                        }
                    }

                    @Override
                    public void visitEnd() {
                        if (found[0] != null && !found[0].isBlank()) jar.apis.add(found);
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private static LegacyModDecl readModAnnotation(ClassReader reader) {
        LegacyModDecl[] result = new LegacyModDecl[1];
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            String className;

            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                className = name;
            }

            /** The main class carries {@code @SideOnly(Side.CLIENT)}: a client mod (JourneyMap) that must not be constructed on a dedicated server. */
            boolean sideClient;

            @Override
            public void visitEnd() {
                if (sideClient && result[0] != null) result[0].clientSideOnly = true;
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (descriptor.equals("Lcpw/mods/fml/relauncher/SideOnly;") || descriptor.equals("Lnet/minecraftforge/fml/relauncher/SideOnly;")) {
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitEnum(String name, String enumDescriptor, String value) {
                            if ("CLIENT".equals(value)) sideClient = true;
                        }
                    };
                }
                if (!descriptor.equals(MOD_1_7) && !descriptor.equals(MOD_1_12)) return null;
                LegacyModDecl decl = new LegacyModDecl();
                decl.mainClass = className;
                decl.clientSideOnly = sideClient;
                result[0] = decl;
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(String name, Object value) {
                        String s = String.valueOf(value);
                        switch (name) {
                            case "modid" -> decl.legacyId = s;
                            case "name" -> decl.name = s;
                            case "version" -> decl.version = s;
                            case "dependencies" -> decl.dependencies = s;
                            case "acceptedMinecraftVersions" -> decl.acceptedMinecraftVersions = s;
                            case "useMetadata" -> decl.overridesMetadata = !Boolean.TRUE.equals(value);
                            case "clientSideOnly" -> decl.clientSideOnly = Boolean.TRUE.equals(value);
                            case "serverSideOnly" -> decl.serverSideOnly = Boolean.TRUE.equals(value);
                            default -> { }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        LegacyModDecl decl = result[0];
        return decl == null || decl.legacyId == null ? null : decl;
    }

    /** Concatenates all UTF8 constant pool entries; good enough for substring evidence checks. */
    static String constantPoolText(ClassReader reader) {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < reader.getItemCount(); i++) {
            int offset = reader.getItem(i); // points just past the tag byte; 0 for the 2nd slot of long/double
            if (offset > 0 && reader.b[offset - 1] == 1 /* CONSTANT_Utf8 */) {
                int length = reader.readUnsignedShort(offset);
                // Modified UTF-8 only differs from UTF-8 for NUL and supplementary chars, irrelevant for names.
                sb.append(new String(reader.b, offset + 2, length, StandardCharsets.UTF_8)).append('\n');
            }
        }
        return sb.toString();
    }
}
