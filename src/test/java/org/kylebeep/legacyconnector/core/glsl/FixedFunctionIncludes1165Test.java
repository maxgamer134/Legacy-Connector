package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;

/**
 * The files a fixed-function program reads besides its own: the game's resources first; while they are not loaded yet (a legacy mod drawing during the
 * first resource load), the layer's own jar, so the program is not given up for the rest of the session.
 */
class FixedFunctionIncludes1165Test {
    private static final Identifier FRAGMENT = Identifier.fromNamespaceAndPath("legacyconnector", "shaders/core/legacy_ff.fsh");

    @Test
    void theLayersFragmentShaderIsReadFromTheJarWhileTheGamesResourcesAreEmpty() throws Exception {
        ResourceProvider empty = rl -> Optional.empty();
        Optional<Resource> found = FixedFunctionPrograms.fallback(empty, null, FRAGMENT);
        assertTrue(found.isPresent());
        try (var in = found.get().open()) {
            assertTrue(in.readAllBytes().length > 0);
        }
    }

    @Test
    void theGamesResourcesWinAndAnUnknownFileStaysAbsent() {
        Resource own = new Resource(null, () -> new ByteArrayInputStream(new byte[] {1}));
        ResourceProvider game = rl -> rl.equals(FRAGMENT) ? Optional.of(own) : Optional.empty();
        assertSame(own, FixedFunctionPrograms.fallback(game, null, FRAGMENT).orElseThrow());
        assertFalse(FixedFunctionPrograms.fallback(game, null, Identifier.fromNamespaceAndPath("legacyconnector", "shaders/core/none.fsh")).isPresent());
    }
}
