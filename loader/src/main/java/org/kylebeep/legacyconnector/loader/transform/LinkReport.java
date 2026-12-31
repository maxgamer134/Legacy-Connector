package org.kylebeep.legacyconnector.loader.transform;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Collects references a transformed jar makes that will not link at runtime.
 *
 * <p>This is the single most useful diagnostic the layer produces: it predicts which legacy APIs a mod
 * needs that the shim does not (yet) implement, before the game crashes with a NoSuchMethodError.</p>
 */
public final class LinkReport {
    /** Shim classes the mod needs that do not exist. Value: referencing classes. */
    public final Map<String, TreeSet<String>> missingClasses = new TreeMap<>();
    /** {@code owner.member} -> referencing classes, for shim classes that exist but lack the member. */
    public final Map<String, TreeSet<String>> missingShimMembers = new TreeMap<>();
    /** Offline check only: game members and classes the mod uses that are not open to it ({@code AccessCheck}), with the classes that use them. */
    public final Map<String, TreeSet<String>> inaccessibleMembers = new TreeMap<>();
    /** Library/JDK members removed since the mod was built (e.g. old Guava APIs). */
    public final Map<String, TreeSet<String>> missingLibraryMembers = new TreeMap<>();
    /** Legacy API members the shim lacks that were synthesized (they link, but do nothing yet). Informational. */
    public final Map<String, TreeSet<String>> stubbedMembers = new TreeMap<>();
    /** Calls whose signature differs from the shim's (another return type, another constructor) and were adapted to it: real behaviour. */
    public final Map<String, TreeSet<String>> adaptedMembers = new TreeMap<>();
    /** Legacy API classes the shim lacks, generated with their legacy supertypes. Informational. */
    public final java.util.Set<String> synthesizedClasses = new TreeSet<>();
    /** Classes found nowhere: usually optional integrations with other mods. Informational. */
    public final Map<String, TreeSet<String>> externalClasses = new TreeMap<>();

    /** {@code owner.nameDesc} of @Optional.Method members removed for an absent mod; references to them are guarded integration code, not defects. */
    public final java.util.Set<String> optionalRemoved = new java.util.HashSet<>();
    /** Calls to members removed because their {@code @Optional.Method} mod is absent: "optional integration not available". Informational. */
    public final Map<String, TreeSet<String>> optionalMembers = new TreeMap<>();

    /** Set by the linker: true when a class (or an ancestor) lost an {@code @Optional.Interface}, so members it declared may be missing on purpose. */
    java.util.function.Predicate<String> lostOptionalInterface = c -> false;
    /** Set by the linker: true when the member was removed from the owner or one of its superclasses (a call through a subclass of the class that declared it). */
    java.util.function.BiPredicate<String, String> removedInAncestor = (o, m) -> false;

    /** True when the class and all its ancestors belong to the jar being linked: a member missing there is a defect of the mod itself. */
    java.util.function.Predicate<String> ownClassChain = c -> false;
    /** True when the class itself belongs to the jar being linked, whatever it extends: constructors are not inherited, so one missing there is the mod's own defect. */
    java.util.function.Predicate<String> ownClass = c -> false;
    /** Members a mod's own classes reference on its other own classes that do not exist (the original throws NoSuchFieldError/NoSuchMethodError only if that code runs). Informational. */
    public final Map<String, TreeSet<String>> ownMissingMembers = new TreeMap<>();

    void missingClass(String owner, String from) {
        missingClasses.computeIfAbsent(owner, k -> new TreeSet<>()).add(from);
    }

    void missingMember(String owner, String member, String from, boolean shim) {
        if (optionalRemoved.contains(owner + "." + member) || lostOptionalInterface.test(owner) || removedInAncestor.test(owner, member)) {
            optionalMembers.computeIfAbsent(owner + "." + member, k -> new TreeSet<>()).add(from);
            return;
        }
        if (shim && !member.contains("(static/instance mismatch)") && (ownClassChain.test(owner) || member.startsWith("<init>(") && ownClass.test(owner))) {
            ownMissingMembers.computeIfAbsent(owner + "." + member, k -> new TreeSet<>()).add(from);
            return;
        }
        (shim ? missingShimMembers : missingLibraryMembers).computeIfAbsent(owner + "." + member, k -> new TreeSet<>()).add(from);
    }

    void stubbed(String owner, String member, String from) {
        stubbedMembers.computeIfAbsent(owner + "." + member, k -> new TreeSet<>()).add(from);
    }

