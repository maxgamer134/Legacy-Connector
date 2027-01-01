package org.kylebeep.legacyconnector.client;

import java.util.IdentityHashMap;
import java.util.function.Predicate;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;

/** Asks {@link FaintCutout} for the tests of other packages. */
public final class FaintCutoutForTests {
    private FaintCutoutForTests() {}

    public static boolean shows(BakedModel model, BlockState state, Predicate<BakedQuad> faint) {
        return FaintCutout.shows(model, state, true, new FaintCutout.Holes(quad -> quad, faint), new IdentityHashMap<>());
    }
}
