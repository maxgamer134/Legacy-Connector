package org.kylebeep.legacyconnector.compat.playeranim;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/**
 * playerAnimator 0.4's {@code dev.kosmx.playerAnim.impl.IBendHelper}: one object for each model part that can bend. The 1.21.1 build has one helper for
 * all parts instead ({@code impl.animation.IBendHelper.INSTANCE}, the part is an argument), so this is the old object over the new helper. The methods
 * that name the library's own classes ({@code setAnimation}, {@code bend(Pair)}, {@code create} with a supplier) are rows of
 * {@code forward/1.16.5/lib-calls.tsv} that lead to {@link PlayerAnimBridge}; the layer does not compile against the library.
 */
public interface IBendHelper {
    static IBendHelper create(ModelPart part, boolean isUpperPart) {
        return PlayerAnimBridge.create(part, isUpperPart, null);
    }

    void addBendedCuboid(int x, int y, int z, int sizeX, int sizeY, int sizeZ, float extrusion, Direction direction);

    void bend(float axis, float angle);

    void copyBend(IBendHelper other);

    /** As in the old library: what it hands out while bendy-lib is not installed. */
    class DummyBendable implements IBendHelper {
        @Override
        public void addBendedCuboid(int x, int y, int z, int sizeX, int sizeY, int sizeZ, float extrusion, Direction direction) {}

        @Override
        public void bend(float axis, float angle) {}

        @Override
        public void copyBend(IBendHelper other) {}
    }
}
