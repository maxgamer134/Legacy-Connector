package org.kylebeep.legacyconnector.compat.optionalapi;

import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An optional library that is installed but whose API differs from the one a hosted older mod's integration code was written against (the 1.20.1
 * build of a library lacks a class the 1.16.5 build had) must not look present to that mod: the mod's own "library missing" path is the working one,
 * its integration classes would fail with {@code NoClassDefFoundError} at the first use (#659: Ripples of the Past and playerAnimator).
 * Each row names the mod id and classes that tell a usable API; when the installed library's file has none of them, {@code isLoaded(id)} answers false to the old mod.
 * With the old copy installed next to the newer build it runs isolated ({@code <id>_l1201}, packages relocated, SideBySide), and the old mod's references
 * are to that copy: the library is present to it then.
 */
public final class OptionalApiProbe {
    private OptionalApiProbe() {}

    /**
     * mod id of the library to classes of its file, one of which must be there: playerAnimator 0.4 has the first itself, and its 2.x builds (the second)
     * are bridged ({@code compat/playeranim}). The translated 1.x builds of 1.18 to 1.20.1 have neither, and with one of them as the pack's only copy
     * the rows of the bridge are off.
     */
    private static final Map<String, java.util.List<String>> PROBES = Map.of("playeranimator",
            java.util.List.of("dev/kosmx/playerAnim/impl/IBendHelper.class", "dev/kosmx/playerAnim/api/IPlayable.class"));

    /** Where SideBySide puts the classes of an isolated 1.16.5 copy (the only mods that ask here). */
    private static final String ISOLATED = "legacyconnector_relocated/sbs_1_16_5/";

    private static final Map<String, Boolean> ANSWERS = new ConcurrentHashMap<>();

    /** Whether the installed library {@code modId} still has the API the old mod is written against (true for an id without a row). */
    public static boolean compatible(net.neoforged.fml.ModList list, String modId) {
        java.util.List<String> probe = modId == null ? null : PROBES.get(modId);
        if (probe == null || list == null) return true;
        return ANSWERS.computeIfAbsent(modId, id -> {
            try {
                return answer(id, probe, (mod, path) -> {
                    var info = list.getModFileById(mod);
                    return info == null ? null : Files.exists(info.getFile().findResource(path.split("/")));
                });
            } catch (RuntimeException | LinkageError e) {
                return true;
            }
        });
    }

    /** {@code holds}: whether the file of the mod has the resource, null when no such mod is installed. */
    static boolean answer(String id, java.util.List<String> probe, java.util.function.BiFunction<String, String, Boolean> holds) {
        for (String c : probe) {
            Boolean installed = holds.apply(id, c);
            if (installed == null || installed) return true;
        }
        return probe.stream().anyMatch(c -> Boolean.TRUE.equals(holds.apply(id + "_l1201", ISOLATED + c)));
    }
}
