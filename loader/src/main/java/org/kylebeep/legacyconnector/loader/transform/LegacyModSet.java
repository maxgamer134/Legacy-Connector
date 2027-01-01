package org.kylebeep.legacyconnector.loader.transform;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;

/** The mods of the set as a legacy mod asks for them while it decides which of its mixins apply: is a mod there, in which version, under which name. */
public final class LegacyModSet {
    private record Known(String name, String version) {}

    private final Predicate<String> present;
    private final Map<String, Known> known = new HashMap<>();
    /** The installed mods' ids as they write them. */
    private final java.util.Set<String> ids = new java.util.TreeSet<>();

    private LegacyModSet(Predicate<String> present) {
        this.present = present;
    }

    /** {@code present} answers for an id in any case; {@code mods} are the installed mods whose name and version are known. */
    public static LegacyModSet of(Predicate<String> present, Collection<LegacyModDecl> mods, String minecraft) {
        LegacyModSet out = new LegacyModSet(present);
        if (minecraft != null) {
            out.known.put("minecraft", new Known("Minecraft", minecraft));
            out.known.put("forge", new Known("Minecraft Forge", null));
            out.known.put("fml", new Known("Forge Mod Loader", null));
        }
        for (LegacyModDecl m : mods) {
            if (m.legacyId == null) continue;
            out.known.putIfAbsent(key(m.legacyId), new Known(m.name, m.version));
            if (present.test(m.legacyId)) out.ids.add(m.legacyId);
        }
        return out;
    }

    private boolean recorded;

    /** The same, its answers noted as questions of the translation that runs ({@link TranslationDeps}). */
    LegacyModSet recorded() {
        LegacyModSet out = new LegacyModSet(present);
        out.known.putAll(known);
        out.ids.addAll(ids);
        out.recorded = true;
        return out;
    }

    /** Everything this set can say about a mod. */
    String answer(String id) {
        Known k = known.get(id);
        return present(id) + (k == null ? "" : "/" + k.name + "/" + k.version);
    }

    /** The ids of the installed mods whose jars are known (a mod the layer satisfies in another way only answers {@link #present}). */
    java.util.Set<String> ids() {
        return ids;
    }

    private static String key(String id) {
        return id.toLowerCase(Locale.ROOT);
    }

    public boolean present(String id) {
        if (recorded && id != null) TranslationDeps.record(SetAnswersHosted.MOD, key(id), () -> new LegacyModSet(present).with(known).answer(key(id)));
        return id != null && !id.isEmpty() && (known.containsKey(key(id)) && isGame(key(id)) || present.test(id));
    }

    private LegacyModSet with(Map<String, Known> mods) {
        known.putAll(mods);
        return this;
    }

    private static boolean isGame(String id) {
        return id.equals("minecraft") || id.equals("forge") || id.equals("fml");
    }

    /** Whether the mod is there in a version of {@code range} (Maven's syntax, as FML's); false when its version is not known. */
    public boolean inRange(String id, String range) {
        Known k = id == null || range == null || !present(id) ? null : known.get(key(id));
        if (k == null || k.version == null) return false;
        if (range.equals(k.version)) return true;
        try {
            return VersionRange.createFromVersionSpec(range).containsVersion(new DefaultArtifactVersion(k.version));
        } catch (InvalidVersionSpecificationException e) {
            return false;
        }
    }

    public boolean named(String id, String name) {
        Known k = id == null || name == null || !present(id) ? null : known.get(key(id));
        return k != null && name.equals(k.name);
    }

    static boolean validRange(String range) {
        try {
            VersionRange.createFromVersionSpec(range);
            return true;
        } catch (InvalidVersionSpecificationException e) {
            return false;
        }
    }
}