    /** Something the class asks of the legacy API that is missing or only a placeholder, or null. */
    String lackedBy(String from) {
        for (var found : java.util.List.of(missingClasses, missingShimMembers, stubbedMembers)) {
            for (var e : found.entrySet()) if (e.getValue().contains(from)) return e.getKey().replaceFirst("^legacyconnector(_synth)?[./]v[0-9_]+[./]", "");
        }
        return null;
    }

    /** Drops the synthesized-member records that only classes of {@code classes} (dotted names, e.g. mixins that are not applied) caused. */
    void forgetReferencesFrom(java.util.Set<String> classes) {
        if (classes.isEmpty()) return;
        for (var it = stubbedMembers.values().iterator(); it.hasNext(); ) {
            TreeSet<String> from = it.next();
            from.removeIf(f -> classes.contains(f.replace('/', '.')));
            if (from.isEmpty()) it.remove();
        }
    }

    void adapted(String owner, String member, String from) {
        adaptedMembers.computeIfAbsent(owner + "." + member, k -> new TreeSet<>()).add(from);
    }

    void externalClass(String owner, String from) {
        externalClasses.computeIfAbsent(owner, k -> new TreeSet<>()).add(from);
    }

    /**
     * Classes in a package of a modern mod the legacy mod lists as a REQUIRED dependency, that the modern jar does not have (the id is satisfied by
     * the modern mod, but it is another API generation: CodeChickenLib 1.21.1 for a 1.12.2 mod). Class -> referencing classes; counts as unresolved.
     */
    /**
     * Classes no jar of this mod's legacy version holds, but a jar of another legacy version does (a 1.7.10 mod calling EnderCore while only the
     * 1.12.2 EnderCore is installed). They load at run time, from the other version's copy, whose API is another generation: calls into it fail
     * when they run. Not counted as unresolved links (a version-neutral library shared that way works), but reported and logged.
     */
    public final Map<String, TreeSet<String>> otherVersionClasses = new TreeMap<>();

    /** The packages of {@link #otherVersionClasses}, for the log line. */
    public java.util.Set<String> otherVersionPackages() {
        java.util.Set<String> out = new TreeSet<>();
        for (String c : otherVersionClasses.keySet()) out.add(c.lastIndexOf('/') > 0 ? c.substring(0, c.lastIndexOf('/')).replace('/', '.') : c);
        return out;
    }

    public final Map<String, TreeSet<String>> missingRequiredLibClasses = new TreeMap<>();
    /** The required library (mod id) each entry of {@link #missingRequiredLibClasses} was looked for in. */
    public final Map<String, String> requiredLibOf = new TreeMap<>();

    /** Offline check only: classes with a value of a missing class passed where another class is required ({@code BytecodeCheck.MissingAssign}), one line per class. */
    public final java.util.List<String> missingClassAssign = new java.util.ArrayList<>();

    /** A class found nowhere: external, unless its package belongs to a required modern mod, where it is an unresolved link. */
    void absentClass(Hierarchy hierarchy, String owner, String from) {
        String lib = hierarchy.requiredLibrary(owner);
        if (lib == null && hierarchy.inOtherVersion(owner)) {
            otherVersionClasses.computeIfAbsent(owner, k -> new TreeSet<>()).add(from);
            return;
        }
        if (lib == null && lwjglLacks(hierarchy, owner)) {
            missingLwjglClasses.computeIfAbsent(owner, k -> new TreeSet<>()).add(from);
            return;
        }
        if (lib == null) {
            externalClass(owner, from);
            return;
        }
        missingRequiredLibClasses.computeIfAbsent(owner, k -> new TreeSet<>()).add(from);
        requiredLibOf.put(owner, lib);
    }

    /**
     * LWJGL 2 classes neither the shim nor the game's LWJGL 3 has (class -> referencing classes). LWJGL is no optional integration: it was always there, so
     * the call throws NoClassDefFoundError. Counts as unresolved.
     */
    public final Map<String, TreeSet<String>> missingLwjglClasses = new TreeMap<>();

    /**
     * Whether {@code owner} is an LWJGL class the game lacks. Only where the game's LWJGL can be seen at all (not on a dedicated server), and only for the
     * shim versions: 1.13 and later mods were built for LWJGL 3 and may carry further modules of it as nested jars.
     */
    private static boolean lwjglLacks(Hierarchy hierarchy, String owner) {
        return owner.startsWith("org/lwjgl/") && hierarchy.version() != null && hierarchy.version() != org.kylebeep.legacyconnector.loader.LegacyVersion.V1_20_1
                && hierarchy.find("org/lwjgl/opengl/GL11C") != null;
    }

