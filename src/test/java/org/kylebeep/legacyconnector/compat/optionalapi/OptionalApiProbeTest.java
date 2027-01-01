package org.kylebeep.legacyconnector.compat.optionalapi;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OptionalApiProbeTest {
    private static final String OLD = "dev/example/Old.class";

    private static final OptionalApiProbe.Probe PROBE = new OptionalApiProbe.Probe(OLD, "dev/example/Duck");
    private static final Set<String> LIVE = Set.of("legacyconnector_relocated/sbs_1_16_5/dev/example/Duck");

    private static boolean answer(Map<String, Set<String>> mods, Set<String> onPlayer) {
        return OptionalApiProbe.answer("lib", PROBE, (mod, path) -> mods.containsKey(mod) ? mods.get(mod).contains(path) : null, onPlayer::contains);
    }

    private static boolean answer(Map<String, Set<String>> mods) {
        return answer(mods, LIVE);
    }

    interface Duck {}

    static class Mixed implements Duck {}

    static class Plain {}

    @Test
    void aNewerBuildAloneReadsAsAbsent() {
        assertFalse(answer(Map.of("lib", Set.of())));
        assertTrue(answer(Map.of("lib", Set.of(OLD))));
        assertTrue(answer(Map.of()));
    }

    @Test
    void theOldCopyIsolatedNextToTheNewerBuildCounts() {
        assertTrue(answer(Map.of("lib", Set.of(), "lib_l1201", Set.of("legacyconnector_relocated/sbs_1_16_5/" + OLD))));
        // an isolated copy of another version has its classes elsewhere: this mod's references are not to it
        assertFalse(answer(Map.of("lib", Set.of(), "lib_l1201", Set.of("legacyconnector_relocated/sbs_1_18_2/" + OLD))));
    }

    @Test
    void anIsolatedCopyWhoseMixinIsNotLiveReadsAsAbsent() {
        var mods = Map.of("lib", Set.<String>of(), "lib_l1201", Set.of("legacyconnector_relocated/sbs_1_16_5/" + OLD));
        assertFalse(answer(mods, Set.of()));
        // the native build's interface on the player says nothing about the copy's
        assertFalse(answer(mods, Set.of("dev/example/Duck")));
        // the old library installed alone is not isolated and needs no check
        assertTrue(answer(Map.of("lib", Set.of(OLD)), Set.of()));
    }

    @Test
    void anOlderVersionsCopyWithoutItsMixinReadsAsAbsentToItsMods() {
        String duck = "legacyconnector_relocated/sbs_1_18_2/dev/example/Duck";
        var copy = Map.of("lib_l1182", Set.of(duck + ".class"));
        java.util.function.BiFunction<String, String, Boolean> holds = (mod, path) -> copy.containsKey(mod) ? copy.get(mod).contains(path) : null;
        assertFalse(OptionalApiProbe.olderCopyWorks("lib", PROBE, "1.18.2", holds, d -> false));
        assertTrue(OptionalApiProbe.olderCopyWorks("lib", PROBE, "1.18.2", holds, duck::equals));
        // no copy of this mod's version, or one without that interface: the mod list's answer stands
        assertTrue(OptionalApiProbe.olderCopyWorks("lib", PROBE, "1.19.2", holds, d -> false));
        assertTrue(OptionalApiProbe.olderCopyWorks("lib", PROBE, "1.18.2", (mod, path) -> false, d -> false));
    }

    @Test
    void aMixinIsLiveWhenTheTargetImplementsTheInterface() {
        String duck = Duck.class.getName().replace('.', '/');
        assertTrue(OptionalApiProbe.mixedIn(duck, Mixed.class));
        assertFalse(OptionalApiProbe.mixedIn(duck, Plain.class));
        assertFalse(OptionalApiProbe.mixedIn("dev/example/NotThere", Mixed.class));
    }
}
