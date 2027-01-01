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
 * are to that copy. The library is present to it then only when the copy's player mixin is live, that is when the player class carries the copy's duck
 * interface: the loader leaves the mixins of a copy out next to its native build, and a mod told "present" then calls into a library that throws at the
 * first rendered player.
 */
public final class OptionalApiProbe {
    private OptionalApiProbe() {}

    /**
     * @param apiClass   resource path of a class that the API the old mods use must contain
     * @param bridged    a class of the newer builds whose API the layer bridges for the old mods ({@code compat/playeranim} for playerAnimator 2.x); the
     *                   translated 1.x builds of 1.18 to 1.20.1 have neither class
     * @param playerDuck internal name of the interface the library's mixin puts on the player: an isolated copy works only when it is there
     */
    record Probe(String apiClass, String bridged, String playerDuck) {}

    private static final Map<String, Probe> PROBES = Map.of("playeranimator",
            new Probe("dev/kosmx/playerAnim/impl/IBendHelper.class", "dev/kosmx/playerAnim/api/IPlayable.class",
                    "dev/kosmx/playerAnim/impl/IAnimatedPlayer"));

    /** Where SideBySide puts the classes of an isolated 1.16.5 copy (the only mods that ask here). */
    private static final String ISOLATED = "legacyconnector_relocated/sbs_1_16_5/";

    private static final Map<String, Boolean> ANSWERS = new ConcurrentHashMap<>();

    /** Whether the installed library {@code modId} still has the API the old mod is written against (true for an id without a row). */
    public static boolean compatible(net.neoforged.fml.ModList list, String modId) {
        Probe probe = modId == null ? null : PROBES.get(modId);
        if (probe == null || list == null) return true;
        return ANSWERS.computeIfAbsent(modId, id -> {
            try {
                return answer(id, probe, (mod, path) -> {
                    var info = list.getModFileById(mod);
                    return info == null ? null : Files.exists(info.getFile().findResource(path.split("/")));
                }, duck -> mixedIn(duck, net.minecraft.world.entity.player.Player.class));
            } catch (RuntimeException | LinkageError e) {
                return true;
            }
        });
    }

    /**
     * {@code ModList.isLoaded(id)} for a mod of an older version (1.17.1 to 1.19.2) in a pack with side-by-side copies; the loader passes the mod's
     * version. Unchanged unless that version's copy of a listed library runs without its player mixin: then the library reads as absent.
     */
    public static boolean olderModListIsLoaded(net.neoforged.fml.ModList list, String modId, String version) {
        Probe probe = modId == null ? null : PROBES.get(modId);
        if (probe != null && list != null) {
            try {
                if (!olderCopyWorks(modId, probe, version, (mod, path) -> {
                    var info = list.getModFileById(mod);
                    return info == null ? null : Files.exists(info.getFile().findResource(path.split("/")));
                }, duck -> mixedIn(duck, net.minecraft.world.entity.player.Player.class))) return false;
            } catch (RuntimeException | LinkageError e) {
                // not answerable: the mod list's answer stands
            }
        }
        return legacyconnector.v1_20_1.Early1201.modListIsLoaded(list, modId);
    }

    /** False when the copy of {@code version} is installed, has the duck interface and the player does not carry it. */
    static boolean olderCopyWorks(String id, Probe probe, String version, java.util.function.BiFunction<String, String, Boolean> holds,
            java.util.function.Predicate<String> live) {
        String suffix = version.replaceAll("[^A-Za-z0-9]", "_");
        String duck = "legacyconnector_relocated/sbs_" + suffix + "/" + probe.playerDuck();
        if (!Boolean.TRUE.equals(holds.apply(id + "_l" + suffix.replace("_", ""), duck + ".class"))) return true;
        return live.test(duck);
    }

    /**
     * {@code holds}: whether the file of the mod has the resource, null when no such mod is installed. {@code live}: whether the player carries the
     * interface of that internal name.
     */
    static boolean answer(String id, Probe probe, java.util.function.BiFunction<String, String, Boolean> holds, java.util.function.Predicate<String> live) {
        Boolean installed = holds.apply(id, probe.apiClass());
        if (installed == null || installed) return true;
        if (Boolean.TRUE.equals(holds.apply(id + "_l1201", ISOLATED + probe.apiClass()))) return live.test(ISOLATED + probe.playerDuck());
        return Boolean.TRUE.equals(holds.apply(id, probe.bridged()));
    }

    /** Whether {@code target} implements the interface {@code duck} (internal name) as its class loader sees it: a mixin that applied. */
    static boolean mixedIn(String duck, Class<?> target) {
        try {
            return Class.forName(duck.replace('/', '.'), false, target.getClassLoader()).isAssignableFrom(target);
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }
}
