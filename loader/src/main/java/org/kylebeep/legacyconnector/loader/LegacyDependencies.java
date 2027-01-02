package org.kylebeep.legacyconnector.loader;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.neoforged.fml.ModLoadingIssue;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

/**
 * The dependencies a legacy mod declares ({@code @Mod(dependencies = "...")}, or the lists of its mcmod.info), checked against what the pack
 * has. FML refused to start when a {@code required-*} mod was absent; here such a mod is not run and the report says which mod is missing,
 * instead of the mod dying in preInit on a {@code NoClassDefFoundError} of the absent library.
 */
public final class LegacyDependencies {
    private LegacyDependencies() {}

    /** Whether an instruction holds the word; FML 1.12.2 took them in any order ({@code after-required}, {@code required-after-client}). */
    static boolean says(String kind, String word) {
        for (String w : kind.split("-")) if (w.trim().equalsIgnoreCase(word)) return true;
        return false;
    }

    /** One entry of a dependency string: {@code kind} is {@code required-after}, {@code required-before}, {@code after}, ...; {@code range} may be empty. */
    public record Dep(String kind, String id, String range) {
        /** {@code required-after}, {@code required-before}, {@code required-client}, {@code required-server}, {@code required}. */
        public boolean required() {
            return says(kind, "required");
        }

        /** An entry for the other side only ({@code required-client} on a dedicated server), which FML passed over. */
        boolean otherSide(boolean client) {
            return says(kind, client ? "server" : "client");
        }
    }

    /** A required dependency that is not there ({@code fatal}), or that is older than asked (a warning only). */
    public record Problem(LegacyModDecl mod, Dep dep, String message, boolean fatal) {
        /** The modern mod that stands in for the missing dependency on 1.21.1 (Curios for Baubles, ...), or null. */
        public String modernMod() {
            for (LibraryBridges.Bridge b : LibraryBridges.KNOWN) {
                if (b.legacyModId() != null && b.legacyModId().equalsIgnoreCase(dep.id()) && b.modernModId() != null) return b.modernModId();
            }
            return null;
        }
    }

    /** Ids that are always there: the loader itself, not mods. */
    private static final Set<String> BUILTIN = Set.of("forge", "fml", "minecraft", "minecraftforge", "neoforge", "java", "mcp", "*");

    /** Parses {@code required-after:forge@[14.23.5.2768,);required-after:cofhcore@[4.6.0,4.7.0);after:jei}; malformed pieces are skipped. */
    public static List<Dep> parse(String dependencies) {
        List<Dep> out = new ArrayList<>();
        if (dependencies == null) return out;
        for (String part : splitTop(dependencies)) {
            part = part.trim();
            int colon = part.indexOf(':');
            if (colon <= 0) continue;
            String kind = part.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String target = part.substring(colon + 1).trim();
            String range = "";
            int at = target.indexOf('@');
            if (at >= 0) {
                range = target.substring(at + 1).trim();
                target = target.substring(0, at).trim();
            }
            if (target.isEmpty() || !(says(kind, "after") || says(kind, "before") || says(kind, "required"))) continue;
            out.add(new Dep(kind, target, range));
        }
        return out;
    }

    /** A comma that starts another instruction ({@code required-after:a, after:b}, which loaded on 1.12.2), as {@link LegacyModDecl#SEPARATOR}. */
    private static final java.util.regex.Pattern NEXT_INSTRUCTION =
            java.util.regex.Pattern.compile("\\s*(?:(?:client|server|required|after|before)-?)+\\s*:");

