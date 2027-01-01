package org.kylebeep.legacyconnector.loader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything the inspector learned about a jar that looks like a legacy Forge mod.
 */
public final class LegacyJar {
    /** Where the jar was found; a coremod that moves it (CodeChickenCore's dependency loader) is followed by {@link #existing()}. */
    public volatile Path path;
    public LegacyVersion version;
    /** Why {@link #version} was chosen; shown in the compatibility report. */
    public String versionEvidence = "";
    /**
     * Set when the jar names Minecraft by obfuscated names that fit none of the supported versions (1.4.7, 1.5.2, 1.6.4): it was built for another release
     * (1.6.2/1.6.3, ...), whose names the layer has no table for. The jar is then not loaded (its calls would link to the wrong members); the text is the reason shown in the report.
     */
    public String otherVersionReason;
    /**
     * Minecraft 1.2.5 jars hosted through the 1.4.7 chain (on by default, {@code versions.minecraft125=false} or {@code -Dlegacyconnector.mc125=false} turns it off): {@link #version} is 1.4.7, this is
     * {@link LegacyVersion#V1_2_5} and {@link #notchSide} the 1.2.5 obfuscation the jar uses ('c' client, 's' server). Null otherwise.
     */
    public LegacyVersion sourceVersion;
    /**
     * A release between two versions the layer hosts that has a stage of its own in front of 1.20.1 ("1.19.3", "1.19.4"; {@code transform.ForwardStage});
     * {@link #sourceVersion} is {@link LegacyVersion#V1_19_2} for it, whose data and runtime handling it shares. A release of 1.20.2 to 1.20.6
     * ({@link Mc120xJars}) has no {@link #sourceVersion}: its data and runtime handling are 1.20.1's. Null otherwise.
     */
    public String release;

    /** The Minecraft release the jar was made for, as its version folder names it. */
    public String madeFor() {
        return Mc120xJars.isRelease(release) ? release : (sourceVersion != null ? sourceVersion : version).id();
    }
    /** The release next to {@link #version} whose obfuscation the jar uses ("1.4.5", "1.5.1"; {@code transform.NeighbourNames}), or null. */
    public String neighbour;
    /** Declared minimum source release for versions sharing one shim generation (e.g. 1.18.0/1.18.1/1.18.2). */
    public String sourceVersionDetail;
    /** A Fabric mod translated for Sinytra Connector: it was written for the plain game, without Forge's changes to it. */
    public boolean fabric;
    public char notchSide = 'c';
    public final List<LegacyModDecl> mods = new ArrayList<>();
    /** ModLauncher transformation service classes of a 1.20.1 service jar without mod metadata ({@code transform.LegacyServices1201}); run by the runtime. */
    public final List<String> transformationServices = new ArrayList<>();
    /**
     * The id of a service jar without mod metadata (its manifest's {@code Automatic-Module-Name}, else {@code Implementation-Title}, lower case),
     * so that the engine list can name it (MixinBootstrap, SerializationIsBad); null for other jars.
     */
    public String serviceId;
    /** Value of the FMLCorePlugin manifest attribute, if the jar ships a coremod. */
    public String coreModClass;
    public boolean coreModContainsMod;
    /**
     * Mod ids of mcmod.info for a jar with a coremod plugin and no {@code @Mod} class: FML 1.6.4 registered the plugin's mod container (NEI's
     * {@code NEIModContainer}) as the mod, so other mods depend on that id and a library bridge replaces it by it.
     */
    public final List<String> containerModIds = new ArrayList<>();
    /**
     * A jar without {@code @Mod} whose coremod plugin names a {@code DummyModContainer} with a constant mod id ({@link CoreModContainers}): FML
     * 1.7.10 listed that container as a mod (Player API's {@code PlayerAPIContainer}). The translated jar lists it as a mod too, with an entrypoint
     * that does nothing (the plugin runs its container), so the jar is a mod file whose mixin configs NeoForge registers. Null otherwise, and
     * when a real {@code @Mod} or a modern mod of the pack has the id.
     */
    public LegacyModDecl containerMod;
    public String tweakClass;
    /** The manifest's {@code TweakOrder}, 0 without one. */
    public int tweakOrder;
    public String mixinConfigs;
    /** Resource names of the mixin configs of the translated jar that NeoForge should register ({@code [[mixins]]}); set by the transformer. */
    public final List<String> mixinConfigResources = new ArrayList<>();
    /** Handlers of the jar's mixins on Minecraft's own classes, found before its translation ({@code VanillaMixinHooks}). */
    public List<org.kylebeep.legacyconnector.loader.transform.VanillaMixinHooks.Row> mixinHooks = List.of();
    /** The mixin configs (file names) that apply as they are listed: registered under no condition, and without a config plugin that decides. */
    public final java.util.Set<String> mixinConfigsAlways = new java.util.HashSet<>();
    /** Files another jar of the set gives this one (a mixin-only jar's configs, see {@code MixinOnlyJars}); read as if the jar held them. */
    public final java.util.Map<String, byte[]> adoptedResources = new java.util.TreeMap<>();
    public String accessTransformer;
    public final List<String> notes = new ArrayList<>();
    /**
     * Class names (internal, without .class) this jar must not contribute because another jar of the set owns them (Minecraft 1.2.5 repacks such as LogisticsPipes' BuildCraft copy,
     * see {@code Mc125Builds}); removed before translation and part of the translation cache key.
     */
    public final java.util.Set<String> droppedClasses = new java.util.TreeSet<>();
    /**
     * {provides, apiVersion, owner, package} of every package-info {@code @API} in the jar (BuildCraft's "BuildCraftAPI|transport",
     * ...): FML counted these as mods for {@code @Optional} and for dependency checks.
     */
    public final List<String[]> apis = new ArrayList<>();
    /** {class, field} of every @SidedProxy field in the jar. */
    public final List<String[]> sidedProxies = new ArrayList<>();

