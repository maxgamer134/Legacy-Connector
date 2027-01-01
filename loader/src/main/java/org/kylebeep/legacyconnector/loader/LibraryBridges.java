package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Legacy libraries that were never updated, replaced by their modern equivalent instead of being loaded: when the
 * modern mod is installed, the legacy library jar is skipped and every reference to its API package is relocated
 * into the shim, where the API is re-implemented on top of the modern mod (like Connector Extras bridges Trinkets
 * to Curios). Without the modern mod, the legacy library is translated and loaded as usual.
 */
public final class LibraryBridges {
    /**
     * @param legacyModId  the legacy library mod this bridge replaces, or null when the API is only shaded into other mods
     * @param apiRoot      internal-name package root of the legacy API, re-implemented under the shim prefix
     * @param modernModId  modern mod the bridge needs, or null when it targets NeoForge itself (always active)
     * @param configKey    {@code bridges.<configKey>.enabled} in config/legacyconnector.properties switches the bridge off
     * @param host         the shim that re-implements the API ({@link LegacyVersion#V1_7_10} or {@link LegacyVersion#V1_12_2}), or null when every shim does or
     *                     the bridge offers no API. Mods of the other versions are not concerned: a jar of theirs is not replaced, their references stay
     *                     theirs and the bridged id does not count as loaded for them. Without it a 1.12.2 build of a library only the 1.7.10 shim has
     *                     was left out, and the mods that use it got classes that do nothing.
     * @param part         the shim has only some classes of the API: with the library's own jar installed the bridge stands down when a mod of the pack
     *                     needs others ({@link #withoutOutgrown})
     */
    public record Bridge(String legacyModId, String apiRoot, String modernModId, String configKey, LegacyVersion host, boolean part) {
        public Bridge(String legacyModId, String apiRoot, String modernModId, String configKey) {
            this(legacyModId, apiRoot, modernModId, configKey, null, false);
        }

        public Bridge(String legacyModId, String apiRoot, String modernModId, String configKey, LegacyVersion host) {
            this(legacyModId, apiRoot, modernModId, configKey, host, false);
        }

        /** Whether the bridge serves jars of this version. Forge 1.20.1 jars have no shim: the {@code host} says nothing about them. */
        public boolean serves(LegacyVersion version) {
            return host == null || version == null || version == LegacyVersion.V1_20_1 || version.family() == host;
        }

        /** The legacy mod id with the version family it counts as loaded for ({@code 1.7.10:Name}), the bare id when that is every one. */
        public String taggedId() {
            return host == null ? legacyModId : host.id() + ":" + legacyModId;
        }
    }

