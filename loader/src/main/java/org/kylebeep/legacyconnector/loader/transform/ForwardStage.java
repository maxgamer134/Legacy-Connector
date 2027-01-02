package org.kylebeep.legacyconnector.loader.transform;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.kylebeep.legacyconnector.loader.LoaderFlags;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One stage of the modern-version chain (docs/wiki/Legacy-1.16-1.19-Plan.md): a pure data description of "a jar of {@link #source} becomes a jar of
 * {@link #target}", whose tables live in {@code legacyconnector/forward/<dir>/}. The transform classes are the engine; a stage only says where its
 * rows are and which package holds its migration helpers. Stages chain: {@code 1.15.2 -> 1.16.5 -> 1.17.1 -> 1.18.2 -> 1.19.2 -> 1.20.1 -> 1.21.1}; a jar of version V goes
 * through {@link #chainFrom(String)} in order.
 *
 * @param source        game version the stage reads
 * @param target        game version the stage produces (the next stage's source, or the host version)
 * @param dir           folder below {@code legacyconnector/forward/}
 * @param helperPackage internal package prefix (trailing slash) of the stage's static migration helpers, used by {@code mc-calls.tsv} rows
 */
public record ForwardStage(String source, String target, String dir, String helperPackage, String shared) {
    public ForwardStage(String source, String target, String dir, String helperPackage) {
        this(source, target, dir, helperPackage, null);
    }

    /** Stage D: Forge 1.20.1 jars to the 1.21.1 host. */
    public static final ForwardStage D_1201 = new ForwardStage("1.20.1", "1.21.1", "1.20.1", "org/kylebeep/legacyconnector/v1_20_1/migrate/");
    /** Stage C (1.19.2 to 1.20.1): runs for the jars the inspector marks {@code LegacyVersion.V1_19_2} ({@code Mc1192Jars}), then stage D. */
    public static final ForwardStage C_1192 = new ForwardStage("1.19.2", "1.20.1", "1.19.2", "org/kylebeep/legacyconnector/v1_19_2/migrate/");
    /**
     * 1.19.4 jars (Forge 45, {@code LegacyJar.release}) to 1.20.1, and in front of it 1.19.3 jars (Forge 44). What changed after 1.19.2 is for most of the
     * game what stage C already maps, so this stage reads stage C's tables and its own after them ({@code shared}); a row for a member that was gone by
     * 1.19.3 names something such a jar cannot reference and never matches. docs/wiki/In-Between-Versions.md.
     */
    public static final ForwardStage E_1194 = new ForwardStage("1.19.4", "1.20.1", "1.19.4", "org/kylebeep/legacyconnector/v1_19_2/migrate/", "1.19.2");
    /** 1.19.3 jars: the SRG names of 1.19.3, then stage {@link #E_1194}. */
    public static final ForwardStage E_1193 = new ForwardStage("1.19.3", "1.19.4", "1.19.3", "org/kylebeep/legacyconnector/v1_19_2/migrate/");
    /** Stage B (1.18.2 to 1.19.2): runs for the jars the inspector marks {@code LegacyVersion.V1_18_2} ({@code Mc1182Jars}), then stages C and D. */
    public static final ForwardStage B_1182 = new ForwardStage("1.18.2", "1.19.2", "1.18.2", "org/kylebeep/legacyconnector/v1_18_2/migrate/");

    /** Stage A2 (1.17.1 to 1.18.2): runs for the jars the inspector marks {@code LegacyVersion.V1_17_1} ({@code Mc1171Jars}), then stages B, C and D. */
    public static final ForwardStage A2_1171 = new ForwardStage("1.17.1", "1.18.2", "1.17.1", "org/kylebeep/legacyconnector/v1_17_1/migrate/");

    /**
     * Stage B0 (1.18 and 1.18.1 to 1.18.2): the jars {@code Mc1182Jars} marks as built before 1.18.2 ({@code LegacyJar.release}), then stages B, C
     * and D. 1.18.2 replaced tag objects by keys and registry holders; its rows are those of stage A2 for members 1.18.1 still had
     * ({@code tools/gen_forward_1181.py}).
     */
    public static final ForwardStage B0_1181 = new ForwardStage("1.18.1", "1.18.2", "1.18.1", "org/kylebeep/legacyconnector/v1_18_1/migrate/");

    /**
     * Stage A1 (1.16.5 to 1.17.1): runs for the jars the inspector marks {@code LegacyVersion.V1_16_5} ({@code Mc1165Jars}), then stages A2, B, C and D.
     * Its tables are keyed by Mojang's 1.16.5 names: {@link Mcp1165Names} renames the jar's MCP classes and SRG ids to those first.
     */
    public static final ForwardStage A1_1165 = new ForwardStage("1.16.5", "1.17.1", "1.16.5", "org/kylebeep/legacyconnector/v1_16_5/migrate/");

    /**
     * Stage A01 (1.16.1 to 1.16.5): runs for the jars the inspector marks {@code LegacyVersion.V1_16_1} ({@code Mc1161Jars}), then stages A1 to D. Its tables
     * are stage A0's rows for what 1.16.2 and later changed ({@code tools/gen_forward_1161.py}) and the rows of what 1.16.1 alone had.
     */
    public static final ForwardStage A01_1161 = new ForwardStage("1.16.1", "1.16.5", "1.16.1", "org/kylebeep/legacyconnector/v1_16_1/migrate/");

    /**
     * Stage A0 (1.15.2 to 1.16.5): runs for the jars the inspector marks {@code LegacyVersion.V1_15_2} ({@code Mc1152Jars}), then stages A1 to D. Its tables are
     * keyed by Mojang's 1.15.2 names ({@code Mcp1165Names.get("1.15.2")} renames the jar's MCP classes and SRG ids to those first); its rows name the
     * final (host) classes, like every stage's. docs/wiki/Legacy-1.15.2.md.
     */
    public static final ForwardStage A0_1152 = new ForwardStage("1.15.2", "1.16.5", "1.15.2", "org/kylebeep/legacyconnector/v1_15_2/migrate/");

    /**
     * Stage Z0 (1.14.4 to 1.15.2): runs for the jars the inspector marks {@code LegacyVersion.V1_14_4} ({@code Mc1144Jars}), then stages A0 to D. Its tables are
     * keyed by Mojang's 1.14.4 names ({@code Mcp1165Names.get("1.14.4")} renames the jar's MCP classes and SRG ids to those first); its rows name the final
     * (host) classes, like every stage's. docs/wiki/Legacy-1.14.4.md.
     */
    public static final ForwardStage Z0_1144 = new ForwardStage("1.14.4", "1.15.2", "1.14.4", "org/kylebeep/legacyconnector/v1_14_4/migrate/");

    /**
     * Stage Y0 (1.13.2 to 1.14.4): runs for the jars the inspector marks {@code LegacyVersion.V1_13_2} ({@code Mc1132Jars}), then stages Z0 to D. Mojang has no
     * 1.13.2 names, so its tables are keyed by Mojang's 1.14.4 names ({@code Mcp1165Names.get("1.13.2")}, joined by {@code mapping.SrgJoin1132}), and a member or
     * class 1.14.4 does not have by its SRG id or MCP name; its rows name the final (host) classes, like every stage's. docs/wiki/Legacy-1.13.2.md.
     */
    public static final ForwardStage Y0_1132 = new ForwardStage("1.13.2", "1.14.4", "1.13.2", "org/kylebeep/legacyconnector/v1_13_2/migrate/");

    /**
     * Stage F: Fabric 1.20.1 jars, in front of stage D ({@code fabric.FabricTranslator}, docs/wiki/Fabric-1.20.1.md). Minecraft does not change in it: its rows
     * are what Fabric API changed between 1.20.1 and 1.21.1, keyed by Mojang's 1.20.1 names. A Fabric jar has no {@code LegacyVersion} of its own.
     */
    public static final ForwardStage F_1201 = new ForwardStage("fabric-1.20.1", "1.20.1", "fabric-1.20.1", "org/kylebeep/legacyconnector/fabric/v1_20_1/");

    /** What Fabric API changed between 1.19.2 and 1.20.1, in front of stage C, as {@link #F_1201} is in front of stage D (docs/wiki/Fabric-1.19.2-Estimate.md). */
    public static final ForwardStage F_1192 = new ForwardStage("fabric-1.19.2", "1.19.2", "fabric-1.19.2", "org/kylebeep/legacyconnector/fabric/v1_19_2/");

    /** What Fabric API changed between 1.18.2 and 1.19.2, in front of stage B (docs/wiki/Fabric-1.18.2.md). */
    public static final ForwardStage F_1182 = new ForwardStage("fabric-1.18.2", "1.18.2", "fabric-1.18.2", "org/kylebeep/legacyconnector/fabric/v1_18_2/");

    /**
     * What Fabric API changed between 1.16.5 and 1.18.2, in front of stage A1 (docs/wiki/Fabric-1.16.5.md); 1.17.1 has no Fabric stage of its own. The jar has
     * Mojang's 1.16.5 names from the start ({@code FabricNames}), so {@link Mcp1165Names} has nothing to do.
     */
    public static final ForwardStage F_1165 = new ForwardStage("fabric-1.16.5", "1.16.5", "fabric-1.16.5", "org/kylebeep/legacyconnector/fabric/v1_16_5/");

    /*
     * The stages of 1.20.2 to 1.20.6 jars (Mc120xJars, docs/wiki/In-Between-Versions.md), to the host in one step. They read stage D's tables: a row keyed on a
     * member a later release had already changed names something such a jar cannot reference and never matches. Behind them come the folders of what Forge and
     * NeoForge changed after the release, each {@code changed-<release>} read by every stage of an older release; the stage's own folder last.
     */
    public static final ForwardStage G_1206 = later("1.20.6", "changed-1.21");
    public static final ForwardStage G_1205 = later("1.20.5", "changed-1.21");
    public static final ForwardStage G_1204 = later("1.20.4", "changed-1.21,changed-1.20.5");
    public static final ForwardStage G_1203 = later("1.20.3", "changed-1.21,changed-1.20.5,changed-1.20.3");
    public static final ForwardStage G_1202 = later("1.20.2", "changed-1.21,changed-1.20.5,changed-1.20.3");

    private static ForwardStage later(String release, String changes) {
        return new ForwardStage(release, "1.21.1", release, D_1201.helperPackage, D_1201.dir + "," + changes);
    }

    private static final String FABRIC = "fabric-";

    /** All known stages, oldest first. */
    public static final List<ForwardStage> ALL = List.of(Y0_1132, Z0_1144, A0_1152, F_1165, A01_1161, A1_1165, A2_1171, B0_1181, F_1182, B_1182, F_1192, C_1192, E_1193, E_1194, F_1201, D_1201,
            G_1202, G_1203, G_1204, G_1205, G_1206);

    /** Resource path of a table file of this stage, e.g. {@code legacyconnector/forward/1.20.1/mc-classes.tsv}. */
    public String resource(String file) {
        return "legacyconnector/forward/" + dir + "/" + file;
    }

    /** Whether the stage reads the tables of the folder {@code other}, as its own or shared. */
    public boolean reads(String other) {
        return dir.equals(other) || shared != null && List.of(shared.split(",")).contains(other);
    }

    /** Opens a table file of this stage, or null when the stage has none. */
    public InputStream open(String file) {
        InputStream own = ForwardStage.class.getClassLoader().getResourceAsStream(resource(file));
        if (shared == null) return own;
        // a compressed index has no rows to append: the first shared folder's is the host's
        if (file.endsWith(".gz")) return own != null ? own : ForwardStage.class.getClassLoader().getResourceAsStream("legacyconnector/forward/" + shared.split(",")[0] + "/" + file);
        InputStream all = null;
        for (String folder : shared.split(",")) {
            InputStream base = ForwardStage.class.getClassLoader().getResourceAsStream("legacyconnector/forward/" + folder + "/" + file);
            if (base == null) continue;
            base = without(base, excludes());
            all = all == null ? base : append(all, base);
        }
        // the shared rows first, this stage's own after them: where both have a row for one key, its own wins
        return all == null ? own : own == null ? all : append(all, own);
    }

    private static InputStream append(InputStream first, InputStream second) {
        return new SequenceInputStream(new SequenceInputStream(first, new ByteArrayInputStream(new byte[] {'\n'})), second);
    }

    /**
     * The rows of the shared tables that do not apply to this stage's jars, each line the first columns of the rows (a class, or a class and a member): they
     * changed shape before its release. Lines of the stage's {@code shared-excludes.txt}; for the stages of 1.20.2 and later also those of stage D's
     * {@code changed-in-<release>.txt} files up to their own release.
     */
    private Set<String> excludes() {
        Set<String> out = new java.util.HashSet<>(lines(resource("shared-excludes.txt")));
        if (org.kylebeep.legacyconnector.loader.Mc120xJars.isRelease(source)) {
            for (String release : org.kylebeep.legacyconnector.loader.Mc120xJars.RELEASES) {
                if (release.compareTo(source) <= 0) out.addAll(lines("legacyconnector/forward/" + D_1201.dir + "/changed-in-" + release + ".txt"));
            }
        }
        return out;
    }

    private static Set<String> lines(String resource) {
        try (InputStream in = ForwardStage.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return Set.of();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip).filter(l -> !l.isEmpty() && !l.startsWith("#"))
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt table " + resource, e);
        }
    }

    /** {@code table} without the rows that begin with the columns of one of {@code excluded}. */
    private InputStream without(InputStream table, Set<String> excluded) {
        if (excluded.isEmpty()) return table;
        try (table) {
            String kept = new String(table.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !excluded(l.strip(), excluded)).collect(Collectors.joining("\n"));
            return new ByteArrayInputStream(kept.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt table of stage " + source, e);
        }
    }

    private static boolean excluded(String row, Set<String> excluded) {
        for (int end = row.indexOf('\t'); ; end = row.indexOf('\t', end + 1)) {
            if (excluded.contains(end < 0 ? row : row.substring(0, end))) return true;
            if (end < 0) return false;
        }
    }

    /** Whether a chain reads stage C's tables, and so needs what stage C does in code besides its rows. */
    static boolean reads1192(List<ForwardStage> chain) {
        return chain.stream().anyMatch(s -> s.reads("1.19.2"));
    }

    /** The whole file, or null when absent. */
    public byte[] read(String file) {
        try (InputStream in = open(file)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Corrupt table " + resource(file), e);
        }
    }

    /**
     * The default source version: {@code gap.source}, default 1.20.1. The game never sets it; there the transformer takes the chain of each jar from its
     * {@code LegacyJar.sourceVersion} (1.19.2 jars run stage C first) and uses this only for jars without one. Offline tools set it to force a chain.
     */
    public static String sourceVersion() {
        return LoaderFlags.GAP_SOURCE.get("1.20.1");
    }

    /**
     * The stages a jar of {@code version} goes through, in order, ending at the host version; empty for an unknown version. A chain that starts with a Fabric
     * stage takes the Fabric stage of every later version as well: {@code fabric-1.18.2, 1.18.2, fabric-1.19.2, 1.19.2, fabric-1.20.1, 1.20.1}.
     */
    public static List<ForwardStage> chainFrom(String version) {
        return chainFrom(ALL, version);
    }

    static List<ForwardStage> chainFrom(List<ForwardStage> all, String version) {
        List<ForwardStage> out = new ArrayList<>();
        String at = version;
        for (ForwardStage s : all) {
            if (s.source.equals(at)) {
                out.add(s);
                at = s.target;
                String fabric = FABRIC + s.target;
                if (version.startsWith(FABRIC) && !s.source.startsWith(FABRIC) && all.stream().anyMatch(n -> n.source.equals(fabric))) at = fabric;
            }
        }
        return out;
    }

    /**
     * Composes the rename maps of consecutive stages (one map per stage, oldest first) into one that takes a name of the FIRST version to the host's:
     * a name that stage 1 renames to X and stage 2 renames X to Y becomes {@code name -> Y}. A key of a later stage that no earlier stage produces
     * is kept as it is (the class did not change before that stage). Rows that end up mapping a name to itself are dropped. Pure renaming only: stages
     * with semantic steps (helpers, bridges) keep their own tables and run in order.
     */
    public static Map<String, String> composeRenames(List<Map<String, String>> perStage) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, String> stage : perStage) {
            for (Map.Entry<String, String> e : out.entrySet()) {
                String next = stage.get(e.getValue());
                if (next != null) e.setValue(next);
            }
            for (Map.Entry<String, String> e : stage.entrySet()) out.putIfAbsent(e.getKey(), e.getValue());
        }
        out.entrySet().removeIf(e -> e.getKey().equals(e.getValue()));
        return out;
    }
}