    /** For a mod distributed as a folder in mods/ ({@link DirectoryMods}): the folder; {@link #path} is the jar packed from it. */
    public volatile Path sourceDir;

    /** For a mod unpacked from a bundle archive (a zip that only holds mod archives): the file name of the bundle, null otherwise. */
    public volatile String bundledIn;

    public LegacyJar(Path path) {
        this.path = path;
    }

    public String fileName() {
        return path.getFileName().toString();
    }

    /**
     * The LaunchWrapper tweaker the manifest of a 1.7.10 mod names, when it is the mod's own: FML ran it before the first class was loaded, and it registers
     * class transformers like a coremod plugin. Null for none, and for the tweakers of Mixin, FML and LiteLoader, whose work the layer does itself.
     */
    public String ownTweaker() {
        if (version != LegacyVersion.V1_7_10 || tweakClass == null || tweakClass.isBlank()) return null;
        String name = tweakClass.trim();
        for (String theirs : new String[] {"org.spongepowered.", "cpw.mods.fml.", "com.mumfrey.liteloader."}) if (name.startsWith(theirs)) return null;
        return name;
    }

    /** Whether code of the jar runs before the translation and may change classes: a coremod plugin or a tweaker of its own. */
    public boolean changesClasses() {
        return coreModClass != null && !coreModClass.isBlank() || ownTweaker() != null;
    }

    /**
     * The jar's current location. Legacy coremods run while mods are being translated, and some move library jars
     * (CodeChickenCore's DepLoader files ForgeMultipart, Baubles ... under mods/<minecraft version>/ as 1.7.10 did),
     * so a jar that is gone from where it was found is looked for in the version folders next to it.
     */
    public Path existing() {
        Path p = path;
        if (Files.exists(p)) return p;
        Path dir = p.getParent();
        if (dir == null) return p;
        String name = p.getFileName().toString();
        List<Path> candidates = new ArrayList<>();
        for (String v : new String[] {"1.4.7", "1.5.2", "1.6.4", "1.7.10", "1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.8.9", "1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1", "b1.7.3"}) candidates.add(dir.resolve(v).resolve(name));
        if (dir.getParent() != null) candidates.add(dir.getParent().resolve(name));
        for (Path c : candidates) {
            if (Files.exists(c)) {
                path = c;
                return c;
            }
        }
        return p;
    }

    /** A jar with no {@code @Mod} class has nothing the shim can bootstrap. */
    public boolean hasMods() {
        return !mods.isEmpty();
    }

    /** The mods the jar lists: its {@code @Mod}s, or its coremod's mod container ({@link #containerMod}) when it has none. */
    public List<LegacyModDecl> listedMods() {
        return mods.isEmpty() && containerMod != null ? List.of(containerMod) : mods;
    }
}