    public static final List<Bridge> KNOWN = java.util.stream.Stream.concat(java.util.stream.Stream.of(
            new Bridge("Baubles", "baubles/api/", "curios", "baubles"),
            // Mods also call Baubles' PlayerHandler / InventoryBaubles directly (Botania's Flight Tiara and Travel Belt).
            new Bridge("Baubles", "baubles/common/", "curios", "baubles"),
            // Waila tooltip providers are shown through Jade.
            new Bridge("Waila", "mcp/mobius/waila/", "jade", "waila"),
            // 1.12.2 The One Probe providers (mods register them through TOP's IMC callback, a direct call or blocks implementing
            // IProbeInfoAccessor) run on the server and are drawn as Jade tooltip lines. A TOP 1.12.2 jar itself is not loaded; a modern
            // (1.21.1) TOP is left alone, the legacy providers only reach Jade.
            new Bridge("theoneprobe", "mcjty/theoneprobe/", "jade", "theoneprobe1122", LegacyVersion.V1_12_2),
            // NEI recipe handlers and hidden items are shown through JEI.
            new Bridge("NotEnoughItems", "codechicken/nei/", "jei", "nei"),
            // The 1.12.2 jar has the mod id "nei": without this row it loaded beside JEI, with an item panel of its own.
            new Bridge("nei", "codechicken/nei/", "jei", "nei"),
            // JEI 4 (1.12.2) plugins run on the modern JEI: their categories, recipes, catalysts and click areas become modern ones (the 1.12.2 shim's
            // mezz.jei.api, runtime compat/jei/Jei1122Bridge). JEI's API packages share names with the modern JEI's, so the legacy ones are relocated.
            // A JEI 1.12.2 jar itself (mod id "jei") is not loaded.
            new Bridge("jei", "mezz/jei/", "jei", "jei1122", LegacyVersion.V1_12_2),
            // Native CraftTweaker hosts legacy add-on command callbacks under its Brigadier command tree.
            new Bridge("crafttweaker", "crafttweaker/mc1120/commands/CraftTweakerCommand", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/mc1120/commands/CTChatCommand", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/IAction", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/CraftTweakerAPI", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IIngredient", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IngredientStack", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/oredict/IOreDictEntry", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IItemStack", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/minecraft/CraftTweakerMC", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            // The types that the members above take and give: an add-on's call links only when every type in its signature is moved too.
            new Bridge("crafttweaker", "crafttweaker/api/item/IngredientOr", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IngredientItem", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IngredientAny", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IngredientAnyAdvanced", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IItemCondition", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/IItemTransformerNew", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/ItemStackUnknown", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/item/WeightedItemStack", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/liquid/ILiquidStack", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/liquid/ILiquidDefinition", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/oredict/IngredientOreDict", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/enchantments/IEnchantment", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/api/enchantments/IEnchantmentDefinition", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/mc1120/item/MCItemStack", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/mc1120/liquid/MCLiquidStack", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/mc1120/enchantments/MCEnchantment", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            new Bridge("crafttweaker", "crafttweaker/mc1120/enchantments/MCEnchantmentDefinition", "crafttweaker", "crafttweaker1122", LegacyVersion.V1_12_2),
            // Patchouli's API (1.12.2: books, multiblocks, custom components) runs on the modern Patchouli; books legacy mods ship as
            // resources are converted into its data/<mod>/patchouli_books format by the runtime.
            new Bridge("patchouli", "vazkii/patchouli/api/", "patchouli", "patchouli", LegacyVersion.V1_12_2),
            // NEI always came with CodeChickenLib, so NEI integrations use it too (DragonAPI's tooltip handlers: GuiDraw, Rectangle4i).
            // Without a legacy CodeChickenLib jar its API is synthesized with the bridged NEI; a real CodeChickenLib is loaded instead.
            new Bridge(null, "codechicken/lib/", "jei", "nei"),
            // CoFH's RF energy API (shaded by most 1.7.10 tech mods) is backed by NeoForge's Energy capability.
            new Bridge(null, "cofh/api/energy/", null, "cofhEnergy"),
            // The same for 1.12.2's Redstone Flux library (cofh.redstoneflux.api / .impl, a separate mod "redstoneflux" that Thermal Expansion,
            // Thermal Dynamics, Mekanism, ... need): re-implemented in the 1.12.2 shim, so the library jar itself is not loaded.
            new Bridge("redstoneflux", "cofh/redstoneflux/", null, "cofhEnergy", LegacyVersion.V1_12_2),
            // 1.12.2 coremods still call MixinBooter's public API when NeoForge supplies the mixin engine.
            new Bridge(null, "zone/rong/mixinbooter/", null, "mixinbooter"),
            // GTNH Mixins' API (IEarlyMixinLoader, ILateMixinLoader, the mixin/transformer catalogues): 90+ GTNH mods implement it. The library is an
            // engine mod (engine-mods.tsv) the layer never loads, so the API is kept in the 1.7.10 shim and the mods link and load without it.
            new Bridge(null, "com/gtnewhorizon/gtnhmixins/", null, "gtnhmixins"),
            // Interfaces and annotations that engine mods (Angelica, Hodgepodge) export for other mods to implement; the engine mods are never loaded.
            new Bridge(null, "com/gtnewhorizons/angelica/api/", null, "angelica"),
            new Bridge(null, "com/mitchej123/hodgepodge/textures/", null, "hodgepodge")),
            org.kylebeep.legacyconnector.loader.compat.CompatLibraryBridges.BRIDGES.stream()).toList();

    /** One row of {@code engine-mods.tsv}: a mod that only makes sense on its own engine (see {@link #engineMods()}). */
    public record EngineMod(String id, Set<String> versions, List<String> names, String replacement, String reason, List<ConfigCarry> carry) {
        public EngineMod(String id, Set<String> versions, List<String> names, String replacement, String reason) {
            this(id, versions, names, replacement, reason, List.of());
        }
    }

    /**
     * A config file of a skipped engine mod that its native replacement reads under another name ({@code engine-mods.tsv}, 6th column
     * {@code <native mod id>:<file>><file>}, paths relative to config/): Oculus keeps the shader pack choice in oculus.properties, Iris in iris.properties.
     */
    public record ConfigCarry(String nativeModId, String from, String to) {}

    /**
     * Mods that only make sense on their own engine or launcher (performance/bug-fix patches, ID extenders, mixin loaders, profilers, renderer
     * replacements). They are not translated; the report says why. Client-side conveniences (Inventory Tweaks, JourneyMap, Custom Main Menu, ...)
     * are loaded like any other legacy mod. Source of truth is the resource {@code legacyconnector/engine-mods.tsv}, which the compatibility
     * tooling (tools/compat/engine_mods.py) reads too, so the site and the game agree. Keys are lower-case legacy mod ids.
     */
    private static final java.util.Map<String, EngineMod> ENGINE_MODS = loadEngineMods();

    private static java.util.Map<String, EngineMod> loadEngineMods() {
        java.util.Map<String, EngineMod> out = new java.util.LinkedHashMap<>();
        try (java.io.InputStream in = LibraryBridges.class.getResourceAsStream("/legacyconnector/engine-mods.tsv")) {
            if (in == null) throw new IllegalStateException("engine-mods.tsv is missing from the loader");
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] c = line.split("\t", -1);
                if (c.length < 5) continue;
                String id = c[0].trim().toLowerCase(Locale.ROOT);
                List<String> names = c[2].isBlank() ? List.of() : List.of(c[2].split("\\|"));
                List<ConfigCarry> carry = new ArrayList<>();
                if (c.length > 5) {
                    for (String item : c[5].split(",")) {
                        item = item.trim();
                        int colon = item.indexOf(':'), arrow = item.indexOf('>');
                        if (colon <= 0 || arrow <= colon + 1 || arrow == item.length() - 1) continue;
                        carry.add(new ConfigCarry(item.substring(0, colon).trim().toLowerCase(Locale.ROOT), item.substring(colon + 1, arrow).trim(),
                                item.substring(arrow + 1).trim()));
                    }
                }
                out.put(id, new EngineMod(id, Set.of(c[1].trim().split(",")), names, c[3].trim(), c[4].trim(), List.copyOf(carry)));
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    /** The engine-only mods table (lower-case mod id to row). */
    public static java.util.Map<String, EngineMod> engineMods() {
        return ENGINE_MODS;
    }

    /** The row for a legacy mod id of a jar of the given Minecraft version ("1.7.10", "1.20.1", ...), or null. */
    /** The engine-mod entry whose id or one of whose names is {@code name} (case ignored), or null. */
    static EngineMod engineModNamed(String name) {
        String key = name.toLowerCase(Locale.ROOT).replace(" ", "");
        EngineMod m = ENGINE_MODS.get(key);
        if (m != null) return m;
        for (EngineMod e : ENGINE_MODS.values()) {
            for (String n : e.names()) if (n.toLowerCase(Locale.ROOT).replace(" ", "").equals(key)) return e;
        }
        return null;
    }

    static EngineMod engineMod(String legacyId, LegacyJar jar) {
        EngineMod m = ENGINE_MODS.get(legacyId.toLowerCase(Locale.ROOT));
        if (m == null) return null;
        if (jar.version != null && m.versions().contains(jar.version.id())) return m;
        return jar.sourceVersion != null && m.versions().contains(jar.sourceVersion.id()) ? m : null;
    }

    /** Legacy mod ids (lower case) the pack maker switched off with {@code mods.skip} in config/legacyconnector.properties. */
    private static volatile Set<String> userSkips = Set.of();
    /** Modern mod ids of the mods folder, kept for the 1.20.1 library jars that a native 1.21.1 build replaces ({@link NativeLibraries1201}); empty when 1.20.1 support is off. */
    private static volatile Set<String> installedModern = Set.of();

    /**
     * Forge 1.20.1 support is experimental but on by default (it does nothing unless a Forge 1.20.1 jar is installed):
     * {@code experimental.forge1201=false} (config) or {@code -Dlegacyconnector.forge1201=false} turns it off.
     */
    static boolean forge1201On(Path modsDir) {
        String prop = LoaderFlags.FORGE1201.get();
        if (prop != null && !prop.isBlank()) return Boolean.parseBoolean(prop.trim());
        return !"false".equalsIgnoreCase(readConfig(modsDir).getProperty("experimental.forge1201", "true").trim());
    }

    /** {@code experimental.forge1201.softlink} (default on): references to 1.21.1 symbols that do not exist become stand-ins that throw when executed. */
    static boolean forge1201SoftLinkOn(Path modsDir) {
        String prop = LoaderFlags.FORGE1201_SOFTLINK.get();
        if (prop != null && !prop.isBlank()) return Boolean.parseBoolean(prop.trim());
        return !"false".equalsIgnoreCase(readConfig(modsDir).getProperty("experimental.forge1201.softlink", "true").trim());
    }

    private static volatile Set<String> lastModern = Set.of();

    /** Modern mod ids of the mods folder seen by the last {@link #active} call, whatever the 1.20.1 setting. */
    public static Set<String> seenModernIds() {
        return lastModern;
    }

    /** Modern mod ids of the mods folder seen by the last {@link #active} call. */
    public static Set<String> installedModernIds() {
        return installedModern;
    }
    /** {@code mods.alias.<id> = <other id>}: a dependency on the first id is treated as one on the second (lower case keys). */
    private static volatile java.util.Map<String, String> userAliases = java.util.Map.of();

    /** Reads {@code mods.skip = id, id} and {@code mods.alias.<id> = <id>} (called when the config is read at startup). */
    static void applyUserConfig(Properties config) {
        Set<String> skips = new HashSet<>();
        for (String id : config.getProperty("mods.skip", "").split(",")) {
            if (!id.isBlank()) skips.add(id.trim().toLowerCase(Locale.ROOT));
        }
        java.util.Map<String, String> aliases = new java.util.HashMap<>();
        for (String key : config.stringPropertyNames()) {
            if (key.startsWith("mods.alias.") && key.length() > "mods.alias.".length() && !config.getProperty(key).isBlank()) {
                aliases.put(key.substring("mods.alias.".length()).trim().toLowerCase(Locale.ROOT), config.getProperty(key).trim());
            }
        }
        BackportMods.configure(config);
        BackportCopies.configure(config);
        userSkips = Set.copyOf(skips);
        userAliases = java.util.Map.copyOf(aliases);
    }

    /** Adds {@code mods.alias.<legacyId> = <nativeId>} unless the pack maker already chose another target for that id. */
    public static synchronized void addDefaultAlias(String legacyId, String nativeId) {
        java.util.Map<String, String> merged = new java.util.HashMap<>(userAliases);
        merged.putIfAbsent(legacyId.toLowerCase(Locale.ROOT), nativeId);
        userAliases = java.util.Map.copyOf(merged);
    }

    /** The id a dependency on {@code legacyId} is satisfied by, after the pack maker's {@code mods.alias.*} (the id itself when none). */
    public static String alias(String legacyId) {
        String other = userAliases.get(legacyId.toLowerCase(Locale.ROOT));
        if (other != null) return other;
        // Sinytra Connector's id on 1.20.1; its 1.21.1 build is "connector". Mods that need it say so in their mods.toml
        return legacyId.equalsIgnoreCase("connectormod") ? "connector" : legacyId;
    }

    /** The aliases as part of a translation's key (they are written into the translated dependency tables), empty without any. */
    static String aliasKey() {
        return userAliases.isEmpty() ? "" : "|aliases=" + new java.util.TreeMap<>(userAliases);
    }

    /** Lower-case ids of the engine-only mods that are never loaded: a dependency on one of them counts as satisfied. */
    public static Set<String> obsoleteIds() {
        return ENGINE_MODS.keySet();
    }

    /** Engine-mod jars a loading mod requires: hosted as plain libraries (see {@link #hostEngineLibraries}). */
    private static final Set<LegacyJar> HOSTED_ENGINE_LIBRARIES = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /**
     * An engine mod that a mod of the set declares as a required dependency ({@code required-after:...}) is hosted as a library: its classes,
     * API and {@code @Mod} load, so the dependent mod links and its calls into it run, while everything that patches the game stays off: its
     * coremod plugin and transformers, its mixin configs, its tweaker and its access transformer. Repeated until no new jar joins (a hosted
     * library's own required dependencies count). Returns the jars hosted this way, each noted and logged.
     */
    public static synchronized List<LegacyJar> hostEngineLibraries(List<LegacyJar> legacy) {
        HOSTED_ENGINE_LIBRARIES.clear();
        Set<String> wanted = new java.util.HashSet<>();
        List<LegacyJar> hosted = new ArrayList<>();
        boolean grew = true;
        while (grew) {
            grew = false;
            for (LegacyJar j : legacy) {
                if (obsoleteReason(j) != null) continue;
                for (LegacyModDecl m : j.mods) {
                    for (LegacyDependencies.Dep d : LegacyDependencies.parse(m.dependencies)) {
                        if (d.required()) wanted.add(d.id().toLowerCase(Locale.ROOT));
                    }
                }
            }
            for (LegacyJar j : legacy) {
                if (HOSTED_ENGINE_LIBRARIES.contains(j) || engineReason(j) == null || userSkipped(j)) continue;
                if (modIds(j).stream().noneMatch(id -> wanted.contains(id.toLowerCase(Locale.ROOT)))) continue;
                String shared = org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.sharedPackage(classPackages(j));
                if (shared != null) {
                    // its native build is installed: hosting the copy would put two modules exporting one package in the layer (the game does not
                    // start), and the dependent mod's calls reach the native build's classes of the same names; the dependency counts as satisfied
                    String note = "engine mod not hosted as a library although a mod requires it: a native mod of the mods folder holds its package "
                            + shared.replace('/', '.') + " (two modules cannot export one package); the dependent mod links against that native build";
                    if (!j.notes.contains(note)) j.notes.add(note);
                    continue;
                }
                List<String> off = new ArrayList<>();
                if (j.coreModClass != null && !j.coreModClass.isBlank()) off.add("coremod " + j.coreModClass);
                if (j.mixinConfigs != null && !j.mixinConfigs.isBlank()) off.add("mixins " + j.mixinConfigs);
                if (j.tweakClass != null && !j.tweakClass.isBlank()) off.add("tweaker " + j.tweakClass);
                if (j.accessTransformer != null && !j.accessTransformer.isBlank()) off.add("access transformer " + j.accessTransformer);
                j.coreModClass = null;
                j.coreModContainsMod = false;
                j.mixinConfigs = null;
                j.tweakClass = null;
                j.accessTransformer = null;
                String note = "engine mod hosted as a library because a mod requires it: its classes and API load, its game patches stay off"
                        + (off.isEmpty() ? "" : " (" + String.join(", ", off) + ")");
                j.notes.add(note);
                HOSTED_ENGINE_LIBRARIES.add(j);
                hosted.add(j);
                grew = true;
            }
        }
        return hosted;
    }

    /** The packages of the jar's classes (internal names); empty when it cannot be read. */
    static Set<String> classPackages(LegacyJar jar) {
        Set<String> out = new HashSet<>();
        if (jar.path == null || !Files.isRegularFile(jar.path)) return out;
        try (ZipFile zip = new ZipFile(jar.path.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                int at = n.lastIndexOf('/');
                if (n.endsWith(".class") && at > 0 && !n.startsWith("META-INF/")) out.add(n.substring(0, at));
            }
        } catch (IOException | RuntimeException ignored) {
            // unreadable: nothing to compare
        }
        return out;
    }

    private static boolean userSkipped(LegacyJar jar) {
        Set<String> skips = userSkips;
        return jar.hasMods() && !skips.isEmpty() && jar.mods.stream().allMatch(m -> skips.contains(m.legacyId.toLowerCase(Locale.ROOT)));
    }

    /**
     * The jar's mod ids: its {@code @Mod} ids, or for a coremod with no {@code @Mod} class the ids of its mcmod.info, which FML gave the
     * coremod's mod container (an engine mod built that way is on the list by that id).
     */
    private static List<String> modIds(LegacyJar jar) {
        if (jar.hasMods()) return jar.mods.stream().map(m -> m.legacyId).toList();
        // a ModLauncher service jar without mod metadata goes by its manifest id (MixinBootstrap, SerializationIsBad)
        if (!jar.transformationServices.isEmpty() && jar.serviceId != null) return List.of(jar.serviceId);
        if (jar.coreModClass != null && !jar.coreModClass.isBlank()) return jar.containerModIds;
        return List.of();
    }

    /** The engine-mod reason when every mod of the jar is on the engine list, else null. */
    private static String engineReason(LegacyJar jar) {
        String reason = null;
        for (String id : modIds(jar)) {
            EngineMod e = engineMod(id, jar);
            if (e == null) return null;
            reason = e.reason();
        }
        return reason;
    }

    /**
     * Why a legacy jar is obsolete on 1.21.1 (all its mods are on the engine list, or on the list of back-ports of what the game has now,
     * {@link BackportMods}) or switched off by the pack maker, or null.
     */
    public static String obsoleteReason(LegacyJar jar) {
        if (HOSTED_ENGINE_LIBRARIES.contains(jar)) return null;
        if (userSkipped(jar)) return "switched off with mods.skip in config/legacyconnector.properties";
        String engine = engineReason(jar);
        return engine != null ? engine : BackportMods.reason(jar);
    }

    /**
     * Copies the config files of the engine mods that are skipped to the name their installed native replacement reads (6th column of
     * engine-mods.tsv), so the pack's settings carry over (Oculus' shader pack choice to Iris). Only when the replacement is installed, the
     * old file exists and the new one does not: the player's own settings for the replacement are never overwritten. Returns one line per copy.
     */
    public static List<String> carryEngineConfigs(List<LegacyJar> legacy, Path configDir) {
        return carryEngineConfigs(legacy, configDir, lastModern);
    }

    static List<String> carryEngineConfigs(List<LegacyJar> legacy, Path configDir, Set<String> modern) {
        List<String> out = new ArrayList<>();
        Set<String> done = new java.util.HashSet<>();
        for (LegacyJar j : legacy) {
            if (HOSTED_ENGINE_LIBRARIES.contains(j) || userSkipped(j) || engineReason(j) == null) continue;
            for (String id : modIds(j)) {
                EngineMod e = engineMod(id, j);
                if (e == null) continue;
                for (ConfigCarry c : e.carry()) {
                    if (!modern.contains(c.nativeModId()) || !done.add(c.from() + ">" + c.to())) continue;
                    Path from = configDir.resolve(c.from()).normalize(), to = configDir.resolve(c.to()).normalize();
                    if (!from.startsWith(configDir.normalize()) || !to.startsWith(configDir.normalize())) continue;
                    if (!Files.isRegularFile(from) || Files.exists(to)) continue;
                    try {
                        if (to.getParent() != null) Files.createDirectories(to.getParent());
                        Files.copy(from, to);
                        out.add((e.names().isEmpty() ? e.id() : e.names().get(0)) + " is not loaded; its config/" + c.from() + " was copied to config/" + c.to()
                                + " for the installed " + c.nativeModId());
                    } catch (java.io.IOException ex) {
                        out.add("could not copy config/" + c.from() + " to config/" + c.to() + ": " + ex);
                    }
                }
            }
        }
        return out;
    }

    private LibraryBridges() {}

    /**
     * Bridges whose modern mod is present in {@code modsDir} (or forced with -Dlegacyconnector.bridges=baubles,...),
     * minus those switched off with {@code bridges.<name>.enabled = false} in config/legacyconnector.properties; the
     * legacy library of a disabled bridge is then translated and loaded as usual.
     */
    public static List<Bridge> active(Path modsDir) {
        Set<String> modern = modernModIds(modsDir);
        installedModern = forge1201On(modsDir) ? modern : Set.of();
        lastModern = modern;
        Properties config = readConfig(modsDir);
        applyUserConfig(config);
        String forced = LoaderFlags.BRIDGES.get("").toLowerCase(Locale.ROOT);
        List<Bridge> out = new ArrayList<>();
        // a real Baubles in a version folder (mods/1.12.2/, where jars that bundle Mixin must go) counts as well: otherwise the bridge
        // stood in for it without Curios and every player got an empty Baubles inventory in place of Baubles' own slots
        boolean realBaubles = hasJarNamed(modsDir, "baubles") || hasJarNamed(modsDir.resolve("1.7.10"), "baubles")
                || hasJarNamed(modsDir.resolve("1.12.2"), "baubles");
        // only a legacy CodeChickenLib counts: packs like ATM10 ship the modern one (CodeChickenLib-1.21.1-...), which legacy code cannot
        // use. A 1.12.2 one counts too (CodeChickenLib-1.12.2-3.2.3.358-universal.jar): without it, mods built on the real library
        // (a BakingVertexBuffer passed where a BufferBuilder is expected) linked against the synthesized stand-in and failed to verify
        boolean realCcl = realCodeChickenLib(modsDir);
        for (Bridge b : KNOWN) {
            if (!enabled(config, b)) continue;
            if ("codechicken/lib/".equals(b.apiRoot) && realCcl) continue;
            // Baubles API shaded into other mods (Extra Utilities) with neither Baubles nor Curios: the shim's own API still
            // gives mods an inventory instead of the shaded one's null.
            if ("baubles".equals(b.configKey) && !realBaubles && !modern.contains("curios")) {
                out.add(b);
                continue;
            }
            // CodeChickenLib's API is the layer's own stand-in whenever no real library is there (the check above), with or without JEI: legacy
            // mods that used it went looking for it through ChickenBones' DepLoader, which no longer downloads it, and died on a missing class
            if (b.modernModId == null || standsIn(b.modernModId, modern) || "codechicken/lib/".equals(b.apiRoot)
                    || b.legacyModId != null && forced.contains(b.legacyModId.toLowerCase(Locale.ROOT))) out.add(b);
        }
        return out;
    }

    /**
     * A real legacy CodeChickenLib is installed: in mods/ (named for a legacy version) or in a legacy version's folder, including the source versions hosted
     * as 1.12.2 (mods/1.11.2/, 1.10.2, 1.9.4, 1.8.9; CodeChickenLib-1.11.2 stood in for by the NEI bridge's synthesized API made BrandonsCore fail verification).
     */
    static boolean realCodeChickenLib(Path modsDir) {
        if (hasLegacyJarNamed(modsDir, "codechickenlib")) return true;
        for (String folder : List.of("1.7.10", "1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.8.9", "1.6.4", "1.5.2")) {
            // 1.6.4 / 1.5.2: CodeChickenCore's DepLoader downloaded CodeChickenLib into mods/<minecraft version>/
            if (hasJarNamed(modsDir.resolve(folder), "codechickenlib")) return true;
        }
        // by content, so a renamed jar counts: a legacy CodeChickenLib holds its mod class and has no NeoForge/Forge 1.13+ mod metadata
        if (!Files.isDirectory(modsDir)) return false;
        try (Stream<Path> top = Files.list(modsDir)) {
            for (Path entry : (Iterable<Path>) top::iterator) {
                if (Files.isDirectory(entry)) {
                    if (!entry.getFileName().toString().matches("1\\.\\d+(\\.\\d+)?")) continue;
                    try (Stream<Path> inner = Files.list(entry)) {
                        for (Path jar : (Iterable<Path>) inner::iterator) if (isLegacyCodeChickenLib(jar)) return true;
                    }
                } else if (isLegacyCodeChickenLib(entry)) {
                    return true;
                }
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    /** Whether the jar holds the whole legacy CodeChickenLib (by content, not by its name). */
    public static boolean isLegacyCodeChickenLib(Path jar) {
        if (!jar.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar") || !Files.isRegularFile(jar)) return false;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(jar.toFile())) {
            // The 1.7.10 builds that go on (CodeChickenCore 1.4 and later) hold the whole library beside their coremod. Taken for a jar without it, the library's
            // classes the layer has were replaced and the others were not: the coremod plugin failed on ConfigTag.removeTag. A library copy without its owner
            // (shaded into another mod, often a part of it) does not count.
            boolean owner = zip.getEntry("codechicken/lib/CodeChickenLib.class") != null
                    || zip.getEntry("codechicken/core/launch/CodeChickenCorePlugin.class") != null && zip.getEntry("codechicken/lib/render/CCRenderState.class") != null
                            && zip.getEntry("codechicken/lib/config/ConfigFile.class") != null && zip.getEntry("codechicken/lib/vec/Vector3.class") != null;
            return owner && zip.getEntry("META-INF/neoforge.mods.toml") == null && zip.getEntry("META-INF/mods.toml") == null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** True if a jar in the mods folder starts with {@code prefix} and names a legacy Minecraft version (case-insensitive). */
    private static boolean hasLegacyJarNamed(Path modsDir, String prefix) {
        if (!Files.isDirectory(modsDir)) return false;
        try (Stream<Path> files = Files.list(modsDir)) {
            return files.map(f -> f.getFileName().toString().toLowerCase(Locale.ROOT))
                    .anyMatch(n -> n.startsWith(prefix) && (n.contains("1.7.10") || n.contains("1.12.2") || n.contains("1.11.2") || n.contains("1.10.2") || n.contains("1.9.4") || n.contains("1.8.9") || n.contains("1.6.4")
                            || n.contains("1.5.2") || n.contains("1.4.7")) && n.endsWith(".jar"));
        } catch (IOException e) {
            return false;
        }
    }

    /** True if a jar in the mods folder has a file name starting with {@code prefix} (case-insensitive). */
    private static boolean hasJarNamed(Path modsDir, String prefix) {
        if (!Files.isDirectory(modsDir)) return false;
        try (Stream<Path> files = Files.list(modsDir)) {
            return files.anyMatch(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(prefix)
                    && f.toString().endsWith(".jar"));
        } catch (IOException e) {
            return false;
        }
    }

    public static Properties readConfig(Path modsDir) {
        Properties p = new Properties();
        Path file = modsDir.resolveSibling("config").resolve("legacyconnector.properties");
        if (Files.isRegularFile(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException | RuntimeException ignored) {
                // unreadable config: every bridge stays enabled
            }
        }
        return p;
    }

    /** Whether the pack's config switched off a bridge that would replace this jar's mod: the pack wants the legacy jar itself to run. */
    static boolean switchedOff(LegacyJar jar, Properties config) {
        for (Bridge b : KNOWN) {
            if (b.legacyModId == null || !b.serves(jar.version) || enabled(config, b)) continue;
            for (LegacyModDecl m : jar.mods) if (b.legacyModId.equalsIgnoreCase(m.legacyId)) return true;
        }
        return false;
    }

    /**
     * Whether the mod a bridge needs is there. EMI alone does for JEI as well: the layer shows NEI's and JEI 4's recipes on either viewer
     * (runtime {@code compat/emi}).
     */
    static boolean standsIn(String modernModId, Set<String> installed) {
        return installed.contains(modernModId) || "jei".equals(modernModId) && installed.contains("emi");
    }

    private static boolean enabled(Properties config, Bridge b) {
        return !"false".equalsIgnoreCase(config.getProperty("bridges." + b.configKey + ".enabled", "true").trim());
    }

    /**
     * The ids of the native mods in the folder. Only {@code [[mods]]} tables count: a dependency table (often an optional one) names a mod that may
     * not be installed at all, and counting it switched on the bridge to it (a legacy mod was told CraftTweaker is loaded and failed on its classes).
     */
    static Set<String> modernModIds(Path modsDir) {
        Set<String> ids = new HashSet<>();
        java.util.Map<String, Path> jarById = new java.util.HashMap<>();
        java.util.List<Path> nativeJars = new java.util.ArrayList<>();
        java.util.List<Path> libraryJars = new java.util.ArrayList<>();
        java.util.List<Path> plainJars = new java.util.ArrayList<>();
        Set<Path> carried = new HashSet<>();
        if (!Files.isDirectory(modsDir)) return ids;
        try (Stream<Path> files = Files.list(modsDir)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".jar")).toList()) {
                try (ZipFile zip = new ZipFile(p.toFile())) {
                    ZipEntry e = zip.getEntry("META-INF/neoforge.mods.toml");
                    if (LegacyApiProviders.keptOut(p)) continue;
                    if (e == null) {
                        // a native library jar without metadata of its own (Kotlin for Forge 5: its mod and language loader are nested jars)
                        if (zip.getEntry("META-INF/mods.toml") == null) {
                            plainJars.add(p);
                            nestedModIds(zip, ids);
                            // a NeoForge language provider that is a plain library jar (Scalable Cats Force: the Scala library itself): no mod ids, but
                            // translated code links against its classes, and a frame merging two of them (Some and None$) needs their chain
                            if (zip.getEntry(Forge1201Holdbacks.LANGUAGE_SERVICE) != null) libraryJars.add(p);
                        }
                        continue;
                    }
                    // the jar with the mod's classes and assets, where this one only wraps it
                    Path real = CarriedMods.real(p, CarriedMods.store(modsDir));
                    nativeJars.add(real);
                    if (!real.equals(p)) {
                        carried.add(real);
                        try (ZipFile inner = new ZipFile(real.toFile())) {
                            nestedModIds(inner, ids);
                        }
                    }
                    try (InputStream in = zip.getInputStream(e)) {
                        for (String id : StandIns.declaredModIds(new String(in.readAllBytes(), StandardCharsets.UTF_8))) {
                            ids.add(id);
                            jarById.putIfAbsent(id, real);
                        }
                    }
                    nestedModIds(zip, ids);
                } catch (IOException | RuntimeException ignored) {
                    // not a readable jar; FML reports it
                }
            }
        } catch (IOException ignored) {
            // no mods folder access
        }
        CarriedMods.prune(CarriedMods.store(modsDir), carried);
        java.util.List<Path> classJars = new java.util.ArrayList<>(nativeJars);
        classJars.addAll(libraryJars);
        org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.setJars(classJars);
        org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.setPlainJars(plainJars);
        nativeJarById = java.util.Map.copyOf(jarById);
        NATIVE_ASSETS.clear();
        return ids;
    }

    /** The top-level native jar declaring each modern mod id, or the one it wraps ({@link CarriedMods}) (a mod nested in another jar's {@code META-INF/jarjar/} is not listed). */
    private static volatile java.util.Map<String, Path> nativeJarById = java.util.Map.of();
    private static final java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<Set<String>>> NATIVE_ASSETS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The {@code assets/<id>/} entry names of the top-level native jar that declares mod {@code id}, or null when no such jar is known (a nested mod)
     * or it cannot be read. A side-by-side 1.20.1 copy keeps the asset files its native build lacks (addons' models parent them).
     */
    public static Set<String> nativeAssetPaths(String id) {
        Path jar = nativeJarById.get(id);
        if (jar == null) return null;
        return NATIVE_ASSETS.computeIfAbsent(id, k -> {
            String prefix = "assets/" + k + "/";
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                Set<String> out = new HashSet<>();
                zip.stream().map(ZipEntry::getName).filter(n -> n.startsWith(prefix) && !n.endsWith("/")).forEach(out::add);
                return java.util.Optional.of(Set.copyOf(out));
            } catch (IOException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    /** The answer to a recorded {@code native-assets} question: a digest of the native jar's asset paths for that id ("-" when unknown). */
    public static String nativeAssetsAnswer(String id) {
        Set<String> paths = nativeAssetPaths(id);
        if (paths == null) return "-";
        java.util.List<String> sorted = new java.util.ArrayList<>(paths);
        java.util.Collections.sort(sorted);
        return org.kylebeep.legacyconnector.loader.transform.TranslationDeps.digest(String.join("\n", sorted)) + "/" + sorted.size();
    }

    /** The mods a native jar carries inside: FML loads them too. The same jars {@link org.kylebeep.legacyconnector.loader.transform.NativeClasses1201} reads classes of. */
    private static void nestedModIds(ZipFile zip, Set<String> ids) throws IOException {
        for (ZipEntry nested : zip.stream().filter(n -> org.kylebeep.legacyconnector.loader.transform.NativeClasses1201.nestedJar(zip, n.getName())).toList()) {
            try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(zip.getInputStream(nested))) {
                for (ZipEntry n; (n = in.getNextEntry()) != null;) {
                    if (!n.getName().equals("META-INF/neoforge.mods.toml")) continue;
                    ids.addAll(StandIns.declaredModIds(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
                    break;
                }
            }
        }
    }

    /** True if this legacy jar is the library a bridge replaces (it declares the bridged mod id). */
    public static Bridge replacing(LegacyJar jar, List<Bridge> active) {
        Bridge lib = NativeLibraries1201.replacing(jar, installedModern);
        if (lib != null) return lib;
        return bridgedBy(jar, active);
    }

    /**
     * The API packages that stay the library's own for the jars of a source version, although a bridge offers that API: a ModLoader build of the
     * library ({@code mod_<id>}, Minecraft 1.0 to 1.3.2) is loaded. No bridge replaces such a build (it has another id, and the API the shim
     * re-implements is a later one of other classes and signatures), so its classes and the mods written for it keep linking to each other. Before,
     * the classes the shim has a namesake of were dropped from the jar and the rest of its code called the later API. Jars of every other version
     * link to the bridge as before. {@code loading}: the jars that are loaded (not replaced, not skipped).
     */
    public static java.util.Map<LegacyVersion, List<String>> hostedRoots(List<LegacyJar> loading, List<Bridge> active) {
        java.util.Map<LegacyVersion, List<String>> out = new java.util.TreeMap<>();
        for (LegacyJar jar : loading) {
            if (jar.sourceVersion == null || !jar.sourceVersion.isNotchSource()) continue;
            for (LegacyModDecl m : jar.mods) {
                List<String> roots = active.stream().filter(b -> b.legacyModId != null && ("mod_" + b.legacyModId).equalsIgnoreCase(m.legacyId)).map(Bridge::apiRoot).toList();
                // a mod that only shares the name: it has none of the API
                if (roots.isEmpty() || classPackages(jar).stream().noneMatch(p -> roots.stream().anyMatch((p + "/")::startsWith))) continue;
                List<String> kept = out.computeIfAbsent(jar.sourceVersion, v -> new ArrayList<>());
                for (String root : roots) if (!kept.contains(root)) kept.add(root);
                String note = m.legacyId + " keeps its own API: the bridge to the modern mod re-implements a later one, so Minecraft " + jar.sourceVersion.id()
                        + " mods link to this jar and nothing of theirs reaches the modern mod";
                if (!jar.notes.contains(note)) jar.notes.add(note);
            }
        }
        return out;
    }

    /**
     * The packages of a jar that move with a clash of a hosted library ({@link #hostedRoots}) and its modern successor: every one below the top folder
     * of the API when the modern jars define one of them. Moving only the shared ones took the library apart: an API class that works out the name of
     * another of its classes from its own package (the item lookup by name) no longer found it.
     */
    static Set<String> movedWhole(Set<String> packages, List<String> roots, Set<String> modern) {
        Set<String> out = new HashSet<>();
        for (String root : roots) {
            String top = root.substring(0, root.indexOf('/') + 1);
            Set<String> below = packages.stream().filter(p -> (p + "/").startsWith(top)).collect(java.util.stream.Collectors.toSet());
            if (below.stream().anyMatch(modern::contains)) out.addAll(below);
        }
        return out;
    }

    /** The active bridge (an outdated library mapped onto its modern equivalent: JEI, Patchouli, Curios...) that replaces this jar, if any. */
    public static Bridge bridgedBy(LegacyJar jar, List<Bridge> active) {
        for (Bridge b : active) {
            if (b.legacyModId == null || !b.serves(jar.version)) continue;
            // a coremod's container (FML, from Minecraft 1.3 on) could still have the id its ModLoader build had: mod_NotEnoughItems in 1.3.2
            boolean named = jar.mods.isEmpty() ? jar.containerModIds.stream().anyMatch(id -> id.equalsIgnoreCase(b.legacyModId) || id.equalsIgnoreCase("mod_" + b.legacyModId))
                    : jar.mods.stream().anyMatch(m -> m.legacyId.equalsIgnoreCase(b.legacyModId));
            if (named && holdsApi(jar, b)) return b;
        }
        return null;
    }

    /**
     * Whether the jar is the library the bridge re-implements and not an earlier one that had the same id with another API (a script mod whose 1.11.2 build
     * has the id of the 1.12.2 one and none of its packages): it has classes below the API's top folder. A jar without readable classes goes by its id,
     * as does a bridge that offers no API and a Forge 1.20.1 jar.
     */
    private static boolean holdsApi(LegacyJar jar, Bridge b) {
        if (b.host == null || jar.version == LegacyVersion.V1_20_1) return true;
        Set<String> packages = classPackages(jar);
        String top = b.apiRoot.substring(0, b.apiRoot.indexOf('/') + 1);
        return packages.isEmpty() || packages.stream().anyMatch(p -> (p + "/").startsWith(top));
    }

    /**
     * The bridges without those that offer only a part of an API ({@link Bridge#part}) when the library's own jar is installed and a mod that requires it uses
     * classes the shim lacks: that jar then serves its add-ons itself, as it does for a native mod no bridge exists for ({@link NativeSuccessorApis1122}).
     * Also without the bridges that count only beside the library's own jar ({@code CompatLibraryBridges.ONLY_INSTALLED}) when no jar of the set is that library.
     *
     * @param shim whether the shim of the bridge's host has a class (internal name without the shim prefix)
     */
    static List<Bridge> withoutOutgrown(List<LegacyJar> legacy, List<Bridge> active, java.util.function.BiPredicate<LegacyVersion, String> shim) {
        List<Bridge> out = new ArrayList<>(active);
        out.removeIf(b -> b.legacyModId != null && org.kylebeep.legacyconnector.loader.compat.CompatLibraryBridges.ONLY_WHEN_ASKED.contains(b.legacyModId)
                && legacy.stream().noneMatch(j -> requires(j, b.legacyModId) || j.mods.stream().anyMatch(m -> m.legacyId.equalsIgnoreCase(b.legacyModId))
                        || j.containerModIds.stream().anyMatch(b.legacyModId::equalsIgnoreCase)));
        out.removeIf(b -> org.kylebeep.legacyconnector.loader.compat.CompatLibraryBridges.ONLY_INSTALLED.contains(b.configKey)
                && legacy.stream().noneMatch(j -> bridgedBy(j, List.of(b)) != null));
        for (Bridge b : active) {
            if (!b.part || legacy.stream().noneMatch(j -> bridgedBy(j, List.of(b)) != null)) continue;
            for (LegacyJar j : legacy) {
                if (j.path == null || !b.serves(j.version) || bridgedBy(j, List.of(b)) != null || !requires(j, b.legacyModId)) continue;
                Set<String> missing = MissingLegacyApi.named(j.existing(), b.legacyModId.toLowerCase(Locale.ROOT));
                missing.removeIf(c -> shim.test(b.host, c));
                if (missing.isEmpty()) continue;
                j.notes.add("uses " + missing.size() + " classes of " + b.legacyModId + " that its bridge to the modern mod does not have (such as "
                        + missing.iterator().next().replace('/', '.') + "): the bridge is off and the installed " + b.legacyModId + " jar serves its add-ons itself");
                out.remove(b);
                break;
            }
        }
        return out;
    }

    private static boolean requires(LegacyJar jar, String id) {
        return jar.mods.stream().flatMap(m -> LegacyDependencies.parse(m.dependencies).stream()).anyMatch(d -> d.required() && d.id().equalsIgnoreCase(id));
    }
}
