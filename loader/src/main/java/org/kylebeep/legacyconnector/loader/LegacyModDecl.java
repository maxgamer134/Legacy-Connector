package org.kylebeep.legacyconnector.loader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One {@code @Mod}-annotated class found in a legacy jar, merged with its mcmod.info entry (if any).
 */
public final class LegacyModDecl {
    /** The mod id exactly as the legacy mod declares it (may contain upper case, '|' and so on). */
    public String legacyId;
    /** Stable identity override for a legacy lane with an independent registry namespace. */
    public String modernIdOverride;
    /** Internal name of the {@code @Mod} class, before relocation (mod classes are never relocated). */
    public String mainClass;
    public String name;
    public String version;
    public String description = "";
    public final List<String> authors = new ArrayList<>();
    public String url;
    public String logoFile;
    public String credits;
    /** FML dependency string, e.g. {@code required-after:Forge@[10.13.4,);after:NotEnoughItems}. */
    public String dependencies = "";
    /** {@code @Mod(useMetadata = false)}: the annotation counts, whatever mcmod.info asks for. */
    public boolean overridesMetadata;
    public String acceptedMinecraftVersions;
    /** A ModLoader mod (1.4.x and earlier): the main class extends {@code BaseMod} and there is no {@code @Mod} annotation. */
    public boolean modLoader;
    /**
     * The {@code @Mod} of the jar this ModLoader mod sits beside, or null. The layer loaded only the {@code @Mod} of such a jar before and filed what the
     * ModLoader classes' static initialisers made under it: their content keeps that mod's names, so existing worlds keep their blocks and items.
     */
    public LegacyModDecl beside;
    /** Set by {@link SideBySidePlanner} when this copy of a library runs isolated next to another one: the FML id it loads as. */
    public String fmlIdOverride;
    /**
     * Set by {@link SideBySidePlanner} for the older copy of a mod that another LEGACY version also hosts in full: the registry namespace its blocks,
     * items and other content take at runtime (its unit id). Both copies registered the same names under one namespace before, and the second
     * registration of each name was dropped. The 1.7.10 family (1.2.5 to 1.7.10) has no model or blockstate files named after registry ids (the layer
     * generates them from what is registered), so such a copy's assets need no change; a 1.12.2 copy's files are moved
     * ({@link org.kylebeep.legacyconnector.loader.resource.UnitNamespaces1122}). {@link #modernId()} is not affected: the loader keeps the mod's own id
     * for ids and checks.
     */
    public String namespaceOverride;
    public boolean clientSideOnly;
    public boolean serverSideOnly;
    /** A coremod's mod container listed as a mod ({@code LegacyJar.containerMod}): {@link #mainClass} is the container class; no lifecycle runs. */
    public boolean containerOnly;

    /** The registry namespace of this mod's content at runtime. */
    public String contentNamespace() {
        if (beside != null) return beside.contentNamespace();
        return namespaceOverride != null ? namespaceOverride : modernId();
    }

    /**
     * NeoForge requires mod ids to match {@code [a-z][a-z0-9_]{1,63}}. Legacy ids like {@code BuildCraft|Core}
     * or {@code IC2} do not, so they are normalized; the runtime keeps a legacy -> modern table so
     * {@code Loader.isModLoaded("BuildCraft|Core")} keeps working.
     */
    public String modernId() {
        return modernIdOverride != null ? modernIdOverride : toModernId(legacyId);
    }

    /**
     * Modern ids that a modern mod of the pack also uses (declares, or names as a dependency: Bibliowoods' optional
     * {@code witchery} is Witchery: Resurrected, whose classes it then loads). The legacy mod gets another FML mod id so
     * {@code ModList.isLoaded} answers for the modern mod; its {@link #modernId()} stays the registry namespace.
     */
    private static volatile java.util.Map<String, String> fmlIds = java.util.Map.of();

    public static void setFmlIds(java.util.Map<String, String> modernToFml) {
        fmlIds = java.util.Map.copyOf(modernToFml);
    }

    public static java.util.Map<String, String> fmlIds() {
        return fmlIds;
    }

    /** The mod id FML knows this mod by (its modern id unless a modern mod uses that id). */
    public String fmlId() {
        return fmlIdOverride != null ? fmlIdOverride : toFmlId(modernId());
    }