    /** Splits at ';' outside brackets, and at a comma that starts another instruction. */
    private static List<String> splitTop(String s) {
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '[' || c == '(') depth++;
            else if ((c == ']' || c == ')') && depth > 0) depth--;
            else if (depth == 0 && (c == ';' || c == ',' && NEXT_INSTRUCTION.matcher(s).region(i + 1, s.length()).lookingAt())) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        out.add(s.substring(start));
        return out;
    }

    /**
     * Every required dependency of the mods of {@code jars} that is absent (fatal), or older than the range asks (a warning).
     *
     * @param present lower-case ids of everything that counts as installed: legacy mods and APIs, bridged libraries whose modern mod is there,
     *                the modern mods of the pack, the obsolete (not loaded, satisfied) ones
     * @param active  the bridges in use; a dependency on a bridged library whose modern mod is missing says which one to install
     * @param client  true on the client: {@code required-client} counts and {@code required-server} does not (and the other way round)
     */
    public static List<Problem> check(List<LegacyJar> jars, Set<String> present, List<LibraryBridges.Bridge> active, boolean client) {
        Map<String, String> versions = new LinkedHashMap<>();
        // per legacy version: a mod id two versions share (EnderCore 1.7.10 and 1.12.2) is checked against the copy of the dependent's own version
        for (LegacyJar j : jars) for (LegacyModDecl m : j.mods) {
            versions.putIfAbsent(family(j) + ":" + m.legacyId.toLowerCase(Locale.ROOT), m.version);
            versions.putIfAbsent(m.legacyId.toLowerCase(Locale.ROOT), m.version);
        }
        List<Problem> out = new ArrayList<>();
        for (LegacyJar jar : jars) {
            for (LegacyModDecl mod : jar.mods) {
                for (Dep dep : parse(mod.dependencies)) {
                    if (!dep.required()) continue;
                    if (dep.otherSide(client)) continue;
                    String id = dep.id().toLowerCase(Locale.ROOT);
                    if (BUILTIN.contains(id) || present.contains(id) || present.contains(LibraryBridges.alias(dep.id()).toLowerCase(Locale.ROOT))) {
                        // only a copy of the dependent's own legacy version is compared: a 1.12.2 add-on whose dependency a native mod
                        // provides was checked against the 1.7.10 copy of the same id ("wants endercore 1.12.2-... but 1.7.10-... is installed")
                        String have = jar.version == null ? versions.get(id) : versions.get(family(jar) + ":" + id);
                        if (have != null && tooOld(have, dep.range())) {
                            out.add(new Problem(mod, dep, displayName(mod) + " wants " + dep.id() + " " + dep.range() + " but " + have + " is installed", false));
                        }
                        continue;
                    }
                    out.add(new Problem(mod, dep, message(mod, dep), true));
                }
            }
        }
        return out;
    }

    /**
     * Required dependencies installed only for ANOTHER legacy version, whose copy there does not link for the dependent's version (its API
     * differs: EnderIO 1.12.2 given only the 1.7.10 EnderCore). {@link #check} counts the id as present; the dependent then fails while
     * constructing with a missing class of the library, which read as a layer defect. Run once the cross-version fit is known.
     *
     * @param unfit    {@code <family>:<lower-case id>} pairs of other-version mods the family's code links to whose API differs there
     *                 ({@code CrossVersionFit.Result.unfit}); a dependency no code links to is not judged (it may be used by data only)
     * @param provided lower-case ids something other than a legacy jar provides (bridges, modern mods, API libraries, obsolete ids)
     */
    public static List<Problem> otherVersionOnly(List<LegacyJar> jars, Set<String> unfit, Set<String> provided, boolean client) {
        Map<String, java.util.TreeSet<String>> families = new LinkedHashMap<>();
        for (LegacyJar j : jars) {
            if (j.version == null) continue;
            for (LegacyModDecl m : j.mods) families.computeIfAbsent(m.legacyId.toLowerCase(Locale.ROOT), k -> new java.util.TreeSet<>()).add(j.version.family().id());
            for (String id : j.containerModIds) families.computeIfAbsent(id.toLowerCase(Locale.ROOT), k -> new java.util.TreeSet<>()).add(j.version.family().id());
        }
        Map<String, java.util.TreeSet<String>> copies = new LinkedHashMap<>(); // the versions the copies were made for, as the player knows them
        for (LegacyJar j : jars) {
            if (j.version == null) continue;
            for (LegacyModDecl m : j.mods) copies.computeIfAbsent(m.legacyId.toLowerCase(Locale.ROOT), k -> new java.util.TreeSet<>()).add(madeFor(j).id());
            for (String id : j.containerModIds) copies.computeIfAbsent(id.toLowerCase(Locale.ROOT), k -> new java.util.TreeSet<>()).add(madeFor(j).id());
        }
        List<Problem> out = new ArrayList<>();
        for (LegacyJar jar : jars) {
            if (jar.version == null) continue;
            String family = jar.version.family().id();
            String made = madeFor(jar).id(); // what the player knows the mod by, not the version that hosts it
            for (LegacyModDecl mod : jar.mods) {
                for (Dep dep : parse(mod.dependencies)) {
                    if (!dep.required()) continue;
                    if (dep.otherSide(client)) continue;
                    String id = dep.id().toLowerCase(Locale.ROOT);
                    java.util.TreeSet<String> held = families.get(id);
                    if (BUILTIN.contains(id) || held == null || held.contains(family) || provided.contains(id) || !unfit.contains(family + ":" + id)) continue;
                    String others = String.join(", ", copies.get(id));
                    out.add(new Problem(mod, dep, displayName(mod) + " requires " + dep.id() + (dep.range().isEmpty() ? "" : " (" + dep.range() + ")")
                            + " for Minecraft " + made + ", which is not installed: only its copy for " + others + " is, and that copy has a different API"
                            + " (calls into it fail); put " + dep.id() + " for Minecraft " + made + " into mods/" + made + "/", true));
                }
            }
        }
        return out;
    }

    /** The Minecraft version the jar's mod was made for: its source version where another version hosts it (a 1.2.5 mod runs as 1.4.7). */
    static LegacyVersion madeFor(LegacyJar jar) {
        return jar.sourceVersion != null ? jar.sourceVersion : jar.version;
    }

    /** The legacy version family of a jar, or "?" for a jar whose version is not known (it then shares one table with other such jars). */
    private static String family(LegacyJar jar) {
        return jar.version == null ? "?" : jar.version.family().toString();
    }

    /** Everything that counts as installed for {@link #check}, as lower-case ids. */
    public static Set<String> presentIds(List<LegacyJar> jars, List<LibraryBridges.Bridge> active, Set<String> modernIds, Iterable<String> apiIds) {
        Set<String> out = new java.util.HashSet<>();
        for (LegacyJar j : jars) {
            for (LegacyModDecl m : j.mods) {
                out.add(m.legacyId.toLowerCase(Locale.ROOT));
                out.add(m.modernId().toLowerCase(Locale.ROOT));
            }
            for (String id : j.containerModIds) out.add(id.toLowerCase(Locale.ROOT));
            // FML loads the mods a jar carries in its Jar-in-Jar archives (1.12's ContainedDeps are jars of their own in the list already)
            if (j.version == LegacyVersion.V1_20_1) out.addAll(NativeLibraries1201.nestedModIds(j));
        }
        for (LibraryBridges.Bridge b : active) if (b.legacyModId() != null) out.add(b.legacyModId().toLowerCase(Locale.ROOT));
        for (String id : modernIds) out.add(id.toLowerCase(Locale.ROOT));
        for (String id : apiIds) out.add(id.toLowerCase(Locale.ROOT));
        out.addAll(LibraryBridges.obsoleteIds());
        return out;
    }

    /**
     * The text of the loading-warning screen, as a MessageFormat pattern. FML resolves the keys of loading issues from its own bundled
     * language file only (mod language files are not readable at this phase), so the pattern itself is the key: an unknown key is
     * shown as is, with the arguments filled in. No apostrophes or braces other than the placeholders.
     */
    public static String issueKey(Problem p) {
        if (p.modernMod() == null && nativeLibrary(p) != null) {
            return "{0} ({1}) requires {2}{3}, which is not installed: install the NeoForge 1.21.1 build of {4}. {0} may fail to load or miss features without it.";
        }
        return p.modernMod() == null
                ? "{0} ({1}) requires {2}{3}, which is not installed. Put its jar for Minecraft {1} into mods/{1}/. {0} may fail to load or miss features without it."
                : "{0} ({1}) requires {2}{3} (provided on 1.21.1 by {4}): install {4}. {0} may fail to load or miss features without it.";
    }

    /** Arguments of {@link #issueKey}: mod name, Minecraft version, dependency, " <version range>" or empty, modern mod. */
    public static Object[] issueArgs(Problem p, String minecraftVersion) {
        NativeLibraries1201.Library lib = p.modernMod() == null ? nativeLibrary(p) : null;
        return new Object[] {displayName(p.mod()), minecraftVersion, p.dep().id(), p.dep().range().isEmpty() ? "" : " " + p.dep().range(),
                p.modernMod() != null ? p.modernMod() : lib != null ? lib.name() : ""};
    }

    /**
     * Standard NeoForge missing-dependency error ({@code fml.modloadingissue.missingdependency}), so missing dependencies of legacy mods open
     * the same Forge missing-dependency screen as any modern mod.
     */
    public static ModLoadingIssue missingDependencyIssue(Problem p, LegacyJar owner) {
        String mc = owner != null && owner.version != null ? madeFor(owner).id() : "";
        String hint;
        if (p.modernMod() != null) {
            hint = "Provided on 1.21.1 by " + p.modernMod() + " (install " + p.modernMod() + ")";
        } else if (nativeLibrary(p) != null) {
            hint = "Install the NeoForge 1.21.1 build of " + nativeLibrary(p).name();
        } else if (BackportMods.hint(p.dep().id()) != null) {
            hint = BackportMods.hint(p.dep().id());
        } else if (!mc.isEmpty()) {
            hint = "Put its jar for Minecraft " + mc + " into mods/" + mc + "/";
        } else {
            hint = "";
        }
        return missingDependencyIssue(p.dep().id(), displayName(p.mod()), p.dep().range(), hint, owner != null ? owner.path : null);
    }

    /**
     * Builds NeoForge's standard {@code fml.modloadingissue.missingdependency} issue as a {@code WARNING}:
     * {@code Mod {1} requires {0} {2,vr} / Currently, {0} is not installed / Reason for the dependency: {4}}.
     *
     * <p>Severity is {@code WARNING} rather than {@code ERROR}: NeoForge still opens {@code LoadingErrorScreen} with every missing
     * dependency listed (plus a Proceed button for the rest of the pack), whereas {@code ERROR} skips mod setup and causes client mods
     * whose {@code buildInitialScreens} hooks expect setup to have run to crash before {@code LoadingErrorScreen} can even open.
     */
    public static ModLoadingIssue missingDependencyIssue(String depId, String ownerMod, String rangeSpec, String reason, Path affectedPath) {
        ModLoadingIssue issue = ModLoadingIssue.warning("fml.modloadingissue.missingdependency",
                depId,
                ownerMod,
                parseVersionRange(rangeSpec),
                new DefaultArtifactVersion("null"),
                reason == null || reason.isBlank() ? Optional.empty() : Optional.of(reason));
        return affectedPath != null ? issue.withAffectedPath(affectedPath) : issue;
    }

    /** Parses a Maven version range for NeoForge's {@code {2,vr}} formatter, falling back to unbounded ({@code any}). */
    static VersionRange parseVersionRange(String spec) {
        if (spec != null && !spec.isBlank() && !"*".equals(spec.trim())) {
            try {
                return VersionRange.createFromVersionSpec(spec.trim());
            } catch (InvalidVersionSpecificationException ignored) {
                // fall through to unbounded
            }
        }
        try {
            return VersionRange.createFromVersionSpec("");
        } catch (InvalidVersionSpecificationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The 1.20.1 library (with a NeoForge 1.21.1 build) a missing dependency is, or null. */
    static NativeLibraries1201.Library nativeLibrary(Problem p) {
        return NativeLibraries1201.table().get(p.dep().id().toLowerCase(Locale.ROOT));
    }

    private static String displayName(LegacyModDecl mod) {
        return mod.name != null && !mod.name.isBlank() ? mod.name : mod.legacyId;
    }

    /** {@code <Mod name> requires <dependency id> (<version range if given>), which is not installed}, plus what to install when a bridge covers it. */
    static String message(LegacyModDecl mod, Dep dep) {
        StringBuilder sb = new StringBuilder(displayName(mod)).append(" requires ").append(dep.id());
        if (!dep.range().isEmpty()) sb.append(" (").append(dep.range()).append(')');
        sb.append(", which is not installed");
        for (LibraryBridges.Bridge b : LibraryBridges.KNOWN) {
            if (b.legacyModId() == null || !b.legacyModId().equalsIgnoreCase(dep.id())) continue;
            if (b.modernModId() != null) sb.append(" (install the modern ").append(b.modernModId()).append(" mod, which Legacy Connector uses in its place, or the legacy jar)");
            break;
        }
        return sb.toString();
    }

    /** True when {@code have} is older than the lower bound of {@code range}; false when either is not a plain dotted number. */
    static boolean tooOld(String have, String range) {
        if (range == null || range.isBlank() || have == null) return false;
        String r = range.trim();
        String lower = r;
        if (r.startsWith("[") || r.startsWith("(")) {
            int comma = r.indexOf(',');
            lower = r.substring(1, comma < 0 ? r.length() - 1 : comma).trim();
        }
        if (lower.isEmpty()) return false;
        int[] a = numbers(have), b = numbers(lower);
        if (a == null || b == null) return false;
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) return x < y;
        }
        return false;
    }

    private static int[] numbers(String v) {
        List<Integer> out = new ArrayList<>();
        for (String p : v.trim().split("[.\\-]")) {
            if (!p.matches("\\d{1,9}")) break;
            out.add(Integer.parseInt(p));
        }
        if (out.isEmpty()) return null;
        return out.stream().mapToInt(Integer::intValue).toArray();
    }
}
