package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelRotation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.ModelStateComposition;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import org.junit.jupiter.api.Test;

/** The turn a legacy model state gives a whole model, however the mod wraps it (Forge 1.12.2 asked {@code state.apply(Optional.empty())}). */
class TurnOfState1122Test {
    /** A state of a mod's own around another, as Ender IO's UVLock. */
    private static IModelState wrapped(IModelState parent) {
        return part -> parent.apply(part);
    }

    @Test
    void everyQuarterTurnIsTheGamesOwn() {
        for (ModelRotation turn : ModelRotation.values()) {
            String name = turn.name();
            int x = Integer.parseInt(name.substring(1, name.indexOf("_Y"))), y = Integer.parseInt(name.substring(name.indexOf("_Y") + 2));
            var expected = BlockModelRotation.by(x, y).transformation().getMatrixCopy();
            assertTrue(JsonBake1122.turnOf(turn).getRotation().getMatrixCopy().equals(expected, 1.0E-4F), name);
            assertTrue(JsonBake1122.turnOf(turn) instanceof BlockModelRotation, name);
        }
    }

    @Test
    void aWrappedAndComposedTurnIsTheSameTurn() {
        IModelState composed = new ModelStateComposition(wrapped(ModelRotation.X0_Y90), ModelRotation.X0_Y0);
        assertSame(BlockModelRotation.X0_Y90, JsonBake1122.turnOf(composed));
        assertSame(BlockModelRotation.X0_Y90, JsonBake1122.turnOf(wrapped(composed)));
        assertSame(BlockModelRotation.X0_Y270, JsonBake1122.turnOf(new ModelStateComposition(ModelRotation.X0_Y180, ModelRotation.X0_Y90)));
    }

    @Test
    void aStateWithoutATurnTurnsNothing() {
        assertSame(BlockModelRotation.X0_Y0, JsonBake1122.turnOf(null));
        assertSame(BlockModelRotation.X0_Y0, JsonBake1122.turnOf(part -> Optional.empty())); // display views only
        assertSame(BlockModelRotation.X0_Y0, JsonBake1122.turnOf(TRSRTransformation.identity()));
    }

    /** The game turns about the block's middle: half the size about the corner is half the size about the middle, moved a quarter block. */
    @Test
    void anyOtherTransformIsKept() {
        var half = new TRSRTransformation(null, null, new javax.vecmath.Vector3f(.5F, .5F, .5F), null);
        var turn = JsonBake1122.turnOf(half);
        assertFalse(turn instanceof BlockModelRotation);
        var corner = turn.getRotation().getMatrixCopy().transformPosition(new org.joml.Vector3f(.5F, .5F, .5F)).add(.5F, .5F, .5F);
        assertEquals(.5F, corner.x, 1.0E-4F);
        assertEquals(.5F, corner.y, 1.0E-4F);
        assertEquals(.5F, corner.z, 1.0E-4F);
    }
}