    /**
     * The mod id a jar translated in place (the Forge 1.20.1 pipeline, 1.16.5-1.19.2 sources included) loads under: its own mods.toml id, which that
     * pipeline keeps (a reserved id such as {@code computercraft} included, unlike {@link #fmlId()}), or the id the side-by-side planner gave it.
     * The runtime posts the layer's events (Forge's registry events, model and texture events) to the containers of these ids.
     */
    /** The id the jar itself writes (its mods.toml / {@code @Mod} id, lower case), before any renaming; null when it has none. */
    public String ownId() {
        return legacyId == null || legacyId.isBlank() ? null : legacyId.toLowerCase(Locale.ROOT);
    }

    /** The id a reserved id ({@link #RESERVED}) loads as. */
    public static String reservedId(String id) {
        return id + "_legacy";
    }

    public String inPlaceId() {
        if (fmlIdOverride != null) return fmlIdOverride;
        return legacyId == null || legacyId.isBlank() ? fmlId() : legacyId.toLowerCase(Locale.ROOT);
    }

    public static String toFmlId(String modernId) {
        return fmlIds.getOrDefault(modernId, modernId);
    }

    /** Beta content always has its own namespace, independent of which other legacy versions are installed. */
    public static String betaModernId(String legacyId) {
        String id = toModernId(legacyId);
        if (id.length() <= 59) return "b173_" + id;
        // Keep long identities distinct even when the ordinary FML normalizer truncates them.
        String normalized = legacyId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "b173_" + id.substring(0, 50) + "_" + java.util.HexFormat.of().formatHex(digest, 0, 4);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    public static String toModernId(String legacyId) {
        StringBuilder sb = new StringBuilder();
        for (char c : legacyId.toLowerCase(Locale.ROOT).toCharArray()) {
            sb.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' ? c : '_');
        }
        if (sb.isEmpty() || !(sb.charAt(0) >= 'a' && sb.charAt(0) <= 'z')) sb.insert(0, "mod_");
        while (sb.length() < 2) sb.append('_');
        if (sb.length() > 64) sb.setLength(64);
        String id = sb.toString();
        return RESERVED.contains(id) ? id + "_legacy" : id;
    }

    /**
     * Ids of well-known modern mods that other modern mods probe with {@code ModList.isLoaded} and then call into
     * (Create's ComputerCraft integration needs CC: Tweaked's classes, its train map the modern JourneyMap API). A
     * legacy mod with the same id would make that
     * probe succeed and the integration crash, so such legacy mods get a distinct modern id. Keep this list short:
     * a renamed mod's namespace changes (computercraft_legacy:...). Must match {@code Ids.RESERVED} in the runtime.
     */
    public static final java.util.Set<String> RESERVED = java.util.Set.of("computercraft", "journeymap");

    /**
     * Entries are separated by {@code ;}; some mods wrote commas ({@code required-after:a, after:b}), which loaded on 1.12.2, so a comma
     * that starts another instruction separates too (a version range's comma, {@code @[14.23,)}, does not).
     */
    public static final java.util.regex.Pattern SEPARATOR =
            java.util.regex.Pattern.compile(";|,(?=\\s*(?:(?:client|server|required|after|before)-?)+\\s*:)");

    /** Legacy ids of mods this one must load after ({@code required-after}, {@code after}). */
    public List<Dependency> parsedDependencies() {
        List<Dependency> out = new ArrayList<>();
        if (dependencies == null || dependencies.isBlank()) return out;
        for (String part : SEPARATOR.split(dependencies)) {
            part = part.trim();
            int colon = part.indexOf(':');
            if (colon < 0) continue;
            String kind = part.substring(0, colon).trim();
            String target = part.substring(colon + 1).trim();
            String range = null;
            int at = target.indexOf('@');
            if (at >= 0) {
                range = target.substring(at + 1);
                target = target.substring(0, at);
            }
            if (target.equals("*")) continue;
            target = LibraryBridges.alias(target);
            boolean required = LegacyDependencies.says(kind, "required");
            String ordering = LegacyDependencies.says(kind, "before") ? "BEFORE" : LegacyDependencies.says(kind, "after") ? "AFTER" : "NONE";
            out.add(new Dependency(target, required, ordering, range));
        }
        return out;
    }

    public record Dependency(String legacyId, boolean required, String ordering, String versionRange) {
        /** Forge/FML/Minecraft themselves are provided by NeoForge + the shim. */
        public boolean isPlatform() {
            String id = legacyId.toLowerCase(Locale.ROOT);
            return id.equals("forge") || id.equals("fml") || id.equals("minecraft") || id.equals("mcp") || id.equals("forgemultipartapi");
        }
    }

    @Override
    public String toString() {
        return legacyId + " (" + mainClass + ")";
    }
}
