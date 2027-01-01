package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * A vanilla feature that throws from a hosted mod's hook (Blue Skies' snow hook calling Structure Gel inside vanilla's snow feature) is charged to
 * that mod and places nothing, instead of failing the chunk (under C2ME the chunk then never completes and the server waits for it forever).
 */
class LegacyFeatureGuardAttributionTest {
    private static StackTraceElement frame(String module, String cls) {
        return new StackTraceElement(null, module, null, cls, "m", "F.java", 1);
    }

    @Test
    void theFirstFrameOfAHostedModThroughTheCausesNamesTheMod() {
        RuntimeException cause = new RuntimeException("missing method");
        cause.setStackTrace(new StackTraceElement[] {frame("legacyconnector", "a.Soft"), frame("structure_gel", "b.Helper"), frame("blue_skies", "c.Hooks")});
        RuntimeException top = new RuntimeException("Feature placement", cause);
        top.setStackTrace(new StackTraceElement[] {frame("minecraft", "d.Feature")});
        assertEquals("structure_gel", LegacyFeatureGuard.legacyModIn(top, Set.of("structure_gel", "blue_skies")::contains));
    }

    /** YUNG's fortresses in a vanilla basalt feature: after some hundred throws the VM left the stack out, and the chunk lost all its features. */
    @Test
    void anErrorWithoutAStackIsChargedToTheModThatThrewItsKindInThatFeature() {
        Object feature = new Object() {}, other = new Object() {};
        ClassCastException bare = new ClassCastException();
        bare.setStackTrace(new StackTraceElement[0]);
        assertNull(LegacyFeatureGuard.legacyModIn(feature, bare));
        LegacyFeatureGuard.failedIn("a_mod", feature, "a_mod:basalt", net.minecraft.core.BlockPos.ZERO, new ClassCastException("the first, with its stack"));
        assertEquals("a_mod", LegacyFeatureGuard.legacyModIn(feature, bare));
        assertNull(LegacyFeatureGuard.legacyModIn(other, bare), "another feature");
        NullPointerException kind = new NullPointerException();
        kind.setStackTrace(new StackTraceElement[0]);
        assertNull(LegacyFeatureGuard.legacyModIn(feature, kind), "another kind of error");
        assertNull(LegacyFeatureGuard.legacyModIn(feature, new ClassCastException("with a stack of vanilla's")), "an error that names its place");
    }

    @Test
    void theLayersOwnCodeInsideAFeatureIsNamedAndBelowItIsNot() {
        StackTraceElement placing = frame("minecraft", "net.minecraft.world.level.levelgen.feature.ConfiguredFeature");
        RuntimeException inside = new RuntimeException("an ore's target");
        inside.setStackTrace(new StackTraceElement[] {frame("legacyconnector", "a.Target"), frame("minecraft", "d.OreFeature"), placing});
        assertEquals("legacyconnector", LegacyFeatureGuard.layerIn(inside));
        RuntimeException below = new RuntimeException("vanilla bug");
        below.setStackTrace(new StackTraceElement[] {frame("minecraft", "d.OreFeature"), placing, frame("legacyconnector", "a.Generator")});
        assertNull(LegacyFeatureGuard.layerIn(below));
    }

    @Test
    void aFailureWithNoHostedModFrameIsNotTheLayersToSwallow() {
        RuntimeException e = new RuntimeException("vanilla bug");
        e.setStackTrace(new StackTraceElement[] {frame("minecraft", "d.Feature"), frame(null, "e.Unnamed")});
        assertNull(LegacyFeatureGuard.legacyModIn(e, Set.of("structure_gel")::contains));
    }

    /** The log names whose fault it is, also a modern mod's: by the stack first, by the id of what failed else. */
    @Test
    void aFailureWithoutAnOldModsCodeIsChargedToTheModItNames() {
        java.util.function.Predicate<String> mods = Set.of("modern", "other")::contains;
        RuntimeException e = new RuntimeException("modern bug");
        e.setStackTrace(new StackTraceElement[] {frame("minecraft", "d.Feature"), frame("modern", "e.Tower")});
        assertEquals("modern", LegacyFeatureGuard.blamed("other:tower", e, mods));
        e.setStackTrace(new StackTraceElement[] {frame("minecraft", "d.Feature")});
        assertEquals("other", LegacyFeatureGuard.blamed("other:tower", e, mods));
        assertEquals(LegacyGeneratorSteps.UNNAMED, LegacyFeatureGuard.blamed("minecraft:tower", e, mods));
        assertEquals(LegacyGeneratorSteps.UNNAMED, LegacyFeatureGuard.blamed(null, e, mods));
    }
}