    /** Called for a class a stubbed method referenced: only the ones in a required modern library's package are recorded (other absent classes are optional integrations). */
    void absentRequiredLibClass(Hierarchy hierarchy, String owner, String from) {
        if (hierarchy.requiredLibrary(owner) != null) absentClass(hierarchy, owner, from);
    }

    /** A bridge can supply a placeholder for a class removed from a required library.
     * Check the original owner while the calling classes are still known. */
    void checkBridgedLibraries(Hierarchy hierarchy) {
        for (var entry : stubbedMembers.entrySet()) {
            String member = entry.getKey();
            if (!hierarchy.isSynth(member)) continue;
            String original = member.substring(hierarchy.synthPrefix().length(), member.indexOf('.'));
            if (hierarchy.missingFromRequiredLibrary(original)) {
                for (String from : entry.getValue()) absentClass(hierarchy, original, from);
            }
        }
    }

    /** Required library id -> number of its classes the modern jar lacks. */
    public Map<String, Integer> missingRequiredLibs() {
        Map<String, Integer> out = new TreeMap<>();
        for (String c : missingRequiredLibClasses.keySet()) out.merge(requiredLibOf.get(c), 1, Integer::sum);
        return out;
    }

    public int errorCount() {
        return missingClasses.size() + missingShimMembers.size() + missingLibraryMembers.size() + missingRequiredLibClasses.size()
                + missingLwjglClasses.size() + inaccessibleMembers.size();
    }

    /** The heading of the members that link but do nothing yet; {@link UnfinishedMembers} and the runtime's report find them by it. */
    public static final String SYNTHESIZED = "Synthesized legacy APIs (link, but have no behaviour yet)";

    public String render() {
        StringBuilder sb = new StringBuilder();
        if (!synthesizedClasses.isEmpty()) {
            sb.append("  Synthesized ").append(synthesizedClasses.size()).append(" legacy API class(es) the shim lacks (they link, behaviour is default)\n");
            for (String c : synthesizedClasses) sb.append("    - ").append(c.replace('/', '.')).append('\n');
        }
        if (!missingRequiredLibClasses.isEmpty()) {
            missingRequiredLibs().forEach((lib, n) -> sb.append("  Required library '").append(lib).append("': only a modern mod with that id is installed and it lacks ").append(n)
                    .append(" class(es) this mod needs (another API generation; install the legacy ").append(lib).append(" jar for this Minecraft version next to it)\n"));
            section(sb, "Classes of a required library that the installed modern mod lacks", missingRequiredLibClasses);
        }
        if (!otherVersionClasses.isEmpty()) {
            sb.append("  Uses ").append(otherVersionClasses.size()).append(" class(es) that only a jar of ANOTHER legacy version holds (packages ")
                    .append(otherVersionPackages()).append("): its dependency for this mod's own Minecraft version is not installed, and the other version's"
                    + " copy has a different API, so these calls fail when they run. Install the dependency for this Minecraft version next to the other one"
                    + " (both versions run side by side).\n");
            section(sb, "Classes found only in another legacy version's jars", otherVersionClasses);
        }
        section(sb, "Missing shim classes (legacy API not implemented yet)", missingClasses);
        section(sb, "Missing shim members", missingShimMembers);
        section(sb, "Members the mod's own classes lack (a defect of the mod itself: fails only if that code runs)", ownMissingMembers);
        section(sb, "Removed library/JDK members", missingLibraryMembers);
        section(sb, "Game members the mod may not access (not public in 1.21.1, opened by no access transformer)", inaccessibleMembers);
        section(sb, "LWJGL 2 classes that LWJGL 3 does not have", missingLwjglClasses);
        section(sb, SYNTHESIZED, stubbedMembers);
        section(sb, "Adapted to the shim's signature (real behaviour)", adaptedMembers);
        section(sb, "Optional integrations not available (their @Optional.Method mod is absent)", optionalMembers);
        section(sb, "Unresolved external classes (optional mod integrations, usually harmless)", externalClasses);
        return sb.toString();
    }

    private static void section(StringBuilder sb, String title, Map<String, TreeSet<String>> entries) {
        if (entries.isEmpty()) return;
        sb.append("  ").append(title).append(" [").append(entries.size()).append("]\n");
        for (var e : entries.entrySet()) {
            sb.append("    - ").append(e.getKey().replace('/', '.'));
            sb.append("   <- ").append(e.getValue().first().replace('/', '.'));
            if (e.getValue().size() > 1) sb.append(" (+").append(e.getValue().size() - 1).append(" more)");
            sb.append('\n');
        }
    }
}
