package org.kylebeep.legacyconnector.compat.playeranim;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;

/**
 * playerAnimator 0.4's {@code impl.animation.BendHelper}, which mods also extend to read a bend ({@link #axis} and {@link #angl} are its protected
 * fields under their old names). The old one was a bendy-lib part that took the model part's place; the 1.21.1 build bends the part's own cube, and
 * the last bend is read from there, because the library itself bends the player's parts without going through this object.
 */
public class BendHelper implements IBendHelper {
    protected float axis;
    protected float angl;
    private final ModelPart part;

    /** The old constructor; its third argument, the animation's supplier, only told whether the part is drawn bent, which the new library decides itself. */
    public BendHelper(ModelPart part, boolean isUpperPart) {
        this(part);
        PlayerAnimBridge.setUpperPart(part, isUpperPart);
    }

    /** The helper of a part that the library has prepared itself. */
    BendHelper(ModelPart part) {
        this.part = part;
    }

    /** The cube keeps its size: the library bends the part's first cube, the numbers the mods give are that cube's. */
    @Override
    public void addBendedCuboid(int x, int y, int z, int sizeX, int sizeY, int sizeZ, float extrusion, Direction direction) {
        PlayerAnimBridge.initBend(part, direction);
    }

    @Override
    public void bend(float axis, float angle) {
        this.axis = axis;
        this.angl = angle;
        PlayerAnimBridge.bend(part, axis, angle);
    }

    @Override
    public void copyBend(IBendHelper other) {
        if (!(other instanceof BendHelper from)) return;
        float[] bend = PlayerAnimBridge.bendOf(from.part);
        // no cube to read (a part without one): what this object was told last
        if (bend == null) bend(from.axis, from.angl);
        else bend(bend[0], bend[1]);
    }
}
