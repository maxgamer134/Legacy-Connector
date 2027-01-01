package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import net.minecraft.core.BlockPos;

/**
 * The cracks over a block that is being broken. 1.7.10 drew the block once more with {@code RenderBlocks.renderBlockUsingTexture}: a mod's renderer saw the
 * picture of the cracks set ({@code hasOverrideBlockTexture}) and could draw another shape for them. The game asks a model for its data right before it
 * lays the cracks over it; for that time this thread's {@link #drawing} names the picture. It is looked up when a model of a 1.7.10 block asks, never for
 * the other blocks: that sets up the old game's classes.
 */
public final class Cracks1710 {
    private static final ThreadLocal<Supplier<IIcon>> DRAWING = new ThreadLocal<>();

    private Cracks1710() {}

    /** The picture of the cracks drawn on this thread now; null while blocks are drawn as they are. */
    static IIcon drawing() {
        Supplier<IIcon> icon = DRAWING.get();
        return icon == null ? null : icon.get();
    }

    /** {@code model}'s answer while the cracks over the block at {@code pos} are drawn. */
    public static <T> T over(BlockPos pos, Supplier<T> model) {
        return with(() -> RenderGlobal.mcc$cracksAt(pos), model);
    }

    static <T> T with(Supplier<IIcon> icon, Supplier<T> model) {
        DRAWING.set(icon);
        try {
            return model.get();
        } finally {
            DRAWING.remove();
        }
    }
}
